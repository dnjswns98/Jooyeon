<template>
  <div id="app-layout">
    <div class="block"></div>
    <Header v-if="!$route.meta.hideHeader" class="header" />
    <main class="main-content" v-bind:class="{ 'main-content_header' : !$route.meta.hideHeader }">
      <router-view />
      <SideBar v-if="!$route.meta.hideSide" class="sidebar"/>
    </main>
    <Toast />
  </div>
</template>

<script setup>
import Header from '@/components/header.vue';
import Toast from '@/components/common/Toast.vue';
import "@/asset/reset.css"
import SideBar from "@/components/stock/SideBar.vue";
</script>

<style scoped>
#app-layout {
  height: 100vh;
  background-color: #f1f5f9;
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
  overflow-y: auto;
  background-color: #f7f8fa;
}

.main-content_header{

  padding : 96px 10px 10px 10px;
}
.sidebar{
  position: fixed;
  right: 10px;
  top: 105px;
  height: calc(100vh - 200px);;
}

@media screen and (max-width:1000px) {
  .sidebar{
    display: none;
  }
}

</style>
