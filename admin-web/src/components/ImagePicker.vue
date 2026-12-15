<script setup>
import { ref } from 'vue'
import { ElMessage } from 'element-plus'
import client from '../api/client.js'
defineProps({ modelValue: String })
const emit = defineEmits(['update:modelValue']), loading = ref(false)
async function upload(options) {
  loading.value = true
  try {
    const form = new FormData(); form.append('file', options.file)
    const { data } = await client.post('/admin/uploads', form)
    emit('update:modelValue', data.url); options.onSuccess(data)
    ElMessage.success('图片上传成功')
  } catch (e) { options.onError(e) } finally { loading.value = false }
}
</script>
<template><div class="image-picker"><img v-if="modelValue" :src="modelValue" alt="图片预览" /><el-upload :show-file-list="false" accept="image/png,image/jpeg" :http-request="upload"><el-button :loading="loading">上传图片</el-button></el-upload><span class="muted">PNG / JPEG，不超过 5MB</span></div></template>
