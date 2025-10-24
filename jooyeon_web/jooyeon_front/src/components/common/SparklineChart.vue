<template>
  <svg :viewBox="`0 0 ${width} ${height}`" class="sparkline" :style="{ width: `${width}px`, height: `${height}px` }">
    <path :d="path" :stroke="color" stroke-width="2" fill="none" stroke-linecap="round" stroke-linejoin="round" />
  </svg>
</template>

<script setup>
import { computed } from 'vue';

const props = defineProps({
  data: {
    type: Array,
    required: true,
  },
  width: {
    type: Number,
    default: 100,
  },
  height: {
    type: Number,
    default: 40,
  },
  isPositive: {
    type: Boolean,
    default: true,
  },
});

const color = computed(() => (props.isPositive ? '#10b981' : '#f43f5e'));

const path = computed(() => {
  if (!props.data || props.data.length < 2) {
    return '';
  }

  const max = Math.max(...props.data);
  const min = Math.min(...props.data);
  const range = max - min === 0 ? 1 : max - min;

  const points = props.data.map((d, i) => {
    const x = (i / (props.data.length - 1)) * props.width;
    const y = props.height - ((d - min) / range) * (props.height - 4) + 2; // Add padding
    return `${x},${y}`;
  });

  return `M ${points.join(' L ')}`;
});
</script>

<style scoped>
.sparkline {
  display: inline-block;
  vertical-align: middle;
}
</style>
