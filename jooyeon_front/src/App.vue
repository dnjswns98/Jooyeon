<template>
  <div id="app-layout">
    <Header v-if="!$route.meta.hideHeader" class="header"/>
    <main class="main-content">
      <router-view />
    </main>
    <Toast />
  </div>
</template>

<script setup>
import Header from '@/components/header.vue';
import Toast from '@/components/common/Toast.vue';
import "@/asset/reset.css"
</script>

<style scoped>
#app-layout {
  display: flex;
  flex-direction: column;
  height: 100vh;
  background-color: #f7f8fa;
}
.header{
  margin: 10px;
}
.main-content {
  flex-grow: 1;
  overflow-y: auto;
  padding: 24px;
  background-color: #f7f8fa;
}
</style>
