<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import client from '../api/client.js'
const rows = ref([]), loading = ref(false), dialog = ref(false), saving = ref(false)
const form = reactive({ id: null, name: '', sort: 0, status: 1 })
async function load() { loading.value = true; try { rows.value = (await client.get('/admin/categories')).data } finally { loading.value = false } }
function edit(row) { Object.assign(form, row || { id: null, name: '', sort: 0, status: 1 }); dialog.value = true }
async function save() {
  if (!form.name.trim()) return ElMessage.warning('请填写分类名称')
  saving.value = true
  try { const body = { name: form.name, sort: form.sort, status: form.status }; await (form.id ? client.put(`/admin/categories/${form.id}`, body) : client.post('/admin/categories', body)); dialog.value = false; ElMessage.success('分类已保存'); await load() } catch {} finally { saving.value = false }
}
async function remove(row) {
  try { await ElMessageBox.confirm(`删除分类“${row.name}”？有关联商品的分类无法删除。`, '确认删除', { type: 'warning' }); await client.delete(`/admin/categories/${row.id}`); await load(); ElMessage.success('分类已删除') } catch {}
}
onMounted(load)
</script>
<template><div class="page-content"><div class="page-heading"><div><div class="eyebrow">CATEGORIES</div><h1>商品分类</h1><p>让每一种风味，都有清晰的位置。</p></div><el-button type="primary" @click="edit()">新增分类</el-button></div><div class="table-panel"><el-table :data="rows" v-loading="loading"><el-table-column prop="name" label="分类名称" min-width="160" /><el-table-column prop="sort" label="排序" width="90" /><el-table-column label="状态" width="110"><template #default="{ row }"><el-tag :type="row.status ? 'success' : 'info'">{{ row.status ? '启用' : '停用' }}</el-tag></template></el-table-column><el-table-column label="操作" width="170"><template #default="{ row }"><el-button link type="primary" @click="edit(row)">编辑</el-button><el-button link type="danger" @click="remove(row)">删除</el-button></template></el-table-column></el-table></div><el-dialog v-model="dialog" :title="form.id ? '编辑分类' : '新增分类'" width="min(480px, 94vw)"><el-form label-position="top"><el-form-item label="分类名称"><el-input v-model="form.name" maxlength="64" /></el-form-item><el-form-item label="排序（小值在前）"><el-input-number v-model="form.sort" :min="0" :max="9999" /></el-form-item><el-form-item label="状态"><el-switch v-model="form.status" :active-value="1" :inactive-value="0" active-text="启用" /></el-form-item></el-form><template #footer><el-button @click="dialog = false">取消</el-button><el-button type="primary" :loading="saving" @click="save">保存分类</el-button></template></el-dialog></div></template>
