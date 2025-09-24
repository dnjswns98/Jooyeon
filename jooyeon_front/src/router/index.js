import { createRouter, createWebHistory } from 'vue-router'
import { useAuthStore } from '@/stores/auth';
import game from "@/views/game.vue"
import stock from "@/views/stock.vue"
import Login from "@/views/Login.vue"
import Regist from "@/views/Regist.vue"
import stocklist from '@/views/StockListView.vue'
import MyAccount from '@/views/MyAccount.vue';
import Home from '@/views/Home.vue';

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes: [
    // {
    //   path: '/',
    //   name: 'login',
    //   component: Login,
    //   meta: { hideHeader: true, hideSide: true },
    // },
    {
      path: '/',
      name: 'home',
      component: Home,
      meta: { hideSide: true },
    }
    ,
    {
      path: '/login',
      name: 'login-alias',
      component: Login,
      meta: { hideHeader: true ,hideSide: true },
    },
    {
      path: '/regist',
      name: 'regist',
      component: Regist,
      meta: { hideHeader: true, hideSide: true },
    },
    {
      path: '/game',
      name: 'game',
      component: game,
      meta: { hideSide: true},
    },
    {
      path : '/stock',
      name : 'stocklist',
      component : stocklist

    },
    { path: '/stock/:symbol/order', name: 'order', component: stock },
    {
      path: '/my',
      name: 'my-account',
      component: MyAccount
    }
  ],
})

router.beforeEach((to, from, next) => {
  const authStore = useAuthStore();
  const requiresAuth = ['game', 'my-account'];

  if (requiresAuth.includes(to.name) && !authStore.isLoggedIn) {
    next({ name: 'login-alias', query: { redirect: to.fullPath } });
  } else {
    next();
  }
});

export default router
