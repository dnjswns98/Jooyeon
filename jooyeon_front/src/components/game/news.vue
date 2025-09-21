<script setup>
import { computed, watch, onMounted, ref } from 'vue';
import { useGameStore } from '@/stores/game';
import { useToastStore } from '@/stores/toast';
import { buyNews } from '@/api/game/gameApi';
import Modal from '@/components/common/Modal.vue';
import NewsDetail from '@/components/game/NewsDetail.vue';

const gameStore = useGameStore();
const toastStore = useToastStore();

// Use the store's state
const newsItems = computed(() => gameStore.newsArchive);

const isModalVisible = ref(false);
const selectedNews = ref(null);

const currentTurnDate = computed(() => gameStore.currentTurnDate);

const modalTitle = computed(() => {
    if (!selectedNews.value) return '';
    const tag = getTagInfo(selectedNews.value.status).text;
    return `[${tag}] ${selectedNews.value.title}`;
});

const handleBuyNews = async (newsId) => {
  try {
    await buyNews(newsId);
    toastStore.showToast('뉴스를 구매했습니다.', 'success');
    // Refetch both news and portfolio data from the store
    await Promise.all([gameStore.fetchNewsArchive(), gameStore.fetchPortfolioData()]);
  } catch (error) {
    toastStore.showToast(error.response?.data?.message || '뉴스 구매에 실패했습니다.', 'error');
  }
};

const showNewsDetail = (news) => {
  if (!news.title) return;
  selectedNews.value = news;
  isModalVisible.value = true;
};

const closeModal = () => {
  isModalVisible.value = false;
  selectedNews.value = null;
};

const getTagInfo = (status) => {
  switch (status) {
    case 'POSITIVE':
      return { text: '긍정', class: 'tag-positive' };
    case 'NEGATIVE':
      return { text: '부정', class: 'tag-negative' };
    case 'NEUTRAL':
      return { text: '중립', class: 'tag-neutral' };
    default:
      return { text: '정보', class: 'tag-neutral' };
  }
};

const formatDate = (dateString) => {
    if (!dateString) return '';
    const date = new Date(dateString);
    return `${date.getMonth() + 1}/${date.getDate()}`;
}

// Fetch data using the store's action
watch(currentTurnDate, () => gameStore.fetchNewsArchive());
onMounted(() => gameStore.fetchNewsArchive());

</script>

<template>
  <div class="market-news-container">
    <div class="market-news-body">
    <h2 class="panel-title">시장 상황</h2>
    <ul class="news-list">
      <li v-for="news in newsItems" :key="news.newsId" class="news-item" @click="showNewsDetail(news)">
        <template v-if="news.title">
          <span :class="['news-tag', getTagInfo(news.status).class]">
            {{ getTagInfo(news.status).text }}
          </span>
          <p class="news-title">{{ news.title }}</p>
          <span class="news-date">{{ formatDate(news.turnDate) }}</span>
        </template>
        <template v-else>
            <span class="news-tag tag-paid">유료</span>
            <p class="news-title">유료 기사입니다. 내용을 확인하려면 구매하세요.</p>
            <button @click.stop="handleBuyNews(news.newsId)" class="buy-button">
                {{ news.price.toLocaleString() }}원 보기
            </button>
        </template>
      </li>
    </ul>
    </div>
  </div>

  <Modal :show="isModalVisible" @close="closeModal">
    <template #header>
      <h3>{{ modalTitle }}</h3>
    </template>
    <template #body>
      <NewsDetail v-if="selectedNews" :news-id="selectedNews.newsId" />
    </template>
  </Modal>
</template>

<style scoped>
.market-news-container {
  width: 100%;
  font-family: "Noto Sans KR", sans-serif;
  box-shadow: 0 4px 12px rgba(0, 0, 0, 0.05);
  box-sizing: border-box;
  display: flex;
  flex-direction: column;
  padding: 10px 0px 10px 0px;
}
.market-news-body{
  padding: 16px;
  overflow-y: auto;
}
.panel-title {
  font-size: 18px;
  font-weight: 700;
  color: #242930;
  margin-bottom: 16px;
}

.news-list {
  list-style: none;
  padding: 0;
  margin: 0;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.news-item {
  display: flex;
  align-items: center;
  padding: 12px 16px;
  background-color: #F7F8FA;
  border-radius: 8px;
  gap: 12px;
  border: 1px solid #E4E5E7;
  transition: background-color 0.2s;
}

.news-item:hover {
  background-color: #EFF3F6;
  cursor: pointer;
}

.news-tag {
  padding: 4px 8px;
  border-radius: 4px;
  font-size: 12px;
  font-weight: 700;
  white-space: nowrap;
}

.tag-positive { background-color: #E6F6ED; color: #008D52; }
.tag-negative { background-color: #FEE7E7; color: #D64545; }
.tag-neutral { background-color: #ECEFF1; color: #5E6165; }
.tag-paid { background-color: #FFF8E1; color: #F9A825; }

.news-title {
  flex-grow: 1;
  font-size: 14px;
  font-weight: 500;
  color: #242930;
  margin: 0;
  line-height: 1.4;
}

.news-date {
  font-size: 12px;
  color: #8C9199;
  white-space: nowrap;
}

.buy-button {
    background-color: #4a90e2;
    color: white;
    border: none;
    border-radius: 6px;
    padding: 6px 12px;
    font-size: 13px;
    font-weight: 500;
    cursor: pointer;
    white-space: nowrap;
    transition: background-color 0.2s;
}

.buy-button:hover {
    background-color: #357abd;
}

.news-list::-webkit-scrollbar { width: 6px; }
.news-list::-webkit-scrollbar-thumb { background-color: #E4E5E7; border-radius: 3px; }
.news-list::-webkit-scrollbar-track { background-color: transparent; }
</style>
