<!-- 知华科技（上海如静知华信息科技有限公司） · https://www.zhuatech.cn/ · 商业授权微信 zhuatech / zhuatech2 -->
<script setup>
defineProps({ text: { type: String, required: true } });
</script>
<template>
  <span
    class="record-status"
    :class="{
      'record-status--success': [
        '成功',
        '启用',
        '可预订',
        '已取餐',
        '上架',
        '待取餐',
      ].includes(text),
      'record-status--pending': ['待确认', '待支付'].includes(text),
      'record-status--error': ['失败', '拒绝', '停订', '已订满'].includes(text),
    }"
    ><i class="record-status-dot" aria-hidden="true"></i>{{ text || "—" }}</span
  >
</template>
