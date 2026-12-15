<script setup>
import { reactive, ref } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { useAuthStore } from '../stores/auth.js'
const form = reactive({ username: '', password: '' }), loading = ref(false), error = ref('')
const router = useRouter(), route = useRoute(), auth = useAuthStore()
async function submit() {
  if (!form.username.trim() || !form.password) { error.value = '请输入账号和密码'; return }
  loading.value = true; error.value = ''
  try {
    await auth.login(form.username.trim(), form.password)
    const redirect = route.query.redirect
    router.replace(typeof redirect === 'string' && redirect.startsWith('/') && !redirect.startsWith('//') ? redirect : '/overview')
  } catch (e) { error.value = e.message } finally { loading.value = false }
}
</script>
<template>
  <main class="login-page"><section class="login-story"><span class="login-logo">禾</span><div class="eyebrow">QINGHE COFFEE</div><h1>让每一杯，<br>都有条不紊。</h1><p>从商品到出杯，把门店日常安排妥当。</p></section><section class="login-card"><div class="eyebrow">WELCOME BACK</div><h2>登录门店工作台</h2><p>使用管理员账号继续</p><el-form label-position="top" @submit.prevent="submit"><el-form-item label="管理员账号"><el-input v-model="form.username" autocomplete="username" maxlength="64" placeholder="请输入账号" /></el-form-item><el-form-item label="登录密码"><el-input v-model="form.password" type="password" show-password autocomplete="current-password" maxlength="72" placeholder="请输入密码" @keyup.enter="submit" /></el-form-item><el-alert v-if="error" :title="error" type="error" :closable="false" /><el-button type="primary" :loading="loading" class="login-submit" native-type="submit">登录工作台</el-button></el-form><small>青禾咖啡 · 点餐配送管理</small></section></main>
</template>
