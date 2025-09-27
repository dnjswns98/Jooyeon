<template>
  <div class="news-container">
    <div class="toolbar">
      <div class="tabs">
        <button class="tab" :class="{ active: selectedTab === 'news' }" @click="selectedTab = 'news'">뉴스</button>
        <button class="tab" :class="{ active: selectedTab === 'disclosure' }" @click="selectedTab = 'disclosure'">공시</button>
      </div>
      <div class="filters">
        <button class="filter active">최신순</button>
        <button class="filter">관련도순</button>
      </div>
    </div>

    <div v-if="loading" class="loading-message">{{ selectedTab === 'news' ? '뉴스를' : '공시 정보를' }} 불러오는 중...</div>
    <div v-else-if="error" class="error-message">{{ error }}</div>

    <div v-else-if="selectedTab === 'news'">
      <div v-if="newsItems.length === 0" class="no-results">관련 뉴스가 없습니다.</div>
      <div v-else class="news-grid">
              <div v-for="item in newsItems" :key="item.link" class="news-card" @click="openNewsModal(item.link)">
                <img :src="item.image_url || 'https://via.placeholder.com/300x200'" alt="News image" class="news-image" />          <div class="news-content">
            <h3 class="news-title">{{ item.title }}</h3>
            <div class="news-footer">
              <span class="news-time">{{ formatTime(item.pubDate) }}</span>
              <span :class="['sentiment', getSentimentClass(item.sentiment)]">{{ item.sentiment }}</span>
            </div>
          </div>
        </div>
      </div>
    </div>

    <div v-else-if="selectedTab === 'disclosure'">
      <div v-if="disclosures.length === 0" class="no-results">해당 종목의 공시 정보가 없습니다.</div>
      <div v-else class="disclosure-list">
        <div v-for="disclosure in disclosures" :key="disclosure.rcept_no" class="disclosure-item">
          <div class="item-header">
            <h4 class="item-title">{{ disclosure.report_nm }}</h4>
            <span class="item-date">{{ disclosure.rcept_dt }}</span>
          </div>
          <p class="item-corp">{{ disclosure.corp_name }}</p>
          <a @click.prevent="openDisclosureModal(disclosure.rcept_no)" href="#" class="view-link">
            상세보기
          </a>
        </div>
        <button v-if="hasMoreDisclosures" @click="loadMoreDisclosures" :disabled="loading" class="load-more-button">
          더 보기
        </button>
      </div>
    </div>

    <NewsModal :visible="isModalVisible" :url="selectedNewsUrl" @close="closeNewsModal" />
    <DisclosureModal :visible="isDisclosureModalVisible" :url="selectedDisclosureUrl" @close="closeDisclosureModal" />
  </div>
</template>

<script setup>
import { ref, watch } from 'vue';
import { searchNews } from '@/api/stock/newsApi';
import { fetchDisclosures } from '@/api/stock/disclosureApi'; // Import disclosure API
import NewsModal from './NewsModal.vue';
import DisclosureModal from './DisclosureModal.vue';

const props = defineProps({
  stockCode: {
    type: String,
    required: true,
  },
});

const selectedTab = ref('news'); // Default to news tab

const newsItems = ref([]);
const disclosures = ref([]);
const loading = ref(false);
const error = ref(null);

const isModalVisible = ref(false);
const selectedNewsUrl = ref('');

const isDisclosureModalVisible = ref(false);
const selectedDisclosureUrl = ref('');

// Disclosure specific state
const disclosureCurrentPage = ref(1);
const hasMoreDisclosures = ref(true);

function openNewsModal(url) {
  selectedNewsUrl.value = url.replace("http://", "https://");
  isModalVisible.value = true;
}

function closeNewsModal() {
  isModalVisible.value = false;
  selectedNewsUrl.value = '';
}

function openDisclosureModal(rceptNo) {
  selectedDisclosureUrl.value = `https://dart.fss.or.kr/dsaf001/main.do?rcpNo=${rceptNo}`;
  isDisclosureModalVisible.value = true;
}

function closeDisclosureModal() {
  isDisclosureModalVisible.value = false;
  selectedDisclosureUrl.value = '';
}

async function fetchNews(code) {
  if (!code || selectedTab.value !== 'news') return;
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

async function fetchDisclosuresData(code, page = 1) {
  if (!code || selectedTab.value !== 'disclosure') return;
  loading.value = true;
  error.value = null;

  try {
    const response = await fetchDisclosures(code, { page_no: page });
    const data = response.data;

    if (data.list && Array.isArray(data.list)) {
      if (page === 1) {
        disclosures.value = data.list;
      } else {
        disclosures.value.push(...data.list);
      }
      disclosureCurrentPage.value = page;
      hasMoreDisclosures.value = data.list.length > 0; 
    } else {
      disclosures.value = [];
      hasMoreDisclosures.value = false;
    }
  } catch (err) {
    console.error('Error fetching disclosures:', err);
    error.value = err;
    hasMoreDisclosures.value = false;
  } finally {
    loading.value = false;
  }
}

const loadMoreDisclosures = () => {
  if (hasMoreDisclosures.value && !loading.value) {
    fetchDisclosuresData(props.stockCode, disclosureCurrentPage.value + 1);
  }
};

// Watch for stockCode or selectedTab changes to refetch data
watch([() => props.stockCode, selectedTab], ([newCode, newTab]) => {
  error.value = null; // Clear error on tab/code change
  if (newTab === 'news') {
    newsItems.value = []; // Clear disclosures when switching to news
    fetchNews(newCode);
  } else if (newTab === 'disclosure') {
    disclosures.value = []; // Clear news when switching to disclosures
    disclosureCurrentPage.value = 1;
    hasMoreDisclosures.value = true;
    fetchDisclosuresData(newCode);
  }
}, { immediate: true });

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
</script>

<style scoped>
.news-container {
  padding: 0;
  background-color: transparent;
}

.toolbar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 20px;
  padding: 20px 20px 0 20px;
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
  padding: 40px 20px;
  color: #888;
}

.news-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(280px, 1fr));
  gap: 20px;
  padding: 0 20px 20px 20px;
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

/* Disclosure specific styles */
.disclosure-list {
  display: grid;
  gap: 12px;
  padding: 0 20px 20px 20px;
}

.disclosure-item {
  padding: 12px;
  border: 1px solid #e9ecef;
  border-radius: 6px;
  background-color: #fdfdfd;
}

.item-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 5px;
}

.item-title {
  font-size: 15px;
  font-weight: 600;
  color: #2b3240;
  margin: 0;
  flex-grow: 1;
  margin-right: 10px;
}

.item-date {
  font-size: 13px;
  color: #7b8794;
  white-space: nowrap;
}

.item-corp {
  font-size: 13px;
  color: #555;
  margin-bottom: 8px;
}

.view-link {
  display: inline-block;
  padding: 5px 10px;
  background-color: #e0e7ff;
  color: #3f51b5;
  border-radius: 4px;
  text-decoration: none;
  font-size: 13px;
  font-weight: 500;
  transition: background-color 0.2s ease;
}

.view-link:hover {
  background-color: #c5cae9;
}

.load-more-button {
  display: block;
  width: 100%;
  padding: 10px;
  margin-top: 15px;
  background-color: #f0f2f5;
  color: #555;
  border: 1px solid #d9e2ef;
  border-radius: 6px;
  font-size: 14px;
  cursor: pointer;
  transition: background-color 0.2s ease;
}

.load-more-button:hover:not(:disabled) {
  background-color: #e0e2e5;
}

.load-more-button:disabled {
  background-color: #f7f8fa;
  color: #a0a0a0;
  cursor: not-allowed;
}
</style>
