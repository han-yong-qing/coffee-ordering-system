const { request } = require('../../utils/request')
Page({
  data: { user: null, loading: false, devLoginEnabled: false, wechatConfigured: false, error: '' },
  async onShow() {
    try {
      const { data } = await request('/auth/options', { skipAuth: true }); this.setData(data)
      if (getApp().globalData.token) {
        const { data: user } = await request('/auth/me')
        getApp().globalData.user = user; this.setData({ user })
      } else this.setData({ user: null })
    } catch (e) { this.setData({ user: null, error: e.message }) }
  },
  async login(e) {
    if (this.data.loading) return
    const dev = e.currentTarget.dataset.mode === 'dev'
    this.setData({ loading: true, error: '' })
    try {
      let result
      if (dev) result = await request('/auth/dev-login', { method: 'POST', skipAuth: true })
      else {
        const credentials = await new Promise((resolve, reject) => wx.login({ success: resolve, fail: reject }))
        if (!credentials.code) throw new Error('未获取微信登录凭证，请重试')
        result = await request('/auth/wx-login', { method: 'POST', data: { code: credentials.code }, skipAuth: true })
      }
      getApp().globalData.token = result.data.token; getApp().globalData.user = result.data.user
      wx.setStorageSync('coffee_token', result.data.token)
      this.setData({ user: result.data.user }); wx.showToast({ title: '登录成功', icon: 'success' })
    } catch (e) { this.setData({ error: e.message || '登录暂不可用，请重试' }) } finally { this.setData({ loading: false }) }
  },
  logout() { getApp().globalData.token = ''; getApp().globalData.user = null; wx.removeStorageSync('coffee_token'); this.setData({ user: null }) },
  openAssistant(){wx.navigateTo({url:'/pages/assistant/index'})},
  openFeedback(){wx.navigateTo({url:'/pages/feedback/index'})},
})
