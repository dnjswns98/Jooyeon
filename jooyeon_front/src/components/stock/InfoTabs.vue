<template>
  <nav class="stock-nav-bar" role="tablist" aria-label="종목 상세 탭">
    <button
      v-for="item in items"
      :key="item.value"
      class="nav-item"
      :class="{ active: modelValue === item.value }"
      type="button"
      role="tab"
      :aria-selected="modelValue === item.value"
      @click="onSelect(item.value)"
    >
      {{ item.label }}
    </button>
  </nav>
</template>

<script setup>
const props = defineProps({
  /* v-model */
  modelValue: {
    type: String,
    default: "chart", // 기본값: 차트·호가
  },
  /* 탭 목록: { value, label } */
  items: {
    type: Array,
    default: () => [
      { value: "chart", label: "차트·호가" },
      { value: "info", label: "종목 정보" },
      { value: "news", label: "뉴스·공시" },
    ],
  },
});
const emit = defineEmits(["update:modelValue", "tab-change"]);

function onSelect(value) {
  if (value === props.modelValue) return;
  emit("update:modelValue", value); // v-model 업데이트
  emit("tab-change", value); // (선택) 이벤트 필요하면 사용
}
</script>

<style scoped>
/* 전체 내비게이션 바 스타일 */
.stock-nav-bar {
  display: flex;
  align-items: center;
  background-color: #ffffff;
  padding: 0 16px;
  margin-bottom: 10px;
}

/* 개별 내비게이션 아이템 (버튼) 스타일 */
.nav-item {
  /* 버튼 기본 스타일 리셋 */
  background: none;
  border: none;
  cursor: pointer;

  font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
  font-size: 15px;
  font-weight: 500;
  color: #a0a0a0; /* 비활성 탭 색상 */

  padding: 10px 16px;
  text-align: center;
  transition: color 0.2s ease-in-out;
}

/* 활성화된 탭 스타일 */
.nav-item.active {
  color: #000000; /* 활성 탭 색상 */
  font-weight: 600;
  border-bottom: 2px solid #000000;
}
/* 마우스 호버 시 효과 (선택사항) */
.nav-item:not(.active):hover {
  color: #d0d0d0;
}
</style>
