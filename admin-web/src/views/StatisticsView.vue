<script setup>
import { nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import * as echarts from 'echarts/core'
import { PieChart } from 'echarts/charts'
import { TooltipComponent, LegendComponent } from 'echarts/components'
import { CanvasRenderer } from 'echarts/renderers'
echarts.use([PieChart,TooltipComponent,LegendComponent,CanvasRenderer])
import client from '../api/client.js'
const chartEl=ref(), loading=ref(false), stats=ref(null), range=ref([])
let chart,resizeObserver
async function load() { loading.value=true; try { const {data}=await client.get('/admin/stats',{params:range.value?.length===2?{from:range.value[0],to:range.value[1]}:{}});stats.value=data;await nextTick();render() } finally { loading.value=false } }
function render() { if(!chartEl.value||!stats.value)return; chart ||= echarts.init(chartEl.value);const names={PENDING:'待制作',PREPARING:'制作中',DELIVERING:'配送中',DELIVERED:'已送达',COMPLETED:'已完成',CANCELLED:'已取消'};chart.setOption({tooltip:{trigger:'item'},legend:{bottom:0},series:[{type:'pie',radius:['42%','72%'],center:['50%','46%'],label:{formatter:'{b}  {c}'},data:stats.value.statusDistribution.map(x=>({name:names[x.status]||x.status,value:Number(x.count)}))}]}) }
onMounted(()=>{load();resizeObserver=new ResizeObserver(()=>chart?.resize());resizeObserver.observe(chartEl.value)});onBeforeUnmount(()=>{resizeObserver?.disconnect();chart?.dispose()})
</script>
<template><div class="page-content"><div class="page-heading"><div><div class="eyebrow">STORE INSIGHTS</div><h1>经营统计</h1><p>按订单创建时间统计；完成金额只计已完成订单，演示结算不代表真实收款。</p></div><el-button @click="load" :loading="loading">刷新数据</el-button></div><div class="filter-row"><el-date-picker v-model="range" type="daterange" value-format="YYYY-MM-DD" start-placeholder="开始日期" end-placeholder="结束日期" :clearable="true" @change="load"/><span class="muted">{{stats?.from}} 至 {{stats?.to}}</span></div><div v-if="stats" class="status-grid"><article class="status-card"><div class="eyebrow">订单总数</div><h2>{{stats.orderCount}}</h2></article><article class="status-card"><div class="eyebrow">已完成订单</div><h2>{{stats.completedOrders}}</h2></article><article class="status-card"><div class="eyebrow">完成订单金额</div><h2>¥{{Number(stats.completedAmount).toFixed(2)}}</h2></article><article class="status-card"><div class="eyebrow">有效订单金额（含配送费）</div><h2>¥{{Number(stats.orderAmount).toFixed(2)}}</h2></article></div><div class="status-grid stats-panels"><section class="table-panel"><h3>订单状态分布</h3><div ref="chartEl" class="chart-box"/></section><section class="table-panel"><h3>完成订单销量排行</h3><el-table :data="stats?.topProducts||[]"><el-table-column prop="productName" label="商品"/><el-table-column prop="quantity" label="销量" width="90"/></el-table><el-empty v-if="!stats?.topProducts?.length" description="暂无完成订单"/></section></div></div></template>
<style scoped>.status-grid{margin:18px 0}.status-card h2{font-size:27px;color:#345d4e;margin:12px 0 0}.stats-panels{align-items:start}.table-panel h3{font-size:15px;font-weight:500}.chart-box{height:340px}@media(max-width:720px){.chart-box{height:280px}}</style>

