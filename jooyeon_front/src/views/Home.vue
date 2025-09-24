<template>
  <div class="home-container">
    <div class="hero-section">
      <h1 class="fade-in-up">게임처럼 배우고, AI로 훈련하는<br>가장 스마트한 주식 투자 첫걸음</h1>
      <p class="fade-in-up subtitle">AI가 생성한 가상 시장에서 24시간 훈련하고,<br/>실시간 모의투자로 실전 감각을 완성하세요.</p>
    </div>
    <div class="card-container">
      <router-link to="/game" class="card card-game fade-in-up">
        <div class="card-icon">
          <!-- Gamepad Icon -->
          <svg xmlns="http://www.w3.org/2000/svg" width="48" height="48" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><line x1="6" y1="11" x2="10" y2="11"/><line x1="8" y1="9" x2="8" y2="13"/><line x1="15" y1="12" x2="15.01" y2="12"/><line x1="18" y1="10" x2="18.01" y2="10"/><path d="M17.32 5H6.68a4 4 0 0 0-3.978 3.59c-.006.052-.01.101-.01.152v5.516A4 4 0 0 0 6.68 18h10.64a4 4 0 0 0 3.986-4.402c.003-.05.005-.1.005-.152V8.59A4 4 0 0 0 17.32 5z"/></svg>
        </div>
        <h2>AI 시뮬레이션 게임</h2>
        <p>AI가 만든 가상 차트와 뉴스로<br>시간 제약 없이 마음껏 연습하세요.</p>
        <span class="go-link">훈련 시작하기 →</span>
      </router-link>
      <router-link to="/stock" class="card card-stock fade-in-up">
        <div class="card-icon">
          <!-- Stock Chart Icon -->
          <svg xmlns="http://www.w3.org/2000/svg" width="48" height="48" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M3 3v18h18"/><path d="m19 9-5 5-4-4-3 3"/></svg>
        </div>
        <h2>실시간 모의투자</h2>
        <p>실제 주식 시장 데이터로<br>실전 감각을 날카롭게 다듬어보세요.</p>
        <span class="go-link">실전 경험하기 →</span>
      </router-link>
    </div>
  </div>
</template>

<script setup>
</script>

<style scoped>
.home-container {
  max-width: 800px;
  margin: 40px auto;
  padding: 20px;
  text-align: center;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 50px;
}

h1 {
  font-size: 2.5em;
  font-weight: 700;
  line-height: 1.3;
  margin-bottom: 16px;
}

.subtitle {
  font-size: 1.2em;
  color: #5e6165;
  max-width: 500px;
  margin: 0 auto;
}

.card-container {
  display: flex;
  justify-content: center;
  gap: 30px;
  flex-wrap: wrap;
}

.card {
  background-color: #fff;
  border: 1px solid #e9ecef;
  border-radius: 16px;
  padding: 32px;
  width: 300px;
  text-decoration: none;
  color: inherit;
  transition: transform 0.3s ease, box-shadow 0.3s ease;
  display: flex;
  flex-direction: column;
  align-items: center;
  text-align: center;
  position: relative;
  overflow: hidden;
}

.card::before {
  content: '';
  position: absolute;
  top: 0;
  left: 0;
  right: 0;
  bottom: 0;
  border-radius: 16px;
  border: 2px solid transparent;
  transition: border-color 0.3s ease;
}

.card:hover {
  transform: translateY(-5px);
  box-shadow: 0 12px 24px rgba(0, 0, 0, 0.08);
}

.card:hover::before {
  border-color: var(--card-glow-color, #4a90e2);
}

.card-stock { --card-glow-color: #4a90e2; }
.card-game { --card-glow-color: #008D52; }

.card-icon {
  margin-bottom: 20px;
  color: var(--card-glow-color);
}

.card h2 {
  font-size: 1.5em;
  font-weight: 600;
  margin: 0 0 10px 0;
}

.card p {
  color: #5e6165;
  margin: 0 0 24px 0;
  flex-grow: 1;
}

.go-link {
  font-weight: 600;
  color: #5e6165;
  transition: color 0.3s ease;
}

.card:hover .go-link {
  color: var(--card-glow-color);
}

/* Animations */
.fade-in-up {
  animation: fadeInUp 0.8s ease-out forwards;
  opacity: 0;
}

.hero-section .fade-in-up { animation-delay: 0.1s; }
.subtitle.fade-in-up { animation-delay: 0.3s; }
.card-stock.fade-in-up { animation-delay: 0.5s; }
.card-game.fade-in-up { animation-delay: 0.7s; }

@keyframes fadeInUp {
  from {
    opacity: 0;
    transform: translateY(20px);
  }
  to {
    opacity: 1;
    transform: translateY(0);
  }
}
</style>