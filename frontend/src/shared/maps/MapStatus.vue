<template>
  <div class="map-status" :data-map-state="state.phase" :data-map-kind="state.kind" :aria-busy="state.phase === 'loading'" aria-live="polite">
    <el-alert v-if="state.phase === 'loading'" title="正在加载地图，请稍候…" type="info" :closable="false" show-icon />
    <template v-else-if="state.phase === 'error'">
      <el-alert :title="state.message" :type="state.kind === 'configuration' ? 'warning' : 'error'" :closable="false" show-icon />
      <el-button class="map-retry" size="small" @click="$emit('retry')">重试加载地图</el-button>
    </template>
  </div>
</template>

<script setup>
defineProps({ state: { type: Object, required: true } })
defineEmits(['retry'])
</script>

<style scoped>
.map-status[data-map-state="loading"],
.map-status[data-map-state="error"] { margin-bottom: 12px; }
.map-retry { margin-top: 8px; }
</style>
