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
const isSingleMode = computed(() => gameStore.isSingleNewsPurchaseMode);

const closeModal = () => {
  gameStore.closeNextTurnNewsModal();
};

const handleBuyNews = async (news) => {
  try {
    const purchased = await buyNews(news.newsId);
    toastStore.showToast('뉴스를 구매했습니다.', 'success');
    
    const index = newsItems.value.findIndex(item => item.newsId === news.newsId);
    if (index !== -1) {
        newsItems.value[index] = purchased.data;
    }
    await Promise.all([
        gameStore.fetchPortfolioData(),
        gameStore.fetchNewsArchive()
    ]);

    // If in single mode, close the modal after purchase
    if (isSingleMode.value) {
        closeModal();
    }

  } catch (error) {
    toastStore.showToast(error.response?.data?.message || '뉴스 구매에 실패했습니다.', 'error');
  }
};

const getTagInfo = (status) => {
  switch (status) {
    case 'POSITIVE': return { text: '호재', class: 'tag-positive' };
    case 'NEGATIVE': return { text: '악재', class: 'tag-negative' };
    case 'NEUTRAL': return { text: '중립', class: 'tag-neutral' };
    default: return { text: '정보', class: 'tag-neutral' };
  }
};
</script>

<template>
  <Modal :show="showModal" @close="closeModal" max-width="max-w-4xl">
    <template #header>
      <h3 class="modal-title">{{ isSingleMode ? '프리미엄 정보 구매' : '다음 턴 주요 뉴스' }}</h3>
    </template>
    <template #body>
      <div class="next-turn-news-container">
        <p v-if="!isSingleMode" class="modal-subtitle">새로운 턴이 시작되었습니다. 아래 뉴스들을 확인하고 투자에 참고하세요.</p>
        <div :class="['news-grid', { 'single-mode': isSingleMode }]">
          <div v-for="news in newsItems" :key="news.newsId" 
               :class="['news-card', { 'paid-card': !news.title }]">
            
            <!-- Unlocked News Card -->
            <template v-if="news.title">
                <header class="card-header">
                    <span :class="['news-tag', getTagInfo(news.status).class]">{{ getTagInfo(news.status).text }}</span>
                </header>
                <div class="card-body">
                    <h4 class="news-title">{{ news.title }}</h4>
                    <p class="news-content">{{ news.content }}</p>
                </div>
            </template>

            <!-- Locked (Paid) News Card -->
            <template v-else>
                <div class="card-body paid-body">
                    <div class="paid-icon">
                        <svg xmlns="http://www.w3.org/2000/svg" width="32" height="32" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><rect x="3" y="11" width="18" height="11" rx="2" ry="2"></rect><path d="M7 11V7a5 5 0 0 1 10 0v4"></path></svg>
                    </div>
                    <h4 class="paid-title">프리미엄 정보</h4>
                    <p class="paid-description">이 정보는 투자에 중요한 영향을 미칠 수 있습니다.</p>
                    <button @click="handleBuyNews(news)" class="buy-button">
                        <span class="price">{{ news.price.toLocaleString() }}원</span>
                        <span class="action-text">정보 확인하기</span>
                    </button>
                </div>
            </template>
          </div>
        </div>
        <button v-if="!isSingleMode" @click="closeModal" class="confirm-button">확인</button>
      </div>
    </template>
  </Modal>
</template>

<style scoped>
.modal-title {
  font-size: 22px;
  font-weight: 700;
  color: #1a202c;
}

.modal-subtitle {
  font-size: 25px;
  color: #5e6165;
  margin-top: -12px;
  margin-bottom: 24px;
  text-align: center;
}

.news-grid {
    display: grid;
    grid-template-columns: repeat(auto-fit, minmax(350px, 1fr));
    gap: 20px;
    margin-bottom: 24px;
}

.news-grid.single-mode {
    display: flex;
    justify-content: center;
    align-items: center;
    padding: 20px 0;
}

.news-grid.single-mode .news-card {
    max-width: 450px;
    width: 100%;
}

.news-card {
    background-color: #FFFFFF;
    border: 1px solid #E4E5E7;
    border-radius: 16px;
    display: flex;
    flex-direction: column;
    padding: 20px;
    transition: transform 0.2s ease, box-shadow 0.2s ease;
    box-shadow: 0 1px 2px -1px rgba(0, 0, 0, 0.10), 0 1px 3px 0 rgba(0, 0, 0, 0.10);
}

.news-card:hover {
  transform: translateY(-4px);
  box-shadow: 0 4px 6px -1px rgba(0, 0, 0, 0.1), 0 2px 4px -1px rgba(0, 0, 0, 0.06);
}

.card-header {
    margin-bottom: 12px;
}

.card-body { 
  flex-grow: 1; 
}

.news-tag { 
  padding: 5px 10px; 
  border-radius: 8px; 
  font-size: 12px; 
  font-weight: 700; 
  white-space: nowrap; 
}
.tag-positive { background-color: #E6F6ED; color: #008D52; }
.tag-negative { background-color: #FEE7E7; color: #D64545; }
.tag-neutral { background-color: #ECEFF1; color: #5E6165; }

.news-title { 
  font-size: 20px; 
  font-weight: 700; 
  color: #242930; 
  margin: 0 0 8px 0; 
  line-height: 1.4; 
}
.news-content { 
  font-size: 18px; 
  color: #5e6165; 
  margin: 0; 
  line-height: 1.6; 
}

/* Paid Card Specific Styles */
.paid-card {
  background: linear-gradient(145deg, #f0f2f5, #ffffff);
  border: 1px solid #d1d9e6;
}

.paid-body {
    display: flex;
    flex-direction: column;
    align-items: center;
    justify-content: center;
    text-align: center;
    gap: 12px;
    height: 100%;
}

.paid-icon {
  width: 50px;
  height: 50px;
  border-radius: 50%;
  background-color: #e2e8f0;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #4a5568;
  margin-bottom: 8px;
}

.paid-title {
  font-size: 18px;
  font-weight: 700;
  color: #2d3748;
  margin: 0;
}

.paid-description {
  font-size: 14px;
  color: #718096;
  margin: 0;
  max-width: 200px;
}

.buy-button { 
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  width: 100%;
  background-color: #2d3748; 
  color: white; 
  border: none; 
  border-radius: 12px; 
  padding: 12px 16px; 
  font-size: 16px; 
  cursor: pointer; 
  transition: background-color 0.2s;
  margin-top: 16px;
  box-shadow: 0 4px 6px -1px rgba(45, 55, 72, 0.2);
}

.buy-button:hover {
  background-color: #1a202c;
}

.buy-button .price {
  font-size: 16px;
  font-weight: 700;
  line-height: 1;
}

.buy-button .action-text {
  font-size: 12px;
  font-weight: 500;
  opacity: 0.8;
}

.confirm-button { 
  width: 100%; 
  padding: 14px; 
  background-color: #1a202c; 
  color: white; 
  border: none; 
  border-radius: 12px; 
  font-size: 16px; 
  font-weight: 700; 
  cursor: pointer; 
  transition: background-color 0.2s;
}

.confirm-button:hover {
  background-color: #4a5568;
}
</style>