import { createRouter, createWebHistory } from 'vue-router'
import game from "@/views/game.vue"
import stock from "@/views/stock.vue"
import Login from "@/views/Login.vue"
import Regist from "@/views/Regist.vue"

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes: [
    {
      path: '/',
      name: 'login',
      component: Login,
      meta: { hideHeader: true },
    },
    {
      path: '/login',
      name: 'login-alias',
      component: Login,
      meta: { hideHeader: true },
    },
    {
      path: '/regist',
      name: 'regist',
      component: Regist,
      meta: { hideHeader: true },
    },
    {
      path: '/game',
      name: 'game',
      component: game,
    },
    { path: '/stock/:symbol/order', name: 'order', component: stock },
    { path: '/:pathMatch(.*)*', redirect: '/stock/005930/order' },
  ],
})

export default router
