<script setup>
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from './stores/auth.js'
const route = useRoute(), router = useRouter(), auth = useAuthStore()
function logout() { auth.logout(); router.replace('/login') }
</script>

<template>
  <RouterView v-if="route.meta.public" />
  <div v-else class="app-shell">
    <aside class="sidebar">
      <div class="brand"><span class="brand-mark">禾</span><div><strong>青禾咖啡</strong><small>QINGHE COFFEE</small></div></div>
      <div class="sidebar-label">门店管理</div>
      <nav aria-label="管理导航">
        <RouterLink to="/overview" class="nav-link"><span>◈</span>门店工作台</RouterLink>
        <RouterLink to="/categories" class="nav-link"><span>◇</span>商品分类</RouterLink>
        <RouterLink to="/products" class="nav-link"><span>◇</span>商品与规格</RouterLink>
        <RouterLink to="/banners" class="nav-link"><span>◇</span>首页轮播</RouterLink>
        <RouterLink to="/orders" class="nav-link"><span>◇</span>订单与配送</RouterLink>
        <RouterLink to="/feedback" class="nav-link"><span>◇</span>评价与留言</RouterLink>
        <RouterLink to="/statistics" class="nav-link"><span>▥</span>经营统计</RouterLink>
      </nav>
      <div class="sidebar-note"><span class="note-dot"></span><div>{{ auth.user?.nickname }}<small>让每一杯都有条不紊</small></div></div>
    </aside>
    <main class="workspace">
      <header class="topbar"><span>青禾咖啡 / <strong>门店管理</strong></span><div class="topbar-actions"><span class="phase-tag">第四阶段 · 经营服务</span><el-button text @click="logout">退出登录</el-button></div></header>
      <RouterView />
      <footer>青禾咖啡点餐配送系统 <span>用心做好每一杯</span></footer>
    </main>
  </div>
</template>
