<template><SharedMapStatus v-bind="$attrs" :state="state" @retry="$emit('retry')" /></template>
<script setup>
import SharedMapStatus from '../shared/maps/MapStatus.vue'
defineProps({ state: { type: Object, required: true } })
defineEmits(['retry'])
</script>
