import { defineStore } from 'pinia';
import { ref } from 'vue';
import { getSummary, getHoldings, getNewsArchive, getStocks } from '@/api/game/gameApi';

export const useGameStore = defineStore('game', () => {
    const selectedStockCode = ref(null);
    const selectedStockName = ref(null);
    const selectedStockPrice = ref(0);

    const portfolioSummary = ref(null);
    const holdings = ref([]);
    const newsArchive = ref([]);
    const stockList = ref([]); // 주식 종목 리스트
    const turnCounter = ref(0); // 턴 변경 감지용 카운터
    const isLoading = ref(false);

    function startLoading() {
        isLoading.value = true;
    }

    function finishLoading() {
        isLoading.value = false;
    }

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

    async function fetchStockList() {
        try {
            const response = await getStocks();
            stockList.value = response.data;
        } catch (error) {
            console.error("Failed to fetch stock list:", error);
        }
    }

    function selectStock(stock) {
        selectedStockCode.value = stock.id;
        selectedStockName.value = stock.name;
    }

    function updateSelectedStockPrice(price) {
        selectedStockPrice.value = price;
    }

    const currentTurnDate = ref(null);
    const nextTurnNews = ref([]);
    const showNextTurnNewsModal = ref(false);
    const isSingleNewsPurchaseMode = ref(false);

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
        isSingleNewsPurchaseMode.value = false;
    }

    function promptSingleNewsPurchase(newsItem) {
        isSingleNewsPurchaseMode.value = true;
        nextTurnNews.value = [newsItem];
        openNextTurnNewsModal();
    }

    function incrementTurnCounter() {
        turnCounter.value++;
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
        isSingleNewsPurchaseMode,
        newsArchive,
        stockList,
        turnCounter,
        isLoading,
        startLoading,
        finishLoading,
        selectStock, 
        updateSelectedStockPrice,
        fetchPortfolioData,
        fetchNewsArchive,
        fetchStockList,
        setCurrentTurnDate,
        setNextTurnNews,
        openNextTurnNewsModal,
        closeNextTurnNewsModal,
        promptSingleNewsPurchase,
        incrementTurnCounter
    };
});
