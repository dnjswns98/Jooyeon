<script setup>
import { RouterLink, RouterView } from 'vue-router'

import Header from '@/components/header.vue';
</script>

<template>
<div class="app-container">
    <Header class="header" />
    <main class="main-content">
      <RouterView />
    </main>
  </div>
</template>
  


<style scoped>
.app-container {
  display: flex;
  flex-direction: column;
  height: 100vh; 
}

.header {
  margin: 1em;
  flex-shrink: 0;
}

.main-content {
  flex-grow: 1; 
  overflow-y: auto;
  padding: 0 1em 0em 1em; 
}
</style>
