import { createRouter, createWebHistory } from 'vue-router'
import game from "@/views/game.vue"
import stock from "@/views/stock.vue"
const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes: [
    {
      path: '/game',
      name: 'game',
      component: game,
    },
    {
      path: '/stock/:stockCode/order',
      name: 'stock',
      component: stock,
    },
  ],
})

export default router
