const { API_BASE_URL } = require('./config/env')
App({
  onLaunch() { this.globalData.token = wx.getStorageSync('coffee_token') || '' },
  globalData: { apiBaseUrl: API_BASE_URL, token: '', user: null },
})
