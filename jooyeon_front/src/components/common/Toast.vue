<template>
  <transition name="toast-fade">
    <div v-if="toast.isVisible" :class="['toast-container', toast.type]">
      <p>{{ toast.message }}</p>
    </div>
  </transition>
</template>

<script setup>
import { useToastStore } from '@/stores/toast';

const toast = useToastStore();
</script>

<style scoped>
.toast-container {
  position: fixed;
  top: 20px;
  right: 20px;
  padding: 12px 24px;
  border-radius: 8px;
  color: white;
  font-weight: 500;
  z-index: 9999;
  box-shadow: 0 4px 12px rgba(0, 0, 0, 0.15);
}

.toast-container.success {
  background-color: #4CAF50; /* Green */
}

.toast-container.error {
  background-color: #F44336; /* Red */
}

.toast-container.warn    { background-color: #FF9800; } /* PARTIAL */

.toast-fade-enter-active,
.toast-fade-leave-active {
  transition: opacity 0.5s, transform 0.5s;
}

.toast-fade-enter-from,
.toast-fade-leave-to {
  opacity: 0;
  transform: translateY(-20px);
}
</style>
