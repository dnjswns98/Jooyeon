<script setup>
import { ref, computed, watch } from 'vue';
import { RouterLink, useRouter } from 'vue-router';
import { useAuthStore } from '@/stores/auth';
import { searchStocks } from '@/api/stock/stockInfoApi';

import { useRecentlyViewedStore } from '@/stores/recentlyViewedStore';

const isMenuOpen = ref(false);
const authStore = useAuthStore();
const router = useRouter();
const recentlyViewedStore = useRecentlyViewedStore();

const searchKeyword = ref('');
const searchResults = ref([]);
const isSearchFocused = ref(false);
let debounceTimer = null;

const nickname = computed(() => authStore.nickname);
const isLoggedIn = computed(() => !!authStore.accessToken);
function handleDebouncedInput(e){
  searchKeyword.value = e.target.value;
}


const toggleMenu = () => {
  isMenuOpen.value = !isMenuOpen.value;
};

const handleLogout = () => {
  authStore.logout();
};

const performSearch = () => {
  if (searchKeyword.value.trim()) {
    router.push({ path: '/stock', query: { q: searchKeyword.value.trim() } });
    searchKeyword.value = '';
    searchResults.value = [];
  }
};

const handleSearchFocus = () => {
  isSearchFocused.value = true;
};

const handleSearchBlur = () => {
  setTimeout(() => {
    isSearchFocused.value = false;
  }, 200);
};
watch( searchKeyword ,async (newValue) => {
      if (newValue.trim() === '') {
        // 검색어가 비어있을 경우 결과 초기화
        searchResults.value = [];

      } else {
        try {
          // searchStocks 함수는 비동기 함수라고 가정
          const response = await searchStocks(newValue, 0, 7);
          searchResults.value = response.data.content;
        } catch (error) {
          console.error('검색 중 오류 발생:', error);
          // 에러 처리 로직 추가
        }
      }
    }
)
const selectStock = (stock) => {
  recentlyViewedStore.addStock(stock);
  searchKeyword.value = '';
  searchResults.value = [];
  router.push({ path: '/stock', query: { q: stock.name } });
};
</script>

<template>
  <div class="header">
    <nav>
      <div class="logo">
        <div class="logo_icon">
          <svg xmlns="http://www.w3.org/2000/svg" width="16" height="16" viewBox="0 0 16 16" fill="none">
            <path d="M4 7.3335H6.66667" stroke="white" stroke-width="1.33333" stroke-linecap="round" stroke-linejoin="round"/>
            <path d="M5.33398 6V8.66667" stroke="white" stroke-width="1.33333" stroke-linecap="round" stroke-linejoin="round"/>
            <path d="M10 8H10.0067" stroke="white" stroke-width="1.33333" stroke-linecap="round" stroke-linejoin="round"/>
            <path d="M12 6.6665H12.0067" stroke="white" stroke-width="1.33333" stroke-linecap="round" stroke-linejoin="round"/>
            <path d="M11.5473 3.3335H4.45398C3.79417 3.33365 3.15784 3.57841 2.66801 4.02047C2.17817 4.46253 1.86962 5.07049 1.80198 5.72683C1.79798 5.7615 1.79532 5.79416 1.79065 5.82816C1.73665 6.2775 1.33398 9.6375 1.33398 10.6668C1.33398 11.1973 1.5447 11.706 1.91977 12.081C2.29484 12.4561 2.80355 12.6668 3.33398 12.6668C4.00065 12.6668 4.33398 12.3335 4.66732 12.0002L5.60998 11.0575C5.85997 10.8074 6.19906 10.6669 6.55265 10.6668H9.44865C9.80224 10.6669 10.1413 10.8074 10.3913 11.0575L11.334 12.0002C11.6673 12.3335 12.0007 12.6668 12.6673 12.6668C13.1978 12.6668 13.7065 12.4561 14.0815 12.081C14.4566 11.706 14.6673 11.1973 14.6673 10.6668C14.6673 9.63683 14.2647 6.2775 14.2107 5.82816C14.206 5.79483 14.2033 5.7615 14.1993 5.7275C14.1318 5.07104 13.8234 4.46292 13.3335 4.02072C12.8437 3.57852 12.2072 3.33367 11.5473 3.3335Z" stroke="white" stroke-width="1.33333" stroke-linecap="round" stroke-linejoin="round"/>
          </svg>
        </div>
        <h1>증권</h1>
      </div>

      <div class="nav-links" :class="{ open: isMenuOpen }">
        <ul class="menu">
          <li><RouterLink to="/">홈</RouterLink></li>
          <li><RouterLink to="/stock">주식목록</RouterLink></li>
<!--          <li><RouterLink to="/news">뉴스</RouterLink></li>-->
          <li><RouterLink to="/my-account">내계좌</RouterLink></li>
          <li><RouterLink to="/game">주식게임</RouterLink></li>
        </ul>

        <div class="right-actions">
          <button class="theme-toggle">
            <svg xmlns="http://www.w3.org/2000/svg" width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
              <circle cx="12" cy="12" r="5"></circle>
              <line x1="12" y1="1" x2="12" y2="3"></line>
              <line x1="12" y1="21" x2="12" y2="23"></line>
              <line x1="4.22" y1="4.22" x2="5.64" y2="5.64"></line>
              <line x1="18.36" y1="18.36" x2="19.78" y2="19.78"></line>
              <line x1="1" y1="12" x2="3" y2="12"></line>
              <line x1="21" y1="12" x2="23" y2="12"></line>
              <line x1="4.22" y1="19.78" x2="5.64" y2="18.36"></line>
              <line x1="18.36" y1="5.64" x2="19.78" y2="4.22"></line>
            </svg>
          </button>
          <div class="search">
            <div class="search_icon">
              <svg xmlns="http://www.w3.org/2000/svg" width="17" height="16" viewBox="0 0 17 16" fill="none">
                <path d="M7.48372 12.6667C10.4292 12.6667 12.8171 10.2789 12.8171 7.33333C12.8171 4.38781 10.4292 2 7.48372 2C4.53821 2 2.15039 4.38781 2.15039 7.33333C2.15039 10.2789 4.53821 12.6667 7.48372 12.6667Z" stroke="#242930" stroke-width="1.33333" stroke-linecap="round" stroke-linejoin="round"/>
                <path d="M14.1499 14L11.2832 11.1333" stroke="#242930" stroke-width="1.33333" stroke-linecap="round" stroke-linejoin="round"/>
              </svg>
            </div>
            <input type="text" placeholder="종목을 검색하세요" :value="searchKeyword" @input="handleDebouncedInput" @keydown.enter="performSearch" @focus="handleSearchFocus" @blur="handleSearchBlur"/>
            <div v-if="isSearchFocused && searchResults.length > 0" class="search-results">
              <ul>
                <li v-for="stock in searchResults" :key="stock.stockCode" @click="selectStock(stock)">
                  <span class="stock-name">{{ stock.name }}</span>
                  <span class="stock-code">{{ stock.stockCode }}</span>
                </li>
              </ul>
            </div>
          </div>
          <div v-if="isLoggedIn" class="user-info">
            <span class="nickname">{{ nickname }}님</span>
            <button @click="handleLogout" class="login">로그아웃</button>
          </div>
          <router-link v-else to="/login" custom v-slot="{ navigate }">
            <button @click="navigate" class="login">로그인</button>
          </router-link>
        </div>
      </div>

      <button class="hamburger" @click="toggleMenu">
        <span class="bar"></span>
        <span class="bar"></span>
        <span class="bar"></span>
      </button>
    </nav>
  </div>
</template>

<style scoped>
.header{
  display: flex;
  align-items: center;
  border-radius: 12px;
  border: 1px solid #E4E5E7;
  background: #F7F8FA;
  box-shadow: 0 1px 2px -1px rgba(0, 0, 0, 0.10), 0 1px 3px 0 rgba(0, 0, 0, 0.10);
  padding: 1em 1.5em;
  position: relative;
  z-index: 2;
}
nav{
  display: flex;
  align-items: center;
  justify-content: space-between;
  width: 100%;
}
.header .logo{
  display: flex;
  align-items: center;
}
.header h1{
  color: #242930;
  font-family: "Noto Sans KR", sans-serif;
  font-size: 1.5em;
  font-style: normal;
  font-weight: 700;
}
.logo_icon{
  border-radius: 50%;
  background: #008D52;
  padding: 0.5em;
  display: flex;
  align-items: center;
  justify-content: center;
  margin-right :0.5em;
}

.nav-links {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-grow: 1;
  margin: 0 2em;
}

.right-actions {
  display: flex;
  align-items: center;
  gap: 12px;
}


.menu{
  display: flex;
  list-style: none;
  padding: 0;
  margin: 0;
  gap: 1em;
}
.menu li{
  padding: 0.5em 0.25em;
  border-bottom: 2px solid transparent;
}
.menu li a{
  text-decoration: none;
  color: #5E6165;
  font-weight: 500;
  white-space: nowrap;
  transition: color 0.2s;
}
.menu li:hover a {
  color: #242930;
}


.menu li a.router-link-exact-active {
  font-weight: 700;
  color: #242930;
  border-bottom: 2px solid #242930; /* 밑줄 효과 */
}


.theme-toggle {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 36px;
  height: 36px;
  border-radius: 50%;
  background-color: #ECEFF1;
  border: none;
  cursor: pointer;
  color: #5E6165;
}
.search{
  position: relative; /* Add this for positioning the dropdown */
  display: flex;
  align-items: center;
  border-radius: 8px;
  background: white;
  padding: 0.5em 1em;
  border: 1px solid #E4E5E7;
}

.search-results {
  position: absolute;
  top: 110%;
  left: 0;
  right: 0;
  background-color: white;
  border: 1px solid #E4E5E7;
  border-radius: 8px;
  box-shadow: 0 4px 6px rgba(0,0,0,0.1);
  z-index: 100;
  max-height: 300px;
  overflow-y: auto;
}

.search-results ul {
  list-style: none;
  margin: 0;
  padding: 0;
}

.search-results li {
  display: flex;
  justify-content: space-between;
  padding: 10px 15px;
  cursor: pointer;
  transition: background-color 0.2s;
}

.search-results li:hover {
  background-color: #f7f8fa;
}

.search-results .stock-name {
  font-weight: 500;
  color: #242930;
}

.search-results .stock-code {
  color: #5E6165;
  font-size: 0.9em;
}

.search input{
  border: none;
  outline: none;
  margin-left: 5px;
  width: 150px;
  background: transparent;
}
.search_icon {
  display: flex;
  align-items: center;
}
.login{
  border: none;
  border-radius: 6px;
  background: #2B7FFF;
  box-shadow: 0 1px 2px 0 rgba(0, 0, 0, 0.05);
  color: #FFF;
  padding: 0.6em 1.2em;
  text-align: center;
  font-family: "Noto Sans KR", sans-serif;
  font-size: 14px;
  font-style: normal;
  font-weight: 500;
  line-height: 20px;
  cursor: pointer;
  white-space: nowrap;
}

.hamburger {
  display: none;
  flex-direction: column;
  justify-content: space-around;
  width: 2rem;
  height: 2rem;
  background: transparent;
  border: none;
  cursor: pointer;
  padding: 0;
  z-index: 10;
}
.hamburger:focus {
  outline: none;
}
.hamburger .bar {
  width: 2rem;
  height: 0.25rem;
  background: #242930;
  border-radius: 10px;
  transition: all 0.3s linear;
  position: relative;
  transform-origin: 1px;
}

@media (max-width: 992px) {
  .header {
    padding: 0.75em 1em;
  }

  .hamburger {
    display: flex;
  }

  .nav-links {
    display: none;
    position: absolute;
    top: 100%;
    left: 0;
    right: 0;
    background: #F7F8FA;
    box-shadow: 0 4px 6px rgba(0,0,0,0.1);
    padding: 0;
    flex-direction: column;
    align-items: stretch;
    z-index: 1;
    border: 1px solid #E4E5E7;
    border-top: none;
    border-radius: 0 0 12px 12px;
    margin: 0;
  }

  .nav-links.open {
    display: flex;
  }

  .menu {
    flex-direction: column;
    width: 100%;
    margin: 0;
    padding: 1em 0;
    gap: 0;
  }

  .menu li {
    text-align: center;
    margin: 0;
    padding: 0.75em 1em;
    border-bottom: 1px solid #E4E5E7;
  }
  .menu li.active {
    border-bottom: 1px solid #E4E5E7;
    background-color: #e4e5e7;
  }
  .menu li:last-child {
    border-bottom: none;
  }

  .right-actions {
    flex-direction: column;
    width: 100%;
    padding: 1em;
    gap: 1em;
    border-top: 1px solid #E4E5E7;
  }

  .search {
    width: 100%;
    box-sizing: border-box;
  }
  .search input {
    width: 100%;
  }

  .login {
    width: 100%;
  }
  .theme-toggle {
    display: none;
  }
}
</style>
