import { createRouter, createWebHistory } from 'vue-router'
import { useAuthStore } from '../stores/auth.js'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/', redirect: '/overview' },
    { path: '/login', component: () => import('../views/LoginView.vue'), meta: { public: true } },
    { path: '/overview', name: 'overview', component: () => import('../views/OverviewView.vue') },
    { path: '/categories', component: () => import('../views/CategoriesView.vue') },
    { path: '/products', component: () => import('../views/ProductsView.vue') },
    { path: '/banners', component: () => import('../views/BannersView.vue') },
    { path: '/orders', component: () => import('../views/OrdersView.vue') },
    { path: '/feedback', component: () => import('../views/FeedbackView.vue') },
    { path: '/statistics', component: () => import('../views/StatisticsView.vue') },
    { path: '/:pathMatch(.*)*', component: () => import('../views/NotFoundView.vue') },
  ],
})

router.beforeEach(async to => {
  const auth = useAuthStore()
  if (to.meta.public) return true
  if (!auth.user && !await auth.restore()) return { path: '/login', query: { redirect: to.fullPath } }
})
window.addEventListener('coffee:unauthorized', () => {
  useAuthStore().logout()
  if (router.currentRoute.value.path !== '/login') router.replace('/login')
})
export default router
