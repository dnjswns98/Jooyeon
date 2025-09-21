<template>
  <div class="news-container">
    <div class="toolbar">
      <div class="tabs">
        <button class="tab active">뉴스</button>
        <button class="tab">공시</button>
      </div>
      <div class="filters">
        <button class="filter active">최신순</button>
        <button class="filter">관련도순</button>
      </div>
    </div>
    <div v-if="loading" class="loading-message">뉴스를 불러오는 중...</div>
    <div v-else-if="error" class="error-message">{{ error }}</div>
    <div v-else-if="newsItems.length === 0" class="no-results">관련 뉴스가 없습니다.</div>
    <div v-else class="news-grid">
      <div v-for="item in newsItems" :key="item.link" class="news-card" @click="openNewsModal(item.link)">
        <img :src="item.imageUrl || 'https://via.placeholder.com/300x200'" alt="News image" class="news-image" />
        <div class="news-content">
          <h3 class="news-title">{{ item.title }}</h3>
          <div class="news-footer">
            <span class="news-time">{{ formatTime(item.pubDate) }}</span>
            <span :class="['sentiment', getSentimentClass(item.sentiment)]">{{ item.sentiment }}</span>
          </div>
        </div>
      </div>
    </div>
    <NewsModal :visible="isModalVisible" :url="selectedNewsUrl" @close="closeNewsModal" />
  </div>
</template>

<script setup>
import { ref, watch } from 'vue';
import { searchNews } from '@/api/stock/newsApi';
import NewsModal from './NewsModal.vue';

const props = defineProps({
  stockCode: {
    type: String,
    required: true,
  },
});

const newsItems = ref([]);
const loading = ref(false);
const error = ref(null);

const isModalVisible = ref(false);
const selectedNewsUrl = ref('');

function openNewsModal(url) {
  selectedNewsUrl.value = url;
  isModalVisible.value = true;
}

function closeNewsModal() {
  isModalVisible.value = false;
  selectedNewsUrl.value = '';
}

async function fetchNews(code) {
  if (!code) return;
  loading.value = true;
  error.value = null;
  try {
    const data = await searchNews(code, 12); // 12개 뉴스 요청
    newsItems.value = data.news_items || [];
  } catch (e) {
    error.value = e?.response?.data?.message || e?.message || '뉴스 요청 실패';
    newsItems.value = [];
  } finally {
    loading.value = false;
  }
}

function formatTime(pubDate) {
  if (!pubDate) return '';
  const now = new Date();
  const newsDate = new Date(pubDate);
  const diffMinutes = Math.floor((now - newsDate) / (1000 * 60));

  if (diffMinutes < 60) {
    return `${diffMinutes}분 전`;
  }
  const diffHours = Math.floor(diffMinutes / 60);
  if (diffHours < 24) {
    return `${diffHours}시간 전`;
  }
  const diffDays = Math.floor(diffHours / 24);
  return `${diffDays}일 전`;
}

function getSentimentClass(sentiment) {
  if (!sentiment) return 'neutral';
  const s = sentiment.toLowerCase();
  if (s.includes('positive') || s.includes('긍정')) return 'positive';
  if (s.includes('negative') || s.includes('부정')) return 'negative';
  return 'neutral';
}

// stockCode가 변경될 때마다 뉴스를 다시 가져옵니다.
watch(() => props.stockCode, (newCode) => {
  fetchNews(newCode);
}, { immediate: true });

</script>

<style scoped>
.news-container {
  padding: 20px;
  background-color: #fff;
}

.toolbar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 20px;
}

.tabs, .filters {
  display: flex;
  gap: 10px;
}

.tab, .filter {
  background: none;
  border: none;
  cursor: pointer;
  font-size: 16px;
  color: #888;
  padding: 5px 10px;
}

.tab.active, .filter.active {
  color: #000;
  font-weight: bold;
  border-bottom: 2px solid #000;
}

.loading-message, .error-message, .no-results {
  text-align: center;
  padding: 40px;
  color: #888;
}

.news-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(280px, 1fr));
  gap: 20px;
}

.news-card {
  border-radius: 8px;
  overflow: hidden;
  box-shadow: 0 2px 8px rgba(0,0,0,0.1);
  transition: transform 0.2s ease-in-out;
  cursor: pointer;
}

.news-card:hover {
  transform: translateY(-5px);
}

.news-image {
  width: 100%;
  height: 180px;
  object-fit: cover;
  background-color: #f0f0f0;
}

.news-content {
  padding: 15px;
}

.news-title {
  font-size: 16px;
  font-weight: 600;
  margin: 0 0 10px 0;
  line-height: 1.4;
  height: 4.2em; /* 3 lines */
  overflow: hidden;
  text-overflow: ellipsis;
  display: -webkit-box;
  -webkit-line-clamp: 3;
  -webkit-box-orient: vertical;
}

.news-footer {
  display: flex;
  justify-content: space-between;
  align-items: center;
  font-size: 12px;
  color: #888;
}

.sentiment {
  padding: 3px 8px;
  border-radius: 12px;
  font-weight: 500;
}

.sentiment.positive {
  background-color: #e7f3ff;
  color: #1a73e8;
}

.sentiment.negative {
  background-color: #fce8e6;
  color: #d93025;
}

.sentiment.neutral {
  background-color: #f1f3f4;
  color: #5f6368;
}
</style>
