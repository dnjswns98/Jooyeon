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
/* 전체 내비게이션 바 스타일 - 차트/뉴스/종목정보와 통일된 디자인 */
.stock-nav-bar {
  display: flex;
  align-items: center;
  background-color: #ffffff;
  border: 1px solid #E4E5E7;
  border-radius: 0px 0px 12px 12px ;
  padding: 0;
  margin-bottom: 10px;
  box-shadow: 0 4px 12px rgba(0,0,0,0.05);
  overflow: hidden;
  min-height: 47px;
}

/* 개별 내비게이션 아이템 (버튼) 스타일 */
.nav-item {
  /* 버튼 기본 스타일 리셋 */
  background: none;
  border: none;
  cursor: pointer;

  font-family: "Noto Sans KR", sans-serif;
  font-size: 15px;
  font-weight: 500;
  color: #5E6165; /* 비활성 탭 색상 */

  padding: 12px 24px;
  text-align: center;
  transition: all 0.2s ease-in-out;
  flex: 1;
  position: relative;
}

/* 활성화된 탭 스타일 */
.nav-item.active {
  color: #2b3240; /* 활성 탭 색상 */
  font-weight: 600;
  background-color: #f8f9fa;
}

/* 활성 탭 하단 보더 */
.nav-item.active::after {
  content: '';
  position: absolute;
  bottom: 0;
  left: 0;
  right: 0;
  height: 3px;
  background-color: #2b3240;
}

/* 마우스 호버 시 효과 */
.nav-item:not(.active):hover {
  color: #2b3240;
  background-color: #f8f9fa;
}

/* 첫 번째와 마지막 탭의 모서리 처리 */
.nav-item:first-child {
  border-top-left-radius: 12px;
  border-bottom-left-radius: 12px;
}

.nav-item:last-child {
  border-top-right-radius: 12px;
  border-bottom-right-radius: 12px;
}
</style>
