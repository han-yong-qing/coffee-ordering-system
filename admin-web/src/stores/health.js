import { defineStore } from 'pinia'
import { getHealth, getReadiness } from '../api/client.js'

export const useHealthStore = defineStore('health', {
  state: () => ({ process: 'unknown', database: 'unknown', loading: false, checkedAt: '', error: '' }),
  actions: {
    async check() {
      if (this.loading) return
      this.loading = true
      this.error = ''
      try {
        const [process, database] = await Promise.allSettled([getHealth(), getReadiness()])
        this.process = process.status === 'fulfilled' && process.value.data?.status === 'UP' ? 'up' : 'down'
        this.database = database.status === 'fulfilled' && database.value.data?.database === 'UP' ? 'up' : 'down'
        this.error = [process, database].filter(r => r.status === 'rejected')
          .map(r => r.reason.message).filter((v, i, values) => values.indexOf(v) === i).join('；')
        this.checkedAt = new Date().toLocaleTimeString('zh-CN', { hour12: false })
      } finally { this.loading = false }
    },
  },
})
