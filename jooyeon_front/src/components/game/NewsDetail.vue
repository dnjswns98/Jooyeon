<template>
  <div v-if="isLoading" class="loading-container">
    <div class="spinner"></div>
    <p>뉴스를 불러오는 중...</p>
  </div>
  <div v-else-if="error" class="error-container">
    <p>{{ error }}</p>
  </div>
  <div v-else-if="newsDetail" class="news-detail-container">
    <div class="news-meta">
        <span class="meta-item">
            <svg xmlns="http://www.w3.org/2000/svg" width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="12" r="10"></circle><polyline points="12 6 12 12 16 14"></polyline></svg>
            {{ formatDate(newsDetail.turnDate) }}
        </span>
    </div>
    <hr class="meta-divider" />
    <p class="news-content">{{ newsDetail.content }}</p>
    
    <div v-if="newsDetail.review" class="review-section">
      <hr class="divider" />
      <div class="review-card">
        <div class="review-header">
          <svg xmlns="http://www.w3.org/2000/svg" width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M17 3a2.828 2.828 0 1 1 4 4L7.5 20.5 2 22l1.5-5.5L17 3z"></path></svg>
          <h3 class="review-title">에디터 한줄평</h3>
        </div>
        <p class="news-review">{{ newsDetail.review }}</p>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, watch } from 'vue';
import { getNewsDetails } from '@/api/game/gameApi';

const props = defineProps({
  newsId: {
    type: Number,
    required: true,
  },
});

const newsDetail = ref(null);
const isLoading = ref(false);
const error = ref('');

const fetchDetails = async (id) => {
  if (!id) return;
  isLoading.value = true;
  error.value = '';
  try {
    const response = await getNewsDetails(id);
    newsDetail.value = response.data;
  } catch (err) {
    console.error("Failed to fetch news details:", err);
    error.value = err.response?.data?.message || '뉴스 상세 정보를 불러오는 데 실패했습니다.';
  } finally {
    isLoading.value = false;
  }
};

const formatDate = (dateString) => {
    if (!dateString) return '-';
    const date = new Date(dateString);
    return `${date.getFullYear()}년 ${date.getMonth() + 1}월 ${date.getDate()}일`;
}

watch(() => props.newsId, (newId) => {
  fetchDetails(newId);
}, { immediate: true });

</script>

<style scoped>
.news-detail-container {
  padding: 16px;
  font-family: "Noto Sans KR", sans-serif;
  color: #374151;
}

.news-meta {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  margin-bottom: 12px;
  font-size: 14px;
  color: #6B7280;
}

.meta-item {
    display: flex;
    align-items: center;
    gap: 6px;
}

.meta-divider {
  border: none;
  border-top: 1px solid #E5E7EB;
  margin-bottom: 24px;
}

.news-content {
  font-size: 17px;
  line-height: 1.9;
  color: #1F2937;
  white-space: pre-wrap; 
  word-break: keep-all;
  margin-bottom: 32px;
}

.divider {
  border: none;
  border-top: 1px dashed #D1D5DB;
  margin: 32px 0;
}

.review-card {
  background-color: #F9FAFB;
  border: 1px solid #E5E7EB;
  border-radius: 12px;
  padding: 20px;
  box-shadow: 0 1px 3px 0 rgba(0, 0, 0, 0.1), 0 1px 2px 0 rgba(0, 0, 0, 0.06);
}

.review-header {
  display: flex;
  align-items: center;
  gap: 10px;
  color: #4B5563;
  margin-bottom: 16px;
}

.review-title {
  font-size: 18px;
  font-weight: 700;
  margin: 0;
  color: #1F2937;
}

.news-review {
  font-size: 16px;
  line-height: 1.8;
  color: #374151;
  margin: 0;
}

.loading-container, .error-container {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  padding: 60px 20px;
  text-align: center;
  font-size: 16px;
  color: #5e6165;
}

.spinner {
  width: 40px;
  height: 40px;
  border: 4px solid #e4e5e7;
  border-top-color: #4a90e2;
  border-radius: 50%;
  animation: spin 1s linear infinite;
  margin-bottom: 16px;
}

@keyframes spin {
  to { transform: rotate(360deg); }
}
</style>
