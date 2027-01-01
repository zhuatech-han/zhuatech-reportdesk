import { parseEnv } from "node:util";
import { readFileSync } from "node:fs";
import assert from "node:assert/strict";
import { randomBytes } from "node:crypto";
const file = process.env.REPORT_ENV;
assert(file && file !== ".env", "Specify the disposable REPORT_ENV");
export const env = parseEnv(readFileSync(file, "utf8"));
export const base = "http://127.0.0.1:" + Number(env.WEB_PORT);
export const secret = () => randomBytes(18).toString("hex");
export let checks = 0;
export function client() {
  let cookie = "";
  const call = async (path, data, expected = 200, header = true) => {
    const res = await fetch(base + "/api/" + path, {
      headers: {
        cookie,
        ...(data instanceof FormData
          ? {}
          : { "Content-Type": "application/json" }),
        ...(header ? { "X-ReportDesk": "1" } : {}),
      },
      method: data ? "POST" : "GET",
      body:
        data instanceof FormData ? data : data ? JSON.stringify(data) : null,
    });
    const body =
      path === "file" && res.ok
        ? { bytes: Buffer.from(await res.arrayBuffer()) }
        : await res.json().catch(() => ({}));
    assert(
      [expected].flat().includes(res.status),
      path + " " + data?.op + " " + (body.message || res.status),
    );
    checks++;
    if (res.headers.has("set-cookie"))
      cookie = res.headers.get("set-cookie").split(";")[0];
    return { ...body, http: res.status };
  };
  return {
    call,
    login: (
      login = "admin",
      password = env.ADMIN_PASSWORD,
      mode = "staff",
      status,
    ) => call("login", { login, password, mode }, status),
    cmd: (op, rest = {}, status) => call("command", { op, ...rest }, status),
    list: (kind, params = {}, status) =>
      call("page?" + new URLSearchParams({ kind, ...params }), null, status),
  };
}
export const phone = "19900000032";
export const upload = (
  c,
  items,
  { once = false, sample = 0, days = 30, status = 200 } = {},
) => {
  const f = new FormData();
  for (const [name, bytes, number = phone] of items) {
    f.append("files", new Blob([bytes]), name);
    f.append("phones", number);
  }
  for (const [k, v] of Object.entries({ once, sample, days }))
    f.append(k, String(v));
  return c.call("upload", f, status);
};
export function pdf(n) {
  const content =
    "BT /F1 19 Tf 64 750 Td (QC Sample " +
    n +
    " - Fictional) Tj 0 -40 Td (Inspection: PASS) Tj ET";
  const objects = [
    "<< /Type /Catalog /Pages 2 0 R >>",
    "<< /Type /Pages /Kids [3 0 R] /Count 1 >>",
    "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Resources << /Font << /F1 4 0 R >> >> /Contents 5 0 R >>",
    "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>",
    "<< /Length " + content.length + " >>\nstream\n" + content + "\nendstream",
  ];
  let text = "%PDF-1.4\n",
    xref = "xref\n0 6\n0000000000 65535 f \n";
  for (const [i, obj] of objects.entries()) {
    xref += String(text.length).padStart(10, "0") + " 00000 n \n";
    text += i + 1 + " 0 obj\n" + obj + "\nendobj\n";
  }
  return Buffer.from(
    text +
      xref +
      "trailer\n<< /Size 6 /Root 1 0 R >>\nstartxref\n" +
      text.length +
      "\n%%EOF\n",
  );
}
export const batch = [
  "密封圈尺寸复核",
  "耐磨性抽检",
  "铝板平整度检测",
  "紧固件拉伸试验",
  "管材壁厚复检",
  "胶带剥离强度",
  "包装跌落试验",
  "外壳耐温试验",
  "玻璃透光率检测",
  "涂层厚度检验",
  "铜线导电率复核",
  "齿轮硬度检测",
].map((title, i) => [title + "_" + phone + ".pdf", pdf(i + 1)]);
