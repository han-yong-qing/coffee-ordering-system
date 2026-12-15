import { defineStore } from 'pinia'
import client from '../api/client.js'

export const useAuthStore = defineStore('auth', {
  state: () => ({ user: null }),
  actions: {
    async login(username, password) {
      const { data } = await client.post('/admin/auth/login', { username, password }, { skipAuth: true })
      sessionStorage.setItem('coffee_admin_token', data.token)
      this.user = data.user
    },
    async restore() {
      if (!sessionStorage.getItem('coffee_admin_token')) return false
      try {
        const { data } = await client.get('/auth/me', { silent: true })
        if (data.role !== 'ADMIN') { this.logout(); return false }
        this.user = data
        return true
      } catch { this.logout(); return false }
    },
    logout() { sessionStorage.removeItem('coffee_admin_token'); this.user = null },
  },
})
