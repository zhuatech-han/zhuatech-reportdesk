package cn.zhuatech.reportdesk;

import static cn.zhuatech.reportdesk.Rules.*;

import java.security.SecureRandom;
import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@Service
class Desk {
  final JdbcTemplate db;
  final BCryptPasswordEncoder encoder;
  final String dummy;
  final SecureRandom random = new SecureRandom();

  Desk(JdbcTemplate db, BCryptPasswordEncoder encoder) {
    this.db = db;
    this.encoder = encoder;
    dummy = encoder.encode(UUID.randomUUID().toString());
  }

  void audit(String actor, String op, int id, String state, int bytes) {
    db.update(
        "insert into audit(actor,action_name,target,result,created,bytes_count) values(?,?,?,?,?,?)",
        actor,
        op,
        id,
        state,
        now(),
        bytes);
  }

  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void denied(User u, String op, int id) {
    audit(u == null ? "访客" : who(u), op, id, "拒绝", 0);
  }

  static String who(User u) {
    return u.customer() ? "客户 #" + u.id() : u.login();
  }

  static int n(Map<String, Object> a, String key) {
    return ((Number) a.get(key)).intValue();
  }

  Map<String, Object> one(String sql, Object... args) {
    var rows = db.queryForList(sql, args);
    if (rows.isEmpty()) throw new Problem(404, "记录不存在或无权访问");
    return rows.getFirst();
  }

  void active(User u, boolean lock) {
    if (u == null
        || db.queryForList(
                "select id from account where id=? and enabled=1 and revision=?"
                    + (lock ? " for update" : ""),
                u.id(),
                u.revision())
            .isEmpty()) throw new Problem(401, "请重新登录");
  }

  @Transactional(noRollbackFor = Problem.class)
  public User login(Map<String, String> d) {
    String login = field(d, "login", 32), pass = field(d, "password", 72);
    if (pass.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72)
      throw new Problem("密码过长");
    var rows =
        db.queryForList(
            "select *,if(until_at>? and attempts<5,otp,null) valid_code from account where login=? and enabled=1 for update",
            now(),
            login);
    boolean code = "code".equals(d.get("mode"));
    var a = rows.isEmpty() ? new HashMap<String, Object>() : rows.getFirst();
    var hash = (String) a.get(code ? "valid_code" : "passhash");
    boolean good = encoder.matches(d.get("password"), hash == null ? dummy : hash);
    if (!good || hash == null) {
      if (code && hash != null)
        db.update("update account set attempts=attempts+1 where id=?", a.get("id"));
      audit("访客", "登录", 0, "拒绝", 0);
      throw new Problem(401, "账号、密码或登录码无效");
    }
    User u =
        new User(
            n(a, "id"),
            (String) a.get("login"),
            (String) a.get("label"),
            (String) a.get("kind"),
            n(a, "revision"));
    u.require(u.customer() == Set.of("customer", "code").contains(d.getOrDefault("mode", "staff")));
    if (code) db.update("update account set otp=null where id=?", u.id());
    audit(who(u), "登录", u.id(), "成功", 0);
    return u;
  }

  int register(String phone, String label) {
    db.update(
        "insert into account(login,label,kind,created) values(?,?,'customer',?) on duplicate key update id=id",
        phone,
        label,
        now());
    return n(
        one(
            "select id from account where kind='customer' and login=? and enabled=1 for update",
            phone),
        "id");
  }

  @Transactional
  public Object upload(
      User u, List<MultipartFile> files, List<String> phones, int days, boolean once, int sample) {
    active(u, true);
    u.require(!u.customer());
    if (files.isEmpty()
        || files.stream().mapToLong(MultipartFile::getSize).sum() > 24L * 1024 * 1024
        || files.size() > 20
        || files.size() != phones.size()
        || days < 1
        || days > 3650
        || sample < 0) throw new Problem("每批 1–20 份且不超过 24 MiB，保留 1–3650 天，请逐份核对收件人");
    int owner =
        sample == 0 ? 0 : n(one("select owner from sample where id=? for update", sample), "owner");
    var ids = new ArrayList<Integer>();
    for (int i = 0; i < files.size(); i++) {
      var f = ReportFile.read(files.get(i), phones.get(i));
      int recipient = register(f.phone(), "客户 " + f.phone().substring(7));
      u.require(owner == 0 || recipient == owner);
      var t = now();
      db.update(
          "insert into report(owner,sample,title,filename,ext,bytes_count,digest,payload,actor,created,expires,single_use) values(?,?,?,?,?,?,?,?,?,?,?,?)",
          recipient,
          sample == 0 ? null : sample,
          f.title(),
          f.name(),
          f.ext(),
          f.bytes().length,
          f.digest(),
          f.bytes(),
          u.id(),
          t,
          t.plusDays(days),
          once);
      int id = db.queryForObject("select last_insert_id()", Integer.class);
      db.update(
          "insert into notice(owner,title,target,created) values(?,?,?,?)",
          recipient,
          "报告可查 · " + f.title(),
          id,
          t);
      audit(who(u), "上传报告", id, "成功", f.bytes().length);
      ids.add(id);
    }
    return Map.of("ids", ids);
  }

  @Transactional
  public byte[] receive(User u, int id, boolean download) {
    active(u, true);
    u.require(u.customer());
    var row = one("select ext from report where id=? and owner=? for update", id, u.id());
    if (!download && !Set.of("jpg", "jpeg", "png", "pdf").contains(row.get("ext")))
      throw new Problem("此格式请下载查看");
    var t = now();
    var data =
        db.queryForList(
            "select payload from report where id=? and removed is null and expires>?",
            byte[].class,
            id,
            t);
    if (data.isEmpty()) throw new Problem(410, "文件已到期或清理");
    byte[] bytes = data.getFirst();
    db.update(
        "update report set hits=hits+1,downloads=downloads+?,opened=coalesce(opened,?),last_seen=?,payload=if(single_use,null,payload),removed=if(single_use,?,null),reason=if(single_use,'首查清理',null),revision=revision+1 where id=?",
        download ? 1 : 0,
        t,
        t,
        t,
        id);
    audit(who(u), download ? "下载" : "查看", id, "成功", bytes.length);
    if (db.queryForObject("select single_use from report where id=?", Boolean.class, id))
      audit("系统", "首查清理", id, "成功", 0);
    return bytes;
  }

  @Scheduled(fixedDelay = 15000)
  @Transactional
  public void clean() {
    var t = now();
    for (int id :
        db.queryForList(
            "select id from report where removed is null and expires<=? order by expires limit 200 for update",
            Integer.class,
            t)) {
      db.update(
          "update report set removed=?,reason='到期清理',payload=null,revision=revision+1 where id=?",
          t,
          id);
      audit("系统", "到期清理", id, "成功", 0);
    }
  }

  static final Set<String> OPS =
      Set.of("新建账号", "签发登录码", "停用", "启用", "提交样本", "改密", "编辑报告", "撤回报告", "标为已读");

  @Transactional
  public Object command(User u, Map<String, String> d) {
    active(u, true);
    String op = field(d, "op", 16);
    int id = d.containsKey("id") ? id(d, "id") : 0;
    String code = null;
    switch (op) {
      case "新建账号" -> {
        u.require(u.admin());
        String login = field(d, "login", 32), label = field(d, "label", 48);
        if ("staff".equals(d.get("role"))) {
          if (!login.matches("[a-zA-Z][a-zA-Z0-9_-]{2,31}")) throw new Problem("经办账号请以字母开头，至少三位");
          db.update(
              "insert into account(login,label,kind,passhash,created) values(?,?,'staff',?,?)",
              login,
              label,
              encoder.encode(password(d.get("password"))),
              now());
          id = db.queryForObject("select last_insert_id()", Integer.class);
        } else {
          String phone = ReportFile.recipient("", login);
          db.update(
              "insert into account(login,label,kind,created) values(?,?,'customer',?)",
              phone,
              label,
              now());
          id = db.queryForObject("select last_insert_id()", Integer.class);
        }
      }
      case "签发登录码" -> {
        u.require(u.admin());
        code = String.valueOf(10000000 + random.nextInt(90000000));
        if (db.update(
                "update account set otp=?,until_at=?,attempts=0 where id=? and kind='customer' and enabled=1",
                encoder.encode(code),
                now().plusMinutes(10),
                id)
            != 1) throw new Problem(409, "请检查客户状态");
      }
      case "停用", "启用" -> {
        u.require(u.admin());
        if (db.update(
                "update account set enabled=?,otp=null,revision=revision+1 where id=? and kind<>'admin' and revision=? and enabled<>?",
                op.equals("启用"),
                id,
                id(d, "revision"),
                op.equals("启用"))
            != 1) throw stale();
      }
      case "改密" -> {
        String hash =
            db.queryForObject("select passhash from account where id=?", String.class, u.id());
        if (hash != null && !encoder.matches(password(d.get("old")), hash))
          throw new Problem(403, "原密码错误");
        db.update(
            "update account set passhash=?,otp=null,revision=revision+1 where id=?",
            encoder.encode(password(d.get("password"))),
            u.id());
        id = u.id();
      }
      case "提交样本" -> {
        u.require(u.customer());
        String sample = field(d, "code", 40);
        if (!sample.matches("[a-zA-Z0-9_-]{2,40}")) throw new Problem("样本编码请用字母、数字、横线或下划线");
        LocalDateTime taken;
        try {
          taken = LocalDateTime.parse(field(d, "taken", 19));
        } catch (DateTimeException e) {
          throw new Problem("请选择取样时间");
        }
        if (taken.isAfter(now()) || taken.getYear() < 1900)
          throw new Problem("取样时间须在 1900 年至当前时间之间");
        String identity = Objects.toString(d.get("identity"), "");
        if (!identity.isEmpty() && !identity.matches("[A-Za-z0-9-]{4,32}"))
          throw new Problem("请检查证件号码");
        Integer age = Objects.toString(d.get("age"), "").isEmpty() ? null : id(d, "age");
        if (age != null && age > 130) throw new Problem("年龄应为 1 至 130");
        db.update(
            "insert into sample(owner,code,title,taken,person,age,identity_no,created) values(?,?,?,?,?,?,?,?)",
            u.id(),
            sample,
            field(d, "title", 100),
            taken,
            field(d, "person", 32),
            age,
            identity,
            now());
        id = db.queryForObject("select last_insert_id()", Integer.class);
        db.update(
            "insert into notice(owner,title,target,created) select id,?,?,? from account where kind<>'customer' and enabled=1",
            "收到样本 · " + sample,
            id,
            now());
      }
      case "编辑报告", "撤回报告" -> {
        u.require(!u.customer());
        boolean revoke = op.equals("撤回报告");
        if (revoke) u.require(u.admin());
        String title = revoke ? "" : field(d, "title", 100);
        if (db.update(
                "update report set title=if(?,title,?),payload=if(?,null,payload),removed=if(?,?,null),reason=if(?,'已撤回',null),revision=revision+1 where id=? and revision=? and removed is null and expires>?",
                revoke,
                title,
                revoke,
                revoke,
                now(),
                revoke,
                id,
                id(d, "revision"),
                now())
            != 1) throw stale();
        db.update(
            "update notice set title=? where target=? and owner=(select owner from report where id=?)",
            revoke ? "报告已撤回" : "报告可查 · " + title,
            id,
            id);
      }
      case "标为已读" -> {
        if (db.update(
                "update notice set opened=? where id=? and owner=? and opened is null",
                now(),
                id,
                u.id())
            != 1) throw stale();
      }
      default -> throw new Problem("未知操作");
    }
    audit(who(u), op, id, "成功", 0);
    return code == null ? Map.of("id", id) : Map.of("code", code);
  }

  Problem stale() {
    return new Problem(409, "记录已变化，请刷新后重试");
  }
}
