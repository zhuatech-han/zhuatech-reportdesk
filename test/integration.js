import {
  client,
  phone,
  batch,
  pdf,
  env,
  secret,
  checks,
  upload,
} from "./client.js";
import { zipSync, strToU8 } from "fflate";
import assert from "node:assert/strict";
import { setTimeout as pause } from "node:timers/promises";
import { createHmac } from "node:crypto";
const a = client(),
  c = client(),
  other = client(),
  staff = client();
const pass = createHmac("sha256", env.ADMIN_PASSWORD)
  .update("qa-owner")
  .digest("hex");
const second = "19900000033",
  staffPass = secret();
const log = (t) => console.log(checks, t);
const file = (actor, id, status = 200, mode = "download") =>
  actor.call("file", { id, mode }, status);
await c.list("reports", {}, 401);
await file(c, 1, 401);
await a.login();
assert.equal(
  (await a.list("reports")).stats.total,
  0,
  "use an empty QA database",
);
await a.call("command", { op: "新建账号" }, 403, false);
await a.cmd("新建账号", {
  role: "staff",
  label: "质检受理岗",
  login: "desk32",
  password: staffPass,
});
await staff.login("desk32", staffPass);
await staff.list("accounts", {}, 403);
await staff.list("audit", {}, 403);
await staff.cmd("签发登录码", { id: 1 }, 403);
await upload(a, [["错误.pdf", "not pdf"]], { status: 400 });
await upload(a, [["冲突_" + second + ".pdf", pdf(1)]], { status: 400 });
await upload(a, [batch[0], ["错误.exe", pdf(2)]], { status: 400 });
assert.equal((await a.list("reports")).stats.total, 0);
await upload(a, batch, { days: 0, status: 400 });
const { ids } = await upload(staff, batch);
assert.equal(ids.length, 12);
await upload(a, [batch[0]], { status: 409 });
assert.equal((await a.list("reports", { page: 2 })).rows.length, 4);
const customer = async (number) =>
  (await a.list("accounts", { q: number })).rows[0];
const member = await customer(phone);
const issue = async (id) => (await a.cmd("签发登录码", { id })).code;
const otp = await issue(member.id);
await c.login(phone, otp, "code");
await other.login(phone, otp, "code", 401);
await c.cmd("改密", { password: pass });
await c.list("reports", {}, 401);
await c.login(phone, pass, "customer");
await c.list("accounts", {}, 403);
await c.list("usage", {}, 403);
await c.cmd("编辑报告", { id: ids[0], title: "禁止", revision: 1 }, 403);
await upload(c, [batch[0]], { status: 403 });
const { id: oid } = await a.cmd("新建账号", {
  login: second,
  label: "虚拟委托方",
});
await other.login(second, await issue(oid), "code");
assert.equal((await other.list("reports")).stats.total, 0);
await file(other, ids[0], 404);
await file(staff, ids[0], 403);
await file(a, ids[0], 403);
await c.call("file", { id: ids[0] }, 403, false);
log(
  "upload transaction, account isolation, member auto-registration, OTP replay, missing header",
);
await pause(1400);
const sampleData = {
  code: "QC-3201",
  title: "阻燃材料耐热检测",
  age: 28,
  identity: "TEST-3201",
  person: "样本员甲",
  taken: "2026-12-08T10:30",
  phone: second,
};
const { id: sample } = await c.cmd("提交样本", sampleData);
await c.cmd("提交样本", sampleData, 409);
await c.cmd("提交样本", { ...sampleData, taken: "2099-01-01T09:00" }, 400);
assert.equal((await other.list("samples")).stats.total, 0);
assert.equal((await a.list("samples")).rows[0].phone, phone);
assert.equal((await staff.list("notices")).stats.total, 1);
await upload(a, [["错配.pdf", pdf(28), second]], { sample, status: 403 });
await upload(a, [["阻燃材料检测.pdf", pdf(28)]], { sample });
assert.equal((await c.list("samples")).rows[0].state, "已出报告");
const notice = (await c.list("notices")).rows[0];
await other.cmd("标为已读", { id: notice.id }, 409);
await c.cmd("标为已读", { id: notice.id });
const edit = { id: ids[2], revision: 1, title: "铝板平整度复检" };
await staff.cmd("编辑报告", edit);
await staff.cmd("编辑报告", edit, 409);
await staff.cmd("撤回报告", edit, 403);
await a.cmd("撤回报告", { ...edit, revision: 2 });
await file(c, edit.id, 410);
log("samples, immutable owner, notices, stale edit, revoke");
await pause(1200);
const office = (path) =>
  zipSync({
    "[Content_Types].xml": strToU8("<Types/>"),
    [path]: strToU8("<sample/>"),
  });
const docs = [
  ["检测记录.docx", office("word/document.xml")],
  ["测量数据.xlsx", office("xl/workbook.xml")],
  ["外观抽检.pptx", office("ppt/presentation.xml")],
];
const docIds = (await upload(staff, docs)).ids;
for (const [i, id] of docIds.entries())
  assert.deepEqual((await file(c, id)).bytes, Buffer.from(docs[i][1]));
await file(c, docIds[0], 400, "view");
await upload(a, [["伪造.xlsx", docs[0][1]]], { status: 400 });
assert.deepEqual((await file(c, ids[1], 200, "view")).bytes, pdf(2));
assert.deepEqual((await file(c, ids[1])).bytes, pdf(2));
let row = (await c.list("reports", { q: "耐磨性" })).rows[0];
assert.equal(row.hits, 2);
assert.equal(row.downloads, 1);
await pause(1400);
const once = (await upload(a, [["强度留样.pdf", pdf(80)]], { once: true }))
  .ids[0];
const responses = await Promise.all(
  Array.from({ length: 6 }, () => file(c, once, [200, 410])),
);
assert.equal(responses.filter((x) => x.http === 200).length, 1);
await file(c, once, 410);
row = (await c.list("reports", { q: "强度留样" })).rows[0];
assert.equal(row.hits, 1);
assert.equal(row.state, "首查清理");
log("OOXML fixture boundaries, byte comparisons, repeat 2/2, single use 1/6");
const race = await Promise.all(
  [a, staff, a].map((actor) =>
    upload(actor, [["耐候性检测.pdf", pdf(99)]], { status: [200, 409] }),
  ),
);
assert.equal(race.filter((x) => x.http === 200).length, 1);
await a.cmd("停用", { id: oid, revision: 1 });
await other.list("reports", {}, 401);
await a.cmd("启用", { id: oid, revision: 2 });
await other.list("reports", {}, 401);
assert.equal((await a.list("usage")).stats.hits, 6);
assert((await a.list("audit", { state: "拒绝" })).stats.total >= 10);
log("duplicate 1/3, disabled session revoked, totals and refusals checked");
