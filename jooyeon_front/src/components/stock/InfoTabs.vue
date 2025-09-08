<template>
  <nav class="stock-nav-bar">
    <button
      v-for="item in navItems"
      :key="item"
      :class="{ active: activeTab === item }"
      @click="selectTab(item)"
      class="nav-item"
    >
      {{ item }}
    </button>
  </nav>
</template>

<script setup>
import { ref } from 'vue';

// 부모 컴포넌트로 탭 변경 이벤트를 전달하기 위해 emit을 정의합니다.
const emit = defineEmits(['tab-change']);

// 내비게이션 메뉴 아이템 목록
const navItems = ref(['차트·호가', '종목 정보', '뉴스·공시']);

// 현재 활성화된 탭을 저장하는 반응형 상태
const activeTab = ref('차트·호가'); // 기본값으로 첫 번째 탭을 활성화

// 탭을 클릭했을 때 실행되는 함수
const selectTab = (item) => {
  activeTab.value = item; // 현재 활성화된 탭을 업데이트
  emit('tab-change', item); // 부모 컴포넌트에 변경된 탭 이름을 전달
};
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