import { defineStore } from 'pinia';
import { ref } from 'vue';
import { getSummary, getHoldings, getNewsArchive } from '@/api/game/gameApi';

export const useGameStore = defineStore('game', () => {
    const selectedStockCode = ref(null);
    const selectedStockName = ref(null);
    const selectedStockPrice = ref(0);

    const portfolioSummary = ref(null);
    const holdings = ref([]);
    const newsArchive = ref([]);

    async function fetchPortfolioData() {
        try {
            const [summaryRes, holdingsRes] = await Promise.all([
                getSummary(),
                getHoldings(),
            ]);
            portfolioSummary.value = summaryRes.data;
            holdings.value = holdingsRes.data;
        } catch (error) {
            console.error("Failed to fetch portfolio data:", error);
        }
    }

    async function fetchNewsArchive() {
        try {
            const response = await getNewsArchive();
            newsArchive.value = response.data;
        } catch (error) {
            console.error("Failed to fetch news archive:", error);
            newsArchive.value = [];
        }
    }

    function selectStock(stock) {
        selectedStockCode.value = stock.id;
        selectedStockName.value = stock.name;
        // The price is now managed by the chart panel, let's add an action for that
    }

    function updateSelectedStockPrice(price) {
        selectedStockPrice.value = price;
    }

    const currentTurnDate = ref(null);
    const nextTurnNews = ref([]);
    const showNextTurnNewsModal = ref(false);

    function setCurrentTurnDate(date) {
        currentTurnDate.value = date;
    }

    function setNextTurnNews(news) {
        nextTurnNews.value = news;
    }

    function openNextTurnNewsModal() {
        showNextTurnNewsModal.value = true;
    }

    function closeNextTurnNewsModal() {
        showNextTurnNewsModal.value = false;
        nextTurnNews.value = [];
    }

    return { 
        selectedStockCode, 
        selectedStockName, 
        selectedStockPrice, 
        portfolioSummary, 
        holdings, 
        currentTurnDate,
        nextTurnNews,
        showNextTurnNewsModal,
        newsArchive,
        selectStock, 
        updateSelectedStockPrice,
        fetchPortfolioData,
        fetchNewsArchive,
        setCurrentTurnDate,
        setNextTurnNews,
        openNextTurnNewsModal,
        closeNextTurnNewsModal
    };
});
