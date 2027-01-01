package cn.zhuatech.reportdesk;

import static cn.zhuatech.reportdesk.Rules.*;

import jakarta.servlet.http.*;
import java.util.*;
import org.springframework.dao.*;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.*;

@RestController
@RequestMapping("/api")
class Api {
  final Desk desk;
  final JdbcTemplate db;

  Api(Desk desk, JdbcTemplate db) {
    this.desk = desk;
    this.db = db;
  }

  User current(HttpServletRequest r) {
    var session = r.getSession(false);
    User u = session == null ? null : (User) session.getAttribute("user");
    desk.active(u, false);
    String account = r.getHeader("X-Account");
    if (account != null && !account.equals(u.login())) throw new Problem(401, "账号已切换");
    return u;
  }

  void header(HttpServletRequest r) {
    if (!"1".equals(r.getHeader("X-ReportDesk"))) throw new Problem(403, "请求缺少校验头");
  }

  @PostMapping("/login")
  Object login(HttpServletRequest r, @RequestBody Map<String, String> d) {
    header(r);
    var u = desk.login(d);
    if (r.getSession(false) != null) r.getSession().invalidate();
    r.getSession(true).setAttribute("user", u);
    return u;
  }

  @PostMapping("/logout")
  Object logout(HttpServletRequest r) {
    header(r);
    if (r.getSession(false) != null) r.getSession().invalidate();
    return Map.of("ok", true);
  }

  @GetMapping("/session")
  Object session(HttpServletRequest r) {
    return current(r);
  }

  @PostMapping("/command")
  Object command(HttpServletRequest r, @RequestBody Map<String, String> d) {
    header(r);
    User u = current(r);
    try {
      var result = desk.command(u, d);
      if ("改密".equals(d.get("op"))) r.getSession().invalidate();
      return result;
    } catch (Problem | DataAccessException e) {
      String op = Objects.toString(d.get("op"), "");
      desk.denied(
          u,
          Desk.OPS.contains(op) ? op : "请求",
          Objects.toString(d.get("id"), "").matches("[1-9][0-9]{0,8}") ? id(d, "id") : 0);
      throw e;
    }
  }

  @PostMapping("/upload")
  Object upload(
      HttpServletRequest r,
      @RequestParam List<MultipartFile> files,
      @RequestParam List<String> phones,
      @RequestParam int days,
      @RequestParam boolean once,
      @RequestParam(defaultValue = "0") int sample) {
    header(r);
    User u = current(r);
    try {
      return desk.upload(u, files, phones, days, once, sample);
    } catch (Problem | DataAccessException e) {
      desk.denied(u, "上传报告", sample);
      throw e;
    }
  }

  @PostMapping("/file")
  ResponseEntity<byte[]> file(HttpServletRequest r, @RequestBody Map<String, String> d) {
    int id = id(d, "id");
    User u = null;
    try {
      header(r);
      u = current(r);
      byte[] data = desk.receive(u, id, "download".equals(d.get("mode")));
      return ResponseEntity.ok()
          .contentType(MediaType.APPLICATION_OCTET_STREAM)
          .header("Content-Disposition", "attachment; filename=R" + id + ".bin")
          .cacheControl(CacheControl.noStore())
          .body(data);
    } catch (Problem | DataAccessException e) {
      desk.denied(u, "文件访问", id);
      throw e;
    }
  }

  @GetMapping("/page")
  @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
  public Object page(
      HttpServletRequest r,
      @RequestParam String kind,
      @RequestParam(defaultValue = "1") int page,
      @RequestParam(defaultValue = "") String q,
      @RequestParam(defaultValue = "") String state) {
    User u = current(r);
    if (page < 1 || page > 1000000 || q.length() > 100 || state.length() > 16)
      throw new Problem("请检查查询范围");
    String sql, search, summary = "count(*) total";
    var args = new ArrayList<Object>();
    switch (kind) {
      case "reports" -> {
        sql =
            "select r.id,concat('R',lpad(r.id,greatest(6,length(r.id)),'0')) code,r.title,r.ext,r.bytes_count,r.created,r.expires,r.hits,r.downloads,r.opened,r.last_seen,r.removed,r.revision,if(r.single_use,'首查清理','按期清理') policy,coalesce(r.reason,if(r.expires<=?,'已过期',if(r.hits>0,'已查看','未查看'))) state,a.login phone,a.label,s.code sample,x.label actor,if(n.opened is null,'已通知','已读') delivery from report r join account a on a.id=r.owner join account x on x.id=r.actor left join sample s on s.id=r.sample left join notice n on n.target=r.id and n.owner=r.owner"
                + (u.customer() ? " where r.owner=" + u.id() : "");
        args.add(now());
        search = "concat_ws(' ',code,title,phone,label,sample,ext)";
        summary +=
            ",coalesce(sum(hits),0) hits,coalesce(sum(downloads),0) downloads,coalesce(sum(if(removed is null,bytes_count,0)),0) stored_bytes";
      }
      case "samples" -> {
        sql =
            "select s.id,s.title,s.code,s.taken,s.person,s.age,if(length(s.identity_no)>0,concat('****',right(s.identity_no,2)),'') identity_mask,s.created,a.login phone,if(exists(select 1 from report r where r.sample=s.id and coalesce(r.reason,'')<>'已撤回'),'已出报告','待上传') state from sample s join account a on a.id=s.owner"
                + (u.customer() ? " where s.owner=" + u.id() : "");
        search = "concat_ws(' ',code,title,person,phone)";
      }
      case "notices" -> {
        sql =
            "select id,title,target,created,opened,if(opened is null,'未读','已读') state from notice where owner="
                + u.id();
        search = "title";
      }
      case "accounts" -> {
        u.require(u.admin());
        sql =
            "select id,label title,login,if(kind='staff','经办人','客户') role,revision,created,if(enabled,'启用','停用') state from account where kind<>'admin'";
        search = "concat_ws(' ',title,login)";
      }
      case "audit" -> {
        u.require(u.admin());
        sql =
            "select id,actor,action_name title,target,result state,bytes_count,created from audit";
        search = "concat_ws(' ',title,target,actor)";
      }
      case "usage" -> {
        u.require(!u.customer());
        sql =
            "select date_format(created,'%Y-%m-%d') id,date_format(created,'%Y-%m-%d') title,sum(action_name='上传报告' and result='成功') uploads,sum(action_name in ('查看','下载') and result='成功') hits,sum(action_name='下载' and result='成功') downloads,sum(if(action_name in ('查看','下载'),bytes_count,0)) traffic,sum(action_name in ('首查清理','到期清理','撤回报告') and result='成功') cleaned from audit group by date_format(created,'%Y-%m-%d')";
        search = "title";
        summary +=
            ",coalesce(sum(uploads),0) uploads,coalesce(sum(hits),0) hits,coalesce(sum(traffic),0) traffic";
      }
      default -> throw new Problem("未知列表");
    }
    String from = " from (" + sql + ") v where 1=1";
    if (!q.isBlank()) {
      from += " and locate(?," + search + ")>0";
      args.add(q.strip());
    }
    if (!state.isEmpty() && !kind.equals("usage")) {
      from += " and state=?";
      args.add(state);
    }
    var stats = db.queryForMap("select " + summary + from, args.toArray());
    var rows =
        db.queryForList(
            "select *" + from + " order by id desc limit 8 offset " + ((page - 1) * 8),
            args.toArray());
    return Map.of("stats", stats, "rows", rows);
  }

  @ExceptionHandler(Problem.class)
  ResponseEntity<?> problem(Problem e) {
    return ResponseEntity.status(e.status).body(Map.of("message", e.getMessage()));
  }

  @ExceptionHandler(DuplicateKeyException.class)
  ResponseEntity<?> duplicate() {
    return ResponseEntity.status(409).body(Map.of("message", "账号、样本编码或同一收件人的有效文件重复，未保存本次提交"));
  }

  @ExceptionHandler(DataAccessException.class)
  ResponseEntity<?> unavailable(DataAccessException e) {
    return ResponseEntity.status(503).body(Map.of("message", "数据库繁忙，请刷新核对后重试"));
  }
}
