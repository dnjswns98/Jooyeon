<script setup>
import { ref } from 'vue';

// 뉴스 데이터 예시입니다.
// 실제로는 API 호출 등을 통해 동적으로 가져오게 됩니다.
const newsItems = ref([
  {
    id: 1,
    type: 'positive', // 'positive', 'negative', 'neutral', 'overseas' 등
    title: '삼성전자, HBM 증설 가속... 4분기부터 고객사 확대 기대',
    date: '8/27',
  },
  {
    id: 2,
    type: 'positive',
    title: '일론 머스크 "I Love Samsung" 극찬',
    date: '8/26',
  },
  {
    id: 3,
    type: 'positive',
    title: 'K-콘텐츠 수출액 150억 달러 돌파... 역대 최고',
    date: '8/25',
  },
  {
    id: 4,
    type: 'positive',
    title: '바이오 신약 개발 성공... FDA 승인 임박',
    date: '8/24',
  },
  {
    id: 5,
    type: 'negative',
    title: '국내 대기업 3곳 연속 적자... 구조조정 불가피',
    date: '8/23',
  },
  {
    id: 6,
    type: 'neutral',
    title: `반도체 칩 확보 새 국면... '2개의 삼성' 포기 못해`,
    date: '8/22',
  },
  {
    id: 7,
    type: 'overseas',
    title: '美 FOMC 의사록 공개... 금리인상 속도조절 시사',
    date: '8/21',
  },
  {
    id: 8,
    type: 'positive',
    title: '친환경 에너지 투자 확대... 신성장 동력 확보',
    date: '8/20',
  },
]);

// 뉴스 타입에 따른 태그 텍스트와 색상 클래스를 반환하는 computed 속성
const getTagInfo = (type) => {
  switch (type) {
    case 'positive':
      return { text: '긍정', class: 'tag-positive' };
    case 'negative':
      return { text: '하락', class: 'tag-negative' };
    case 'neutral':
      return { text: '일반', class: 'tag-neutral' };
    case 'overseas':
      return { text: '해외', class: 'tag-overseas' };
    default:
      return { text: '일반', class: 'tag-neutral' };
  }
};
</script>

<template>
  <div class="market-news-container">
    <h2 class="panel-title">시장 상황</h2>
    <ul class="news-list">
      <li v-for="news in newsItems" :key="news.id" class="news-item">
        <span :class="['news-tag', getTagInfo(news.type).class]">
          {{ getTagInfo(news.type).text }}
        </span>
        <p class="news-title">{{ news.title }}</p>
        <span class="news-date">{{ news.date }}</span>
      </li>
    </ul>
  </div>
</template>

<style scoped>
.market-news-container {
  width: 100%;
  background-color: #FFFFFF;
  border: 1px solid #E4E5E7;
  border-radius: 12px;
  padding: 16px;
  font-family: "Noto Sans KR", sans-serif;
  box-shadow: 0 4px 12px rgba(0, 0, 0, 0.05);
  box-sizing: border-box;
  display: flex;
  flex-direction: column;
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
  gap: 8px; /* 뉴스 항목 사이 간격 */
  flex-grow: 1; /* 남은 공간을 채우고 스크롤 가능하게 */
  overflow-y: auto;
}

.news-item {
  display: flex;
  align-items: center;
  padding: 12px 16px;
  background-color: #F7F8FA; /* 뉴스 항목 배경색 */
  border-radius: 8px;
  gap: 12px; /* 태그, 제목 사이 간격 */
  border: 1px solid #E4E5E7;
  transition: background-color 0.2s;
}

.news-item:hover {
  background-color: #EFF3F6; /* 호버 시 배경색 변경 */
  cursor: pointer;
}

.news-tag {
  padding: 4px 8px;
  border-radius: 4px;
  font-size: 12px;
  font-weight: 700;
  white-space: nowrap; /* 태그가 줄바꿈되지 않도록 */
}

/* 태그별 색상 */
.tag-positive {
  background-color: #E6F6ED;
  color: #008D52;
}

.tag-negative {
  background-color: #FEE7E7;
  color: #D64545;
}

.tag-neutral {
  background-color: #ECEFF1;
  color: #5E6165;
}

.tag-overseas {
  background-color: #E7EEF8;
  color: #4575D6;
}

.news-title {
  flex-grow: 1; /* 제목이 남은 공간을 차지 */
  font-size: 14px;
  font-weight: 500;
  color: #242930;
  margin: 0; /* p 태그 기본 마진 제거 */
  line-height: 1.4;
}

.news-date {
  font-size: 12px;
  color: #8C9199;
  white-space: nowrap; /* 날짜가 줄바꿈되지 않도록 */
}

/* 스크롤바 디자인 (선택 사항) */
.news-list::-webkit-scrollbar {
  width: 6px;
}
.news-list::-webkit-scrollbar-thumb {
  background-color: #E4E5E7;
  border-radius: 3px;
}
.news-list::-webkit-scrollbar-track {
  background-color: transparent;
}
</style>