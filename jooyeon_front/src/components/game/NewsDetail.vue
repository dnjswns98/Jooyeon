<template>
  <div v-if="isLoading" class="loading">Loading...</div>
  <div v-else-if="error" class="error">{{ error }}</div>
  <div v-else-if="newsDetail" class="news-detail-container">
    <p class="news-content">{{ newsDetail.content }}</p>
    <div v-if="review">
    <hr class="divider" />
    <h3 class="review-title">뉴스 한줄평</h3>
    <p class="news-review">{{ newsDetail.review }}</p>
    </div>
  </div>
</template>

<script setup>
import { ref, onMounted, watch } from 'vue';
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
const review = ref(true);
const fetchDetails = async (id) => {
  if (!id) return;
  isLoading.value = true;
  error.value = '';
  try {
    const response = await getNewsDetails(id);
    newsDetail.value = response.data;
    if(newsDetail.value.review == null)
      review.value = false;

  } catch (err) {
    console.error("Failed to fetch news details:", err);
    error.value = err.response?.data?.message || '뉴스 상세 정보를 불러오는 데 실패했습니다.';
  } finally {
    isLoading.value = false;
  }
};

watch(() => props.newsId, (newId) => {
  fetchDetails(newId);
}, { immediate: true });

</script>

<style scoped>
.news-detail-container {
  font-family: "Noto Sans KR", sans-serif;
}

.news-content {
  font-size: 16px;
  line-height: 1.8;
  color: #333;
  white-space: pre-wrap; /* Preserve whitespace and newlines */
}

.divider {
  border: none;
  border-top: 1px solid #e4e5e7;
  margin: 24px 0;
}

.review-title {
  font-size: 18px;
  font-weight: 700;
  margin-bottom: 12px;
}

.news-review {
  font-size: 16px;
  line-height: 1.7;
  color: #555;
  background-color: #f7f8fa;
  padding: 16px;
  border-radius: 8px;
}

.loading, .error {
  text-align: center;
  padding: 40px;
  font-size: 16px;
}
</style>
