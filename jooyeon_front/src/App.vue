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
  </div>
</template>

<script setup>
import Header from '@/components/header.vue';
import Toast from '@/components/common/Toast.vue';
import "@/asset/reset.css"
import SideBar from "@/components/stock/SideBar.vue";
import { useUiStore } from '@/stores/ui';
import { onMounted } from 'vue';
import { useRoute } from 'vue-router'
import RightPanel from "@/components/common/RightPanel.vue";
const uiStore = useUiStore();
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

  padding : 110px 0px 10px 0px;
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
  top: 105px;
  height: calc(100vh - 140px);;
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
