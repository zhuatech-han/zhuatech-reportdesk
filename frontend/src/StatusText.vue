<script setup>
defineProps({ text: { type: String, required: true } });
</script>
<template>
  <span
    class="record-status"
    :class="{
      'record-status--success': ['成功', '启用', '已查看', '已出报告'].includes(
        text,
      ),
      'record-status--pending': ['待上传'].includes(text),
      'record-status--processing': ['未读', '未查看'].includes(text),
      'record-status--error': ['已撤回', '已过期', '拒绝'].includes(text),
    }"
    ><i class="record-status-dot" aria-hidden="true"></i>{{ text }}</span
  >
</template>
