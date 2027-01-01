<script setup>
import { ref } from "vue";
import { fmt } from "./model.js";
const props = defineProps({ sample: { type: Object, default: undefined } });
const files = ref([]),
  days = ref(30),
  once = ref(false),
  drag = ref(false),
  problem = ref("");
function add(list) {
  drag.value = false;
  problem.value = "";
  for (const f of list) {
    if (
      files.value.length >= 20 ||
      files.value.reduce((s, r) => s + r.f.size, 0) + f.size > 24 * 1024 ** 2
    ) {
      problem.value = "本批已达上限，请分批上传";
      break;
    }
    if (!f.size || f.size > 8 * 1024 ** 2) {
      problem.value = "跳过空文件或超限文件 " + f.name;
      continue;
    }
    const matches = [
      ...new Set(f.name.match(/(?<![0-9])1[3-9]\d{9}(?![0-9])/g) || []),
    ];
    const phone = props.sample?.phone || matches[0] || "";
    files.value.push({ f, phone, matches });
  }
}
function conflict(row) {
  return row.matches.some((n) => n !== row.phone);
}
function payload() {
  if (!files.value.length) throw Error("请选择报告");
  const body = new FormData();
  for (const r of files.value) {
    if (conflict(r)) throw Error("手机号冲突，请核对文件名");
    body.append("files", r.f, r.f.name);
    body.append("phones", r.phone);
  }
  body.append("sample", props.sample?.id || 0);
  body.append("days", days.value);
  body.append("once", once.value);
  return body;
}
defineExpose({ payload });
</script>
<template>
  <p v-if="sample" class="context">
    样本 {{ sample.code }} · {{ sample.title }} · {{ sample.person }}
  </p>
  <label
    class="drop"
    :class="{ drag }"
    @dragover.prevent="drag = true"
    @dragleave="drag = false"
    @drop.prevent="add($event.dataTransfer.files)"
  >
    <span
      ><i class="next-icon next-icon-upload next-medium" aria-hidden="true"></i>
      拖入报告或选择文件</span
    >
    <input
      type="file"
      multiple
      accept=".jpg,.jpeg,.png,.pdf,.doc,.docx,.xls,.xlsx,.ppt,.pptx"
      @change="
        add($event.target.files);
        $event.target.value = '';
      "
    />
    <small
      >图片、PDF、Word、Excel、PPT · 每份 8 MiB，每批 20 份且合计不超过 24
      MiB</small
    >
  </label>
  <p v-if="problem" role="alert">{{ problem }}</p>
  <div v-for="(r, i) in files" :key="i" class="recipient">
    <p>
      {{ r.f.name
      }}<small class="code-line"
        >{{ fmt("bytes_count", r.f.size) }} ·
        {{
          conflict(r)
            ? "手机号冲突"
            : sample
              ? "样本收件人"
              : r.matches.length
                ? "文件名匹配"
                : "手动指定"
        }}</small
      >
    </p>
    <label
      >收件手机号<input
        v-model.trim="r.phone"
        :readonly="!!sample"
        required
        pattern="1[3-9][0-9]{9}"
        maxlength="11"
        inputmode="tel"
    /></label>
    <button class="link" type="button" @click="files.splice(i, 1)">移除</button>
  </div>
  <div class="grid">
    <label
      >保留天数<input v-model="days" type="number" min="1" max="3650" required
    /></label>
    <label
      >清理方式<select v-model="once">
        <option :value="false">到期清理</option>
        <option :value="true">首查或到期即清理</option>
      </select></label
    >
  </div>
  <p class="muted">
    共 {{ files.length }} 份，提交后按手机号建档并发送站内通知
  </p>
</template>
