<script setup>
import { computed } from 'vue';
import { useGameStore } from '@/stores/game';
import { useToastStore } from '@/stores/toast';
import { buyNews } from '@/api/game/gameApi';
import Modal from '@/components/common/Modal.vue';

const gameStore = useGameStore();
const toastStore = useToastStore();

const showModal = computed(() => gameStore.showNextTurnNewsModal);
const newsItems = computed(() => gameStore.nextTurnNews);

const closeModal = () => {
  gameStore.closeNextTurnNewsModal();
};

const handleBuyNews = async (news) => {
  try {
    const purchased = await buyNews(news.newsId);
    toastStore.showToast('뉴스를 구매했습니다.', 'success');
    
    // Replace the paid news stub with the full news content locally
    const index = newsItems.value.findIndex(item => item.newsId === news.newsId);
    if (index !== -1) {
        newsItems.value[index] = purchased.data;
    }
    await Promise.all([
        gameStore.fetchPortfolioData(),
        gameStore.fetchNewsArchive()
    ]);
  } catch (error) {
    toastStore.showToast(error.response?.data?.message || '뉴스 구매에 실패했습니다.', 'error');
  }
};

const getTagInfo = (status) => {
  switch (status) {
    case 'POSITIVE': return { text: '긍정', class: 'tag-positive' };
    case 'NEGATIVE': return { text: '부정', class: 'tag-negative' };
    case 'NEUTRAL': return { text: '중립', class: 'tag-neutral' };
    default: return { text: '정보', class: 'tag-neutral' };
  }
};
</script>

<template>
  <Modal :show="showModal" @close="closeModal">
    <template #header>
      <h3>다음 턴 뉴스</h3>
    </template>
    <template #body>
      <div class="next-turn-news-container">
        <div class="news-grid">
          <div v-for="news in newsItems" :key="news.newsId" class="news-card">
            <template v-if="news.title">
                <header class="card-header">
                    <span :class="['news-tag', getTagInfo(news.status).class]">{{ getTagInfo(news.status).text }}</span>
                </header>
                <div class="card-body">
                    <h4 class="news-title">{{ news.title }}</h4>
                    <p class="news-content">{{ news.content }}</p>
                </div>
            </template>
            <template v-else>
                <header class="card-header">
                    <span class="news-tag tag-paid">유료</span>
                </header>
                <div class="card-body paid">
                    <h4>유료 기사</h4>
                    <p>내용을 확인하려면 구매하세요.</p>
                    <button @click="handleBuyNews(news)" class="buy-button">
                        {{ news.price.toLocaleString() }}원 구매
                    </button>
                </div>
            </template>
          </div>
        </div>
        <button @click="closeModal" class="confirm-button">확인</button>
      </div>
    </template>
  </Modal>
</template>

<style scoped>
.news-grid {
    display: grid;
    grid-template-columns: repeat(2, 1fr);
    grid-template-rows: repeat(2, 1fr);
    gap: 16px;
    margin-bottom: 24px;
}

.news-card {
    background-color: #F7F8FA;
    border: 1px solid #E4E5E7;
    border-radius: 12px;
    display: flex;
    flex-direction: column;
    padding: 16px;
}

.card-header {
    margin-bottom: 12px;
}

.card-body { flex-grow: 1; }
.card-body.paid {
    display: flex;
    flex-direction: column;
    align-items: center;
    justify-content: center;
    text-align: center;
    gap: 8px;
}
.card-body.paid h4 { margin: 0; font-size: 16px; }
.card-body.paid p { margin: 0; font-size: 14px; color: #5e6165; }

.card-footer {
    margin-top: 12px;
    padding-top: 12px;
    border-top: 1px solid #E4E5E7;
    font-size: 13px;
    color: #333;
}
.card-footer p { margin: 0; }

.news-tag { padding: 4px 8px; border-radius: 4px; font-size: 12px; font-weight: 700; white-space: nowrap; }
.tag-positive { background-color: #E6F6ED; color: #008D52; }
.tag-negative { background-color: #FEE7E7; color: #D64545; }
.tag-neutral { background-color: #ECEFF1; color: #5E6165; }
.tag-paid { background-color: #FFF8E1; color: #F9A825; }

.news-title { font-size: 15px; font-weight: 700; color: #242930; margin: 0 0 8px 0; line-height: 1.4; }
.news-content { font-size: 14px; color: #5e6165; margin: 0; line-height: 1.6; }

.buy-button { background-color: #4a90e2; color: white; border: none; border-radius: 6px; padding: 8px 16px; font-size: 14px; cursor: pointer; }
.confirm-button { width: 100%; padding: 12px; background-color: #242930; color: white; border: none; border-radius: 8px; font-size: 16px; font-weight: 700; cursor: pointer; }
</style>