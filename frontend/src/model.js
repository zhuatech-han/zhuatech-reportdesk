export const modules = {
  reports: [
    "报告台账",
    "报告名称、编号、样本或手机号",
    ["未查看", "已查看", "已过期", "到期清理", "首查清理", "已撤回"],
    ["title", "phone", "created", "state", "hits", "expires"],
    [
      "label",
      "sample",
      "actor",
      "ext",
      "bytes_count",
      "delivery",
      "policy",
      "opened",
      "last_seen",
      "downloads",
      "removed",
    ],
  ],
};
export const labels = {
  title: "名称",
  code: "编号",
  state: "状态",
  phone: "手机号",
  created: "登记时间",
  hits: "查询次数",
  expires: "到期时间",
  label: "收件人",
  sample: "样本编码",
  actor: "经办人",
  ext: "格式",
  bytes_count: "文件大小",
  delivery: "站内通知",
  policy: "清理方式",
  opened: "首次查看",
  last_seen: "最近查询",
  downloads: "下载次数",
  removed: "清理时间",
  stored_bytes: "在库容量",
  total: "报告份数",
};
export function fmt(k, v) {
  if (v == null || v === "") return "—";
  if (["bytes_count", "stored_bytes", "traffic"].includes(k))
    return v < 1024
      ? v + " B"
      : v < 1048576
        ? (v / 1024).toFixed(1) + " KiB"
        : (v / 1048576).toFixed(2) + " MiB";
  if (k === "ext") return v.toUpperCase();
  if (k === "phone" || (k === "login" && /^1\d{10}$/.test(v)))
    return v.slice(0, 3) + "****" + v.slice(-4);
  return String(v).replace(
    /^(\d{4}-\d\d-\d\d)[T ](\d\d:\d\d:\d\d).*$/,
    "$1 $2",
  );
}
Object.assign(modules, {
  samples: [
    "样本登记",
    "样本编码、项目或委托人",
    ["待上传", "已出报告"],
    ["title", "person", "phone", "taken", "state"],
    ["age", "identity_mask", "created"],
  ],
  notices: [
    "站内通知",
    "通知内容",
    ["未读", "已读"],
    ["title", "created", "state"],
    ["opened", "target"],
  ],
  accounts: [
    "账号管理",
    "姓名、账号或手机号",
    ["启用", "停用"],
    ["title", "login", "role", "state", "created"],
    [],
  ],
  audit: [
    "访问与操作日志",
    "操作、对象 ID 或经办人",
    ["成功", "拒绝"],
    ["title", "actor", "target", "created", "bytes_count", "state"],
    [],
  ],
  usage: [
    "用量统计",
    "日期 YYYY-MM-DD",
    [],
    ["title", "uploads", "hits", "downloads", "traffic", "cleaned"],
    [],
  ],
});
Object.assign(labels, {
  age: "年龄",
  identity_mask: "证件尾号",
  person: "委托人",
  taken: "取样时间",
  login: "账号",
  role: "角色",
  target: "对象 ID",
  uploads: "上传份数",
  traffic: "查询流量",
  cleaned: "清理份数",
  days: "统计天数",
});
