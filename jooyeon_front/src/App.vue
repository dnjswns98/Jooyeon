<template>
  <div id="app-layout">
    <div class="block"></div>
    <Header v-if="!$route.meta.hideHeader" class="header" />
    <main class="main-content" :class="{ 'main-content_sidebar':!$route.meta.hideSide && !uiStore.isRightPanelOpen && auth.isLoggedIn, 'main-content_header': !$route.meta.hideHeader, 'panel-open': uiStore.isRightPanelOpen &&!$route.meta.hideSide  }">
      <router-view />
      <SideBar v-if="!$route.meta.hideSide&& auth.isLoggedIn" class="sidebar"/>
      <div class="right-panel-container" :class="{ 'panel-open': uiStore.isRightPanelOpen }">
        <RightPanel v-if="!$route.meta.hideSide&& auth.isLoggedIn" />
      </div>
    </main>
    <Toast />
    <ChatbotPanel v-if="chatbotStore.isOpen && auth.isLoggedIn"/>
  </div>
</template>

<script setup>
import "@/asset/reset.css";
import Header from "@/components/header.vue";
import SideBar from "@/components/stock/SideBar.vue";
import RightPanel from "@/components/common/RightPanel.vue";
import Toast from "@/components/common/Toast.vue";
import ChatbotPanel from "@/components/common/ChatbotPanel.vue";

import { useUiStore } from "@/stores/ui";
import { useAuthStore } from "@/stores/auth";
import { useToastStore } from "@/stores/toast";
import { useWebSocketStore } from '@/stores/websocket';
import { useChatbotStore } from "@/stores/chatbot";
import { useStockListStore } from "@/stores/stockList";
import { useRealtimeStockStore } from '@/stores/stock/realtimeStockStore';
import { onMounted, onBeforeUnmount, watch } from "vue";
import { connect as sseConnect, disconnect as sseDisconnect, on as onSse, isConnected as isSseConnected } from "@/lib/sse/sseClient";

const uiStore = useUiStore();
const auth = useAuthStore();
const toast = useToastStore();
const webSocketStore = useWebSocketStore();
const chatbotStore = useChatbotStore();
const stockListStore = useStockListStore();
const realtimeStockStore = useRealtimeStockStore();
const BASE = import.meta.env.VITE_API_BASE || '';
//const BASE = import.meta.env.VITE_API_BASE || 'http://localhost:8080';

// SSE: ORDER_STATUS(FILLED | PARTIAL) 수신 → 토스트
const offOrder = onSse("ORDER_STATUS", (data) => {
  const statusRaw = String(data?.status ?? "").toUpperCase(); // FILLED | CANCELED | PARTIAL | OPEN
  const typeRaw   = String(data?.type ?? "").toUpperCase();   // BUY | SELL

  // 상태별 라벨/토스트 타입 매핑
  const STATUS = {
    FILLED:   { label: "완료",     tone: "success"   }, // 초록색
    CANCELED: { label: "취소",     tone: "canceled"  }, // 별도 tone
    PARTIAL:  { label: "부분체결", tone: "partial"   }, // 별도 tone
    OPEN:     { label: "주문 중",  tone: "open"      }, // 별도 tone
  };

  const { label: statusLabel, tone } =
    STATUS[statusRaw] ?? { label: "알 수 없음", tone: "info" };

  const orderTypeLabel = typeRaw === "BUY" ? "매수" : typeRaw === "SELL" ? "매도" : "주문";

  const name = data?.name ?? "-";
  const qty  = Number(data?.quantity ?? 0);

  toast.showToast(`${name} ${qty}주 ${orderTypeLabel} : ${statusLabel}`, tone, 3000);
});


// SSE connection logic based on auth token
watch(
  () => auth.accessToken,
  (t) => {
    if (t) sseConnect({ baseUrl: BASE, token: t });
    else sseDisconnect();
  },
  { immediate: true }
);

watch(
  () => [toast.message, toast.type],
  ([msg, type]) => {
    if (toast.isVisible) console.log('[TOAST:UPDATE]', { type, message: msg });
  }
);

const handleVisibility = () => {
  if (document.visibilityState === "visible" && !isSseConnected() && auth.accessToken) {
    sseConnect({ baseUrl: BASE, token: auth.accessToken });
  }
};
const handleOnline = () => {
  if (!isSseConnected() && auth.accessToken) {
    sseConnect({ baseUrl: BASE, token: auth.accessToken });
  }
};

onMounted(() => {
  stockListStore.init();
  if (stockListStore.stocks.size === 0) {
    stockListStore.resetAndFetch();
  }
  // Central WebSocket connection
  realtimeStockStore.init();
  webSocketStore.connect();

  // Existing SSE logic
  if (auth.accessToken) sseConnect({ baseUrl: BASE, token: auth.accessToken });
  document.addEventListener("visibilitychange", handleVisibility);
  window.addEventListener("online", handleOnline);
});

onBeforeUnmount(() => {
  // Teardown stores
  stockListStore.teardownListeners();
  realtimeStockStore.teardownListeners();

  // Central WebSocket disconnection
  webSocketStore.disconnect();

  // Existing SSE cleanup
  offOrder && offOrder();
  document.removeEventListener("visibilitychange", handleVisibility);
  window.removeEventListener("online", handleOnline);
});
</script>

<style scoped>
#app-layout {

  background-color: #f7f8fa;
  display: flex;
}
.block{
  position: fixed;
  height: 10px;
  width: 100%;
  background-color: #f7f8fa;
  top: 0px;
  z-index: 999;
}
.header{
  margin: 10px 10px 10px 10px;
  position: fixed;
  width: calc(100% - 75px);
  top: 0px;
  z-index: 1000;
}
.main-content {
  flex-grow: 1;
}
.main-content_sidebar{
  padding-right: 88px !important;
}
.main-content_header{

  padding : calc(68px + 0.5em) 0px 10px 0px;
}
.panel{
  padding-right: 85px;
}
.main-content.panel-open {
  margin-right: 410px;
}
.sidebar{
  position: fixed;
  right: 0px;
  top: calc(68px + 0.5em);
  height: calc(100vh - calc(68px + 0.5em));
}
.right-panel-container {
  position: fixed;
  top: calc(68px + 0.5em);
  right: -320px; /* Start off-screen */
  width: 320px;
  height: calc(100vh - calc(68px + 0.5em));
  transition: right 0.3s ease-out;
  z-index: 999;
}
.right-panel-container.panel-open {
  right: 80px; /* Slide in next to sidebar */
}
@media screen and (max-width:1000px) {
  .sidebar{
    display: none;
  }
}

</style>