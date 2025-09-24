<template>
  <div id="app-layout">
    <div class="block"></div>
    <Header v-if="!$route.meta.hideHeader" class="header" />
    <main class="main-content" :class="{ 'main-content_sidebar':!$route.meta.hideSide && !uiStore.isRightPanelOpen, 'main-content_header': !$route.meta.hideHeader, 'panel-open': uiStore.isRightPanelOpen &&!$route.meta.hideSide  }">
      <router-view />
      <SideBar v-if="!$route.meta.hideSide" class="sidebar"/>
      <div class="right-panel-container" :class="{ 'panel-open': uiStore.isRightPanelOpen }">
        <RightPanel v-if="!$route.meta.hideSide" />
      </div>
    </main>
    <Toast />
    <ChatbotPanel v-if="chatbotStore.isOpen"/>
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

import { onMounted, onBeforeUnmount, watch } from "vue";
import { connect as sseConnect, disconnect as sseDisconnect, on as onSse, isConnected as isSseConnected } from "@/lib/sse/sseClient";

const uiStore = useUiStore();
const auth = useAuthStore();
const toast = useToastStore();
const webSocketStore = useWebSocketStore();
const chatbotStore = useChatbotStore();
//const BASE = import.meta.env.VITE_API_BASE || '';
const BASE = "http://localhost:8080";

// SSE: ORDER_STATUS(FILLED | PARTIAL) 수신 → 토스트
const offOrder = onSse("ORDER_STATUS", (data) => {
  const status = (data?.status || "").toUpperCase(); // FILLED | PARTIAL
  const orderId = data?.orderId ?? "-";
  const type = status === "FILLED" ? "success" : "warn"; // warn 컬러 추가 권장
  toast.showToast(`주문 ${orderId} 상태: ${status}`, type, 3000);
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
  // Central WebSocket connection
  webSocketStore.connect();

  // Existing SSE logic
  if (auth.accessToken) sseConnect({ baseUrl: BASE, token: auth.accessToken });
  document.addEventListener("visibilitychange", handleVisibility);
  window.addEventListener("online", handleOnline);
});

onBeforeUnmount(() => {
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
  z-index: 999999;
}
.header{
  margin: 10px 10px 10px 10px;
  position: fixed;
  width: calc(100% - 75px);
  top: 0px;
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
  top: 105px;
  right: -320px; /* Start off-screen */
  width: 320px;
  height: calc(100vh - 100px);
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
