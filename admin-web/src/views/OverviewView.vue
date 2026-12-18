<script setup>
import { onMounted } from 'vue'
import { useHealthStore } from '../stores/health.js'
import { ref } from 'vue'
import client from '../api/client.js'
const health = useHealthStore()
const counts = ref({ products: '—', categories: '—', banners: '—', orders: '—' })
const label = (state) => ({ up: '连接正常', down: '暂不可用', unknown: '尚未检查' })[state]
onMounted(() => health.check())
onMounted(async () => {
  const [products, categories, banners, orders] = await Promise.allSettled([
    client.get('/admin/products', { params: { size: 1 } }), client.get('/admin/categories'), client.get('/admin/banners'), client.get('/admin/orders', { params: { size: 1 } }),
  ])
  counts.value = {
    products: products.status === 'fulfilled' ? products.value.data.total : '—',
    categories: categories.status === 'fulfilled' ? categories.value.data.length : '—',
    banners: banners.status === 'fulfilled' ? banners.value.data.length : '—',
    orders: orders.status === 'fulfilled' ? orders.value.data.total : '—',
  }
})
</script>

<template>
  <div class="page-content">
    <div class="page-heading"><div><div class="eyebrow">STORE WORKSPACE</div><h1>新一天，从一杯好咖啡开始。</h1><p>门店管理的起点，从可靠的连接开始。</p></div><el-button :loading="health.loading" @click="health.check()">刷新连接状态</el-button></div>
    <section class="welcome-banner"><div><span class="banner-kicker">有序经营 · 从容出杯</span><h2>把日常交给系统，<br>把心意留给咖啡。</h2><p>商品、订单与配送将在这里有序汇集。</p></div><div class="coffee-art" aria-hidden="true"><div class="steam">∿ ∿</div><div class="cup"><span>禾</span></div><div class="saucer"></div></div></section>
    <div class="section-heading"><h2>服务连接</h2><span>{{ health.checkedAt ? `最近检查 ${health.checkedAt}` : '等待首次检查' }}</span></div>
    <section class="status-grid">
      <article class="status-card"><div class="status-top"><span class="service-icon">↗</span><span :class="['status-badge', health.process]">{{ label(health.process) }}</span></div><h3>后端服务</h3><p>点餐与管理功能的服务基础</p><code>GET /api/health</code></article>
      <article class="status-card"><div class="status-top"><span class="service-icon">▤</span><span :class="['status-badge', health.database]">{{ label(health.database) }}</span></div><h3>业务数据库</h3><p>验证实际数据库连接是否就绪</p><code>GET /api/health/ready</code></article>
    </section>
    <el-alert v-if="health.error" :title="health.error" type="warning" :closable="false" show-icon class="connection-alert" />
    <section class="next-section"><div><div class="eyebrow">STORE OPERATIONS</div><h2>门店经营，一目了然</h2><p>商品、分类、展示位与订单都已连接真实数据。</p></div><ol><li><span>01</span><div><strong>{{ counts.orders }} 笔订单</strong><p><RouterLink to="/orders">查看订单与配送 →</RouterLink></p></div></li><li><span>02</span><div><strong>{{ counts.products }} 款商品</strong><p><RouterLink to="/products">管理商品与规格 →</RouterLink></p></div></li><li><span>03</span><div><strong>{{ counts.categories }} 个分类 · {{ counts.banners }} 张轮播</strong><p><RouterLink to="/categories">整理分类</RouterLink> · <RouterLink to="/banners">更新首页展示 →</RouterLink></p></div></li></ol></section>
  </div>
</template>
