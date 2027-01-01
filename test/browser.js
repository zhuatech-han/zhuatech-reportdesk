import { chromium } from "playwright";
import assert from "node:assert/strict";
import { createHmac } from "node:crypto";
import { mkdirSync, readFileSync } from "node:fs";
import { base, env, phone, client, pdf } from "./client.js";
const b = await chromium.launch({ channel: process.env.CHANNEL || "msedge" });
const p = await b.newPage({
  locale: "zh-CN",
  timezoneId: "Asia/Shanghai",
  reducedMotion: "reduce",
});
const pass = createHmac("sha256", env.ADMIN_PASSWORD)
  .update("qa-owner")
  .digest("hex");
const sizes = [
  [1440, 900],
  [1366, 768],
  [768, 900],
  [721, 900],
  [720, 900],
  [421, 850],
  [420, 850],
  [390, 844],
  [360, 800],
  [320, 740],
];
const el = (s) => p.locator(s),
  click = (name, root = p) =>
    root.getByRole("button", { name, exact: true }).first().click();
const resize = (width, height) => p.setViewportSize({ width, height });
const wait = () => el(".results").waitFor();
const dialog = el("dialog.editor[open]"),
  drawer = el(".record-drawer[open]");
const close = () => click("关闭详情");
const nav = async (name) => {
  if (p.viewportSize().width <= 720) await click("菜单");
  await click(name, el("nav"));
  await p.getByRole("heading", { name, exact: true, level: 1 }).waitFor();
  await wait();
};
let shots = 0;
const shot = async (name) => {
  await p.evaluate(() => document.fonts.ready);
  const w = await p.evaluate(() => [
    document.documentElement.scrollWidth,
    innerWidth,
    ...Array.from(
      document.querySelectorAll("dialog[open],.workspace,.editor-body,.topbar"),
    ).flatMap((e) => [e.scrollWidth, e.clientWidth]),
  ]);
  for (let i = 0; i < w.length; i += 2)
    assert(w[i] <= w[i + 1] + 1, name + " overflow " + w);
  await p.screenshot({ path: "review/screens/" + name + ".png" });
  shots++;
};
const search = async (text) => {
  await p.getByLabel("关键词").fill(text);
  await p.getByLabel("关键词").press("Enter");
  await wait();
};
const flags = [];
p.on("pageerror", (e) => flags.push(e.message));
p.on("request", (r) => {
  if (r.resourceType() === "font" && new URL(r.url()).origin !== base)
    flags.push(r.url());
});
p.setDefaultTimeout(6500);
mkdirSync("review/screens", { recursive: true });
async function login(admin) {
  await p.goto(base + (admin ? "/admin.html" : "/"));
  await el("[autocomplete=username]").waitFor();
  await shot(admin ? "admin-login" : "customer-login");
  if (!admin) await click("使用密码登录");
  await el("[autocomplete=username]").fill(admin ? "admin" : phone);
  await el("[autocomplete=current-password]").fill(
    admin ? env.ADMIN_PASSWORD : pass,
  );
  await click("登录");
  await wait();
}
async function widths(prefix) {
  for (const [w, h] of sizes) {
    await resize(w, h);
    await shot(prefix + w);
    assert.equal(await el(".mobile-record-list").isVisible(), w <= 720);
    assert.equal(await el(".desktop-record-table").isVisible(), w > 720);
    await click("详情");
    await drawer.waitFor();
    await shot(prefix + "-detail-" + w);
    await close();
  }
  console.log(prefix, sizes.map((a) => a[0]).join(","), "widths ok");
}
try {
  console.log("Chromium", b.version());
  await resize(1440, 900);
  await login(true);
  await widths("reports");
  await resize(1440, 900);
  await click("下一页");
  await el(".pager").filter({ hasText: "2 /" }).waitFor();
  await click("上一页");
  await wait();
  await search("齿轮");
  await click("详情");
  await click("编辑报告");
  await p.getByLabel("报告名称").fill("齿轮硬度检测复核");
  await shot("editor");
  await p.route(
    "**/api/command",
    (r) =>
      r.fulfill({ status: 409, json: { message: "记录已变化，请刷新后重试" } }),
    { times: 1 },
  );
  await click("保存");
  await dialog.getByRole("alert").waitFor();
  assert.equal(await p.getByLabel("报告名称").inputValue(), "齿轮硬度检测复核");
  await shot("conflict");
  await click("保存");
  await el(".drawer-title").filter({ hasText: "检测复核" }).waitFor();
  await click("查询二维码");
  await el("img.qrcode").waitFor();
  await shot("qr");
  await close();
  await p.route(
    "**/api/page*",
    (r) =>
      r.fulfill({
        status: 503,
        json: { message: "数据库繁忙，请刷新核对后重试" },
      }),
    { times: 1 },
  );
  await click("重置");
  await el("[role=alert]").waitFor();
  await shot("error");
  await click("重试");
  await wait();
  await click("上传报告");
  await dialog.waitFor();
  await shot("upload");
  const stamp = Date.now().toString().slice(-6);
  await el(".drop").evaluate(
    (label, { phone, stamp }) => {
      const dt = new DataTransfer();
      for (const [i, ext] of ["png", "jpg", "jpeg"].entries()) {
        const canvas = document.createElement("canvas");
        canvas.width = 880;
        canvas.height = 540;
        const ctx = canvas.getContext("2d");
        ctx.fillStyle = "#fff";
        ctx.fillRect(0, 0, 880, 540);
        ctx.fillStyle = "#0064c8";
        ctx.fillRect(32, 36, 8, 34);
        ctx.font = "bold 28px sans-serif";
        ctx.fillText("质检报告   /   QC-" + stamp + "-" + (i + 1), 60, 64);
        ctx.fillStyle = "#333";
        ctx.font = "22px sans-serif";
        const title = ["钢板厚度检测", "铜管壁厚抽检", "铝材尺寸复检"][i];
        for (const [j, line] of [
          title,
          "公称厚度       2.00 mm",
          "允许偏差       ± 0.05 mm",
          "实测厚度       2.01 mm",
          "检验结果       合格",
          "虚构质检样本，仅供系统测试",
        ].entries()) {
          ctx.fillText(line, 52, 142 + 60 * j);
          ctx.fillStyle = "#e5e5e5";
          ctx.fillRect(52, 160 + 60 * j, 776, 1);
          ctx.fillStyle = "#333";
        }
        const type = i ? "image/jpeg" : "image/png";
        const buf = Uint8Array.from(
          atob(canvas.toDataURL(type).split(",")[1]),
          (c) => c.charCodeAt(0),
        );
        dt.items.add(
          new File([buf], title + "_" + phone + "." + ext, { type }),
        );
      }
      label.dispatchEvent(
        new DragEvent("drop", {
          bubbles: true,
          cancelable: true,
          dataTransfer: dt,
        }),
      );
    },
    { phone, stamp },
  );
  assert.equal(await el(".recipient").count(), 3);
  await shot("matched");
  await click("确认上传");
  await p.getByText("已上传 3 份", { exact: false }).waitFor();
  await wait();
  console.log("drag 3 image formats, 409, 503, pagination, QR ok");
  for (const [name, id] of [
    ["账号管理", "accounts"],
    ["访问与操作日志", "audit"],
    ["用量统计", "usage"],
    ["站内通知", "admin-notices"],
    ["样本登记", "samples"],
  ]) {
    await nav(name);
    await shot(id);
  }
  await search("QC-3201");
  await click("详情");
  await click("上传报告");
  await el("input[type=file]").setInputFiles({
    name: "阻燃材料复检.pdf",
    mimeType: "application/pdf",
    buffer: pdf(stamp),
  });
  assert(await el(".recipient input").evaluate((e) => e.readOnly));
  await shot("sample-upload");
  await click("确认上传");
  await p.getByText("已上传 1 份", { exact: false }).waitFor();
  await wait();
  await shot("delivery");
  await click("退出");
  await el(".login-content").waitFor();
  await resize(390, 844);
  await login(false);
  await widths("mine");
  await resize(390, 844);
  await nav("站内通知");
  await shot("inbox");
  await click("详情");
  await click("前往报告");
  await el(".pager").filter({ hasText: "共 1 条" }).waitFor();
  await click("详情");
  const download = p.waitForEvent("download");
  await click("下载报告");
  assert.deepEqual(readFileSync(await (await download).path()), pdf(stamp));
  await drawer.getByText("已查看", { exact: true }).first().waitFor();
  await shot("download");
  await close();
  await search("钢板");
  await click("详情");
  await click("在线查看");
  await el("img.file-preview").waitFor();
  await p.waitForFunction(
    () => document.querySelector("img.file-preview")?.naturalWidth === 880,
  );
  await shot("view");
  await close();
  await nav("样本登记");
  await click("提交样本");
  for (const [key, v] of [
    ["样本编码", "QC-" + stamp],
    ["检测项目", "轴承表面粗糙度检测"],
    ["取样时间", "2026-12-18T09:35"],
    ["委托人", "送检员乙"],
  ])
    await dialog.getByLabel(key).fill(v);
  await shot("submit");
  await click("确认");
  await p.getByText("已保存", { exact: true }).waitFor();
  await wait();
  await shot("mobile-samples");
  await click("详情");
  await shot("sample-detail");
  await close();
  await click("菜单");
  await shot("menu");
  await click("我的报告", el("nav"));
  await wait();
  await shot("customer");
  assert(
    await p.evaluate(
      async () =>
        (await document.fonts.load("12px NextIcon")).length > 0 &&
        (await document.fonts.load("12px WindIcon")).length > 0,
    ),
  );
  await click("退出");
  await el(".login-content").waitFor();
  const a = client();
  await a.login();
  assert((await a.list("samples", { q: "QC-" + stamp })).rows.length === 1);
  assert.deepEqual(flags, []);
  console.log(
    "customer notice → report → PDF byte check, image preview, sample submission, logout, local fonts ok;",
    shots,
    "screenshots",
  );
} catch (e) {
  await p.screenshot({ path: "review/failure.png" });
  console.log((await p.locator("body").innerText()).slice(-320));
  throw e;
} finally {
  await b.close();
}
