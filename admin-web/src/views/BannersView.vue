<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import client from '../api/client.js'
import ImagePicker from '../components/ImagePicker.vue'
const rows = ref([]), products = ref([]), dialog = ref(false), loading = ref(false), saving = ref(false)
const blank = () => ({ id: null, title: '', imageUrl: '/assets/coffee-placeholder.svg', linkType: 'NONE', productId: null, sort: 0, status: 1 })
const form = reactive(blank())
async function load() { loading.value=true; try { rows.value=(await client.get('/admin/banners')).data } finally { loading.value=false } }
async function edit(row) { Object.assign(form,row || blank()); products.value=(await client.get('/admin/products', { params: { size: 100 } })).data.records; dialog.value=true }
async function searchProducts(keyword) { products.value=(await client.get('/admin/products', { params: { size: 100, keyword } })).data.records }
async function save() {
  if (!form.title.trim()) return ElMessage.warning('请输入轮播标题')
  saving.value=true
  try { const body={ ...form, productId: form.linkType === 'PRODUCT' ? form.productId : null }; await (form.id ? client.put(`/admin/banners/${form.id}`,body) : client.post('/admin/banners',body)); dialog.value=false; await load(); ElMessage.success('轮播已保存') } catch {} finally { saving.value=false }
}
async function remove(row) { try { await ElMessageBox.confirm(`删除轮播“${row.title}”？`,'确认删除'); await client.delete(`/admin/banners/${row.id}`); await load() } catch {} }
onMounted(load)
</script>
<template><div class="page-content"><div class="page-heading"><div><div class="eyebrow">HOME BANNERS</div><h1>首页轮播</h1><p>把门店的新鲜事，放在第一眼。</p></div><el-button type="primary" @click="edit()">新增轮播</el-button></div><div class="table-panel"><el-table :data="rows" v-loading="loading"><el-table-column label="图片" width="150"><template #default="{ row }"><img class="banner-thumb" :src="row.imageUrl" alt="轮播图" /></template></el-table-column><el-table-column prop="title" label="标题" min-width="180" /><el-table-column prop="sort" label="排序" width="80" /><el-table-column label="跳转" width="120"><template #default="{ row }">{{ row.linkType==='PRODUCT' ? '商品详情' : '不跳转' }}</template></el-table-column><el-table-column label="状态" width="100"><template #default="{ row }"><el-tag :type="row.status ? 'success' : 'info'">{{ row.status ? '启用' : '停用' }}</el-tag></template></el-table-column><el-table-column label="操作" width="150"><template #default="{ row }"><el-button link type="primary" @click="edit(row)">编辑</el-button><el-button link type="danger" @click="remove(row)">删除</el-button></template></el-table-column></el-table></div><el-dialog v-model="dialog" :title="form.id ? '编辑轮播' : '新增轮播'" width="min(560px, 94vw)"><el-form label-position="top"><el-form-item label="轮播标题"><el-input v-model="form.title" maxlength="100" /></el-form-item><el-form-item label="轮播图片"><ImagePicker v-model="form.imageUrl" /></el-form-item><el-form-item label="跳转类型"><el-select v-model="form.linkType"><el-option label="不跳转" value="NONE" /><el-option label="商品详情" value="PRODUCT" /></el-select></el-form-item><el-form-item v-if="form.linkType==='PRODUCT'" label="关联商品"><el-select v-model="form.productId" filterable remote :remote-method="searchProducts" placeholder="搜索商品名称"><el-option v-for="p in products" :key="p.id" :label="p.name" :value="p.id" /></el-select></el-form-item><el-form-item label="排序"><el-input-number v-model="form.sort" :min="0" :max="9999" /></el-form-item><el-switch v-model="form.status" :active-value="1" :inactive-value="0" active-text="启用" /></el-form><template #footer><el-button @click="dialog=false">取消</el-button><el-button type="primary" :loading="saving" @click="save">保存轮播</el-button></template></el-dialog></div></template>
