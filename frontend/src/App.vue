<script setup>
import { ref, computed, onMounted, nextTick } from "vue";
import QRCode from "qrcode";
import UploadPanel from "./UploadPanel.vue";
import RecordDrawer from "./RecordDrawer.vue";
import StatusText from "./StatusText.vue";
import { modules, labels, fmt } from "./model.js";
const staff = location.pathname === "/admin.html";
const user = ref(),
  ready = ref(false),
  menu = ref(false),
  busy = ref(false),
  loading = ref(false),
  error = ref(""),
  message = ref(""),
  failure = ref("");
const login = ref(""),
  password = ref(""),
  mode = ref(staff ? "staff" : "code"),
  kind = ref("reports"),
  draft = ref(""),
  state = ref(""),
  query = ref({}),
  page = ref(1),
  data = ref(),
  detail = ref(),
  editor = ref(),
  op = ref(""),
  form = ref({});
const config = computed(() => modules[kind.value]);
const nav = computed(() => [
  "reports",
  "samples",
  "notices",
  ...(staff ? ["usage"] : []),
  ...(user.value?.kind === "admin" ? ["accounts", "audit"] : []),
]);
const files = ref(),
  sample = ref(),
  issued = ref(""),
  preview = ref(""),
  qr = ref("");
const admin = computed(() => user.value?.kind === "admin");
const subject = computed(
  () =>
    ({
      reports: "报告名称 / 编号",
      samples: "检测项目 / 样本编码",
      notices: "通知内容",
      accounts: "名称",
      usage: "日期",
      audit: "操作",
    })[kind.value],
);
function release() {
  if (preview.value) URL.revokeObjectURL(preview.value);
  preview.value = qr.value = "";
}
function closeDetail() {
  release();
  detail.value = null;
  error.value = "";
}
function locate(k, q) {
  kind.value = k;
  closeDetail();
  state.value = "";
  draft.value = q;
  return search();
}
function related() {
  const r = detail.value;
  run(async () => {
    if (kind.value === "notices" && r.state === "未读")
      await api("command", { op: "标为已读", id: r.id });
    await locate(
      staff ? "samples" : "reports",
      staff
        ? r.title.split(" · ").pop()
        : "R" + String(r.target).padStart(6, "0"),
    );
  });
}
async function receive(download) {
  const row = detail.value;
  if (
    row.policy === "首查清理" &&
    !window.confirm(
      "取出文件后服务器将立即清理，网络中断也无法再次取出。现在继续？",
    )
  )
    return;
  await run(async () => {
    const blob = await api("file", {
      id: row.id,
      mode: download ? "download" : "view",
    });
    if (detail.value !== row) return;
    release();
    const type = {
      pdf: "application/pdf",
      jpg: "image/jpeg",
      jpeg: "image/jpeg",
      png: "image/png",
    }[row.ext];
    const url = URL.createObjectURL(
      download ? blob : new Blob([blob], { type }),
    );
    if (download) {
      const a = document.createElement("a");
      a.href = url;
      a.download = row.code + "." + row.ext;
      a.click();
      setTimeout(() => URL.revokeObjectURL(url), 30000);
    } else preview.value = url;
    await load(page.value);
    if (!detail.value) release();
  });
}
async function showQR() {
  const row = detail.value;
  const url = await QRCode.toDataURL(location.origin + "/?report=" + row.code, {
    margin: 2,
    width: 256,
  });
  if (detail.value === row) qr.value = url;
}

const title = (k) => (k === "reports" && !staff ? "我的报告" : modules[k][0]);
const columns = computed(() =>
  config.value[3].filter((k) => staff || k !== "phone"),
);
const metrics = computed(() =>
  staff && kind.value === "reports"
    ? ["total", "hits", "downloads", "stored_bytes"]
    : kind.value === "usage"
      ? ["total", "uploads", "hits", "traffic"]
      : [],
);
let version = 0;
function clear() {
  release();
  issued.value = "";
  form.value = {};
  login.value = "";
  version++;
  user.value = null;
  data.value = null;
  detail.value = null;
  editor.value?.close();
  message.value = "";
  password.value = "";
  menu.value = false;
  loading.value = false;
  kind.value = "reports";
  query.value = {};
  draft.value = state.value = "";
}
async function api(path, body) {
  const headers = { "X-ReportDesk": "1" };
  if (user.value) headers["X-Account"] = user.value.login;
  if (body && !(body instanceof FormData)) {
    headers["Content-Type"] = "application/json";
    body = JSON.stringify(body);
  }
  const res = await fetch("/api/" + path, {
    headers,
    method: body ? "POST" : "GET",
    body,
  });
  if (!res.ok) {
    if (res.status === 401 && path !== "login") clear();
    throw Error(
      (await res.json().catch(() => ({}))).message ||
        { 429: "操作频繁，请稍后重试", 413: "上传超出限制" }[res.status] ||
        "读取失败，请重试",
    );
  }
  return path === "file" ? res.blob() : res.json();
}
async function run(fn) {
  if (busy.value) return;
  error.value = message.value = "";
  busy.value = true;
  try {
    await fn();
  } catch (e) {
    error.value = e.message;
  } finally {
    busy.value = false;
  }
}
async function start(u) {
  if (staff === (u.kind === "customer")) return;
  user.value = u;
  password.value = "";
  const refCode = new URLSearchParams(location.search).get("report");
  if (!staff && /^R[0-9]+$/.test(refCode)) await locate("reports", refCode);
  else await go("reports");
}
onMounted(async () => {
  try {
    await start(await api("session"));
  } catch (e) {
    if (!e.message.includes("重新登录")) error.value = e.message;
  } finally {
    ready.value = true;
  }
});
async function load(p = 1) {
  const id = ++version;
  page.value = p;
  failure.value = "";
  loading.value = true;
  try {
    const result = await api(
      "page?" +
        new URLSearchParams({ kind: kind.value, page: p, ...query.value }),
    );
    if (id !== version) return;
    data.value = result;
    if (p > 1 && !result.rows.length) return load(p - 1);
    if (detail.value) {
      const fresh = result.rows.find((r) => r.id === detail.value.id);
      if (fresh || !preview.value) detail.value = fresh;
      else
        detail.value = {
          ...detail.value,
          state: detail.value.policy === "首查清理" ? "首查清理" : "已查看",
          hits: Number(detail.value.hits) + 1,
        };
    }
  } catch (e) {
    if (id === version) {
      if (!user.value) return;
      failure.value = e.message;
      data.value = null;
    }
  } finally {
    if (id === version) loading.value = false;
  }
}
function search(reset = false) {
  if (reset) draft.value = state.value = "";
  query.value = { q: draft.value, state: state.value };
  message.value = error.value = "";
  return load();
}
function go(k) {
  release();
  menu.value = false;
  kind.value = k;
  data.value = null;
  detail.value = null;
  return search(true);
}
function edit(action, r = {}) {
  error.value = "";
  op.value = action;
  issued.value = "";
  sample.value = action === "上传报告" && r.id ? r : undefined;
  form.value =
    action === "新建账号"
      ? { role: "customer" }
      : { id: r.id, revision: r.revision, title: r.title };

  nextTick(() => editor.value.showModal());
}
async function save() {
  await run(async () => {
    const action = op.value;
    if (issued.value) {
      editor.value.close();
      return;
    }
    const result =
      action === "上传报告"
        ? await api("upload", files.value.payload())
        : await api("command", { op: action, ...form.value });
    if (result.code) {
      issued.value = result.code;
      return;
    }
    if (action === "改密") {
      clear();
      message.value = "密码已更新，请重新登录";
      return;
    }
    if (["上传报告", "新建账号", "提交样本"].includes(action)) {
      editor.value.close();
      await go(action === "上传报告" ? "reports" : kind.value);
      message.value = result.ids
        ? "已上传 " + result.ids.length + " 份，已发送站内通知"
        : "已保存";
      return;
    }

    editor.value.close();
    message.value = "已保存";
    await load(page.value);
  });
}
const live = (r) => ["未查看", "已查看"].includes(r.state);
function open(r) {
  release();
  detail.value = r;
  error.value = "";
}
</script>
<template>
  <header class="topbar">
    <button
      v-if="user"
      class="menu-toggle"
      aria-label="菜单"
      @click="menu = !menu"
    >
      <i class="next-icon next-icon-list next-medium" aria-hidden="true"></i>
    </button>
    <a href="https://www.zhuatech.cn/" class="brand"
      >知华科技<span>报告自助查询</span></a
    >
    <div class="spacer"></div>
    <template v-if="user"
      ><small>{{ user.label }}</small
      ><button class="link" :disabled="busy" @click="edit('改密')">改密</button
      ><button
        class="link"
        :disabled="busy"
        @click="
          run(async () => {
            await api('logout', {});
            clear();
          })
        "
      >
        退出
      </button></template
    >
  </header>
  <div v-if="!ready" class="login-page">正在加载…</div>
  <main v-else-if="!user" class="login-page">
    <form
      class="login-content"
      @submit.prevent="
        run(async () => start(await api('login', { login, password, mode })))
      "
    >
      <p v-if="message" role="status">{{ message }}</p>
      <h1>{{ staff ? "报告管理登录" : "查询我的报告" }}</h1>
      <label
        >{{ staff ? "管理账号" : "手机号"
        }}<input
          v-model.trim="login"
          autocomplete="username"
          :inputmode="staff ? 'text' : 'tel'"
          required
          maxlength="32"
      /></label>
      <label
        >{{ mode === "code" ? "一次性登录码" : "密码"
        }}<input
          v-model="password"
          type="password"
          autocomplete="current-password"
          required
          maxlength="72"
      /></label>
      <p v-if="error" role="alert">{{ error }}</p>
      <button class="primary" :disabled="busy">登录</button>
      <p v-if="mode === 'code'" class="muted">
        请向出具报告的机构核验身份，领取 10 分钟内有效的登录码
      </p>
      <button
        v-if="!staff"
        type="button"
        class="link"
        @click="
          password = '';
          mode = mode === 'code' ? 'customer' : 'code';
        "
      >
        {{ mode === "code" ? "使用密码登录" : "使用一次性登录码" }}
      </button>
    </form>
  </main>
  <template v-else>
    <div v-if="menu" class="shade" @click="menu = false"></div>
    <nav class="sidebar" :class="{ open: menu }">
      <h2>{{ staff ? "报告管理" : "客户服务" }}</h2>
      <button
        v-for="k in nav"
        :key="k"
        :class="{ active: kind === k }"
        :disabled="busy"
        @click="go(k)"
      >
        {{ title(k) }}
      </button>
    </nav>
    <main class="workspace">
      <div class="breadcrumb">
        <button class="link" @click="go('reports')">工作台</button><span>/</span
        >{{ title(kind) }}
      </div>
      <div class="heading">
        <h1>{{ title(kind) }}</h1>
        <button
          v-if="kind === 'reports' && staff"
          class="primary"
          @click="edit('上传报告')"
        >
          上传报告
        </button>
        <button
          v-if="kind === 'samples' && !staff"
          class="primary"
          @click="edit('提交样本')"
        >
          提交样本
        </button>
        <button
          v-if="kind === 'accounts'"
          class="primary"
          @click="edit('新建账号')"
        >
          新建账号
        </button>
      </div>
      <form class="filters" @submit.prevent="search()">
        <input
          v-model.trim="draft"
          aria-label="关键词"
          :placeholder="
            !staff && kind === 'reports' ? '报告名称、编号或样本' : config[1]
          "
          maxlength="100"
        /><select v-if="config[2].length" v-model="state" aria-label="状态">
          <option value="">全部状态</option>
          <option v-for="s in config[2]" :key="s">{{ s }}</option>
        </select>
        <button class="primary">查询</button
        ><button type="button" @click="search(true)">重置</button>
      </form>
      <p v-if="message" role="status">{{ message }}</p>
      <p v-if="error && !op && !detail" role="alert">{{ error }}</p>
      <div v-if="failure" role="alert">
        {{ failure }} <button @click="load(page)">重试</button>
      </div>
      <div v-else-if="loading" class="empty">正在加载…</div>
      <div v-else-if="data" class="results">
        <div v-if="metrics.length" class="metrics">
          <div v-for="k in metrics" :key="k">
            {{ kind === "usage" && k === "total" ? "统计天数" : labels[k]
            }}<strong>{{ fmt(k, data.stats[k]) }}</strong>
          </div>
        </div>
        <div v-if="!data.rows.length" class="empty">
          {{ query.q || query.state ? "没有符合条件的记录" : "暂无记录" }}
          <button
            v-if="query.q || query.state"
            class="link"
            @click="search(true)"
          >
            清空条件
          </button>
        </div>
        <template v-else>
          <div class="desktop-record-table">
            <table>
              <thead>
                <tr>
                  <th
                    v-for="k in columns"
                    :key="k"
                    :class="{
                      [k]: true,
                      number: [
                        'hits',
                        'downloads',
                        'uploads',
                        'traffic',
                        'cleaned',
                      ].includes(k),
                    }"
                  >
                    {{ k === "title" ? subject : labels[k] }}
                  </th>
                  <th>操作</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="r in data.rows" :key="r.id">
                  <td
                    v-for="k in columns"
                    :key="k"
                    :class="{
                      [k]: true,
                      number: [
                        'hits',
                        'downloads',
                        'uploads',
                        'traffic',
                        'cleaned',
                      ].includes(k),
                    }"
                  >
                    <template v-if="k === 'title'"
                      ><button class="link name" @click="open(r)">
                        {{ r.title }}</button
                      ><span class="code-line"
                        >{{ r.code }} {{ r.ext?.toUpperCase() }}</span
                      ></template
                    >
                    <StatusText
                      v-else-if="k === 'state'"
                      :text="r.state"
                    /><template v-else>{{ fmt(k, r[k]) }}</template>
                  </td>
                  <td>
                    <div class="row-actions">
                      <button class="link" @click="open(r)">详情</button
                      ><button
                        v-if="staff && live(r)"
                        class="link"
                        @click="edit('编辑报告', r)"
                      >
                        编辑
                      </button>
                    </div>
                  </td>
                </tr>
              </tbody>
            </table>
          </div>
          <div class="mobile-record-list">
            <article v-for="r in data.rows" :key="r.id">
              <div class="mobile-record-heading">
                <button class="link name" @click="open(r)">{{ r.title }}</button
                ><StatusText v-if="r.state" :text="r.state" />
              </div>
              <p>
                {{ r.code }} {{ r.ext?.toUpperCase() }}
                {{ staff && r.phone ? fmt("phone", r.phone) : "" }}
                {{
                  kind === "reports"
                    ? " · 查询 " + r.hits + " 次"
                    : kind === "usage"
                      ? "上传 " +
                        r.uploads +
                        " · 查询 " +
                        r.hits +
                        " · " +
                        fmt("traffic", r.traffic)
                      : kind === "accounts"
                        ? fmt("login", r.login)
                        : kind === "audit"
                          ? r.actor
                          : kind === "samples"
                            ? r.person
                            : ""
                }}
              </p>
              <div class="detail-context">
                <small>{{
                  r.created
                    ? fmt("created", r.created)
                    : "下载 " + r.downloads + " 次"
                }}</small>
                <div class="row-actions">
                  <button class="link" @click="open(r)">详情</button
                  ><button
                    v-if="staff && live(r)"
                    class="link"
                    @click="edit('编辑报告', r)"
                  >
                    编辑
                  </button>
                </div>
              </div>
            </article>
          </div>
          <div class="pager">
            共 {{ data.stats.total }} 条<button
              :disabled="page <= 1"
              @click="load(page - 1)"
            >
              上一页</button
            >{{ page }} / {{ Math.ceil(data.stats.total / 8)
            }}<button
              :disabled="page * 8 >= data.stats.total"
              @click="load(page + 1)"
            >
              下一页
            </button>
          </div>
        </template>
      </div>
      <footer class="app-footer">
        上海如静知华信息科技有限公司 ·
        <a href="https://www.zhuatech.cn/">知华科技</a>
      </footer>
    </main>
    <RecordDrawer v-if="detail" :title="detail.title" @close="closeDetail"
      ><div class="detail-context">
        {{ title(kind) }} / {{ detail.code || detail.id }}
        <StatusText v-if="detail.state" :text="detail.state" />
      </div>
      <div class="action-bar">
        <button
          v-if="staff && live(detail)"
          class="primary"
          @click="edit('编辑报告', detail)"
        >
          编辑报告
        </button>
        <template v-if="kind === 'reports' && live(detail)">
          <button v-if="admin" @click="edit('撤回报告', detail)">
            撤回报告
          </button>
          <button v-if="staff" @click="showQR">查询二维码</button>
          <template v-else>
            <button
              v-if="['png', 'jpg', 'jpeg', 'pdf'].includes(detail.ext)"
              class="primary"
              :disabled="busy"
              @click="receive(false)"
            >
              在线查看
            </button>
            <button :disabled="busy" @click="receive(true)">
              下载报告
            </button></template
          >
        </template>
        <button
          v-if="kind === 'samples' && staff"
          class="primary"
          @click="edit('上传报告', detail)"
        >
          上传报告
        </button>
        <button
          v-if="kind === 'samples' && detail.state === '已出报告'"
          @click="locate('reports', detail.code)"
        >
          关联报告
        </button>
        <template v-if="kind === 'accounts'">
          <button
            v-if="detail.role === '客户' && detail.state === '启用'"
            class="primary"
            @click="edit('签发登录码', detail)"
          >
            签发登录码
          </button>
          <button
            @click="edit(detail.state === '启用' ? '停用' : '启用', detail)"
          >
            {{ detail.state === "启用" ? "停用" : "启用" }}
          </button></template
        >
        <template v-if="kind === 'notices'">
          <button class="primary" :disabled="busy" @click="related">
            {{ staff ? "查看样本" : "前往报告" }}
          </button>
          <button
            v-if="detail.state === '未读'"
            @click="edit('标为已读', detail)"
          >
            标为已读
          </button></template
        >
      </div>
      <img v-if="qr" class="qrcode" :src="qr" alt="报告查询入口" />
      <p
        v-if="!staff && detail.policy === '首查清理' && live(detail)"
        class="notice"
      >
        首次查看或下载后，服务器将清理此文件
      </p>
      <template v-if="preview">
        <a :href="preview" :download="detail.code + '.' + detail.ext"
          >保存本次预览文件</a
        >
        <iframe
          v-if="detail.ext === 'pdf'"
          class="file-preview"
          :src="preview"
          title="报告预览"
        ></iframe>
        <img v-else :src="preview" class="file-preview" alt="报告扫描件"
      /></template>
      <p v-if="error && !op" role="alert">{{ error }}</p>
      <div class="details-grid">
        <template v-for="k in [...columns.slice(1), ...config[4]]" :key="k"
          ><div class="muted">
            {{ kind === "notices" && k === "opened" ? "阅读时间" : labels[k] }}
          </div>
          <div>{{ fmt(k, detail[k]) }}</div></template
        >
      </div>
    </RecordDrawer>
    <dialog
      ref="editor"
      class="editor"
      aria-labelledby="dialog-title"
      @close="
        op = '';
        issued = '';
        form = {};
        sample = undefined;
        error = '';
      "
      @cancel="busy && $event.preventDefault()"
    >
      <form @submit.prevent="save">
        <h2 id="dialog-title">{{ op }}</h2>
        <div class="editor-body">
          <UploadPanel v-if="op === '上传报告'" ref="files" :sample="sample" />
          <template v-if="op === '新建账号'">
            <label
              ><span>角色</span
              ><select v-model="form.role" required>
                <option value="customer">客户</option>
                <option value="staff">经办人</option>
              </select></label
            >
            <label
              ><span>名称</span
              ><input v-model.trim="form.label" required maxlength="48"
            /></label>
            <label
              ><span>{{
                form.role === "customer" ? "手机号" : "经办账号"
              }}</span
              ><input
                v-model.trim="form.login"
                required
                maxlength="32" /></label
          ></template>
          <template v-if="op === '提交样本'">
            <label
              ><span>手机号</span
              ><input :value="fmt('phone', user.login)" readonly
            /></label>
            <label
              ><span>样本编码</span
              ><input
                v-model.trim="form.code"
                required
                maxlength="40"
                placeholder="QC-3202"
            /></label>
            <label
              ><span>检测项目</span
              ><input v-model.trim="form.title" required maxlength="100"
            /></label>
            <label
              ><span>取样时间（北京时间）</span
              ><input v-model="form.taken" required type="datetime-local"
            /></label>
            <label
              ><span>委托人</span
              ><input v-model.trim="form.person" required maxlength="32"
            /></label>
            <label
              ><span>年龄</span
              ><input v-model="form.age" type="number" min="1" max="130"
            /></label>
            <label
              ><span>证件号码</span
              ><input
                v-model.trim="form.identity"
                maxlength="32"
                placeholder="按需填写" /></label
          ></template>
          <label v-if="op === '改密'"
            ><span>原密码</span
            ><input
              v-model="form.old"
              type="password"
              autocomplete="current-password"
              :required="staff"
              placeholder="首次设置可留空"
          /></label>
          <label v-if="op === '改密' || form.role === 'staff'"
            ><span>新密码</span
            ><input
              v-model="form.password"
              required
              minlength="10"
              type="password"
              autocomplete="new-password"
              placeholder="至少 10 个字符"
          /></label>
          <template v-if="op === '签发登录码'">
            <p>{{ detail?.title }} · {{ detail?.login }}</p>
            <p v-if="issued" class="secret">{{ issued }}</p>
            <p class="notice">
              {{
                issued
                  ? "仅本次显示，10 分钟内限用一次"
                  : "请先核实客户身份与完整手机号。新码签发后旧码立即失效"
              }}
            </p></template
          >
          <p v-if="['撤回报告', '停用', '启用', '标为已读'].includes(op)">
            {{ form.title }} ·
            {{
              {
                撤回报告: "将删除文件，客户无法再次查询",
                停用: "现有会话将失效",
                启用: "允许该账号重新登录",
                标为已读: "确认已阅读这条通知",
              }[op]
            }}
          </p>
          <label v-if="op === '编辑报告'"
            ><span>报告名称</span
            ><input v-model.trim="form.title" required maxlength="100"
          /></label>
        </div>
        <p v-if="error" role="alert">{{ error }}</p>
        <div class="bar">
          <button
            v-if="!issued"
            type="button"
            :disabled="busy"
            @click="editor.close()"
          >
            取消</button
          ><button class="primary" :disabled="busy">
            {{
              issued
                ? "关闭"
                : op === "上传报告"
                  ? "确认上传"
                  : op === "编辑报告"
                    ? "保存"
                    : "确认"
            }}
          </button>
        </div>
      </form>
    </dialog>
  </template>
</template>
