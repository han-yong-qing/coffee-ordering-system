function request(path, options = {}) {
  return new Promise((resolve, reject) => {
    wx.request({
      url: getApp().globalData.apiBaseUrl + path,
      method: options.method || 'GET',
      data: options.data,
      timeout: options.timeout || 10000,
      header: { 'Content-Type': 'application/json',
        ...(getApp().globalData.token && !options.skipAuth ? { Authorization: 'Bearer ' + getApp().globalData.token } : {}),
        ...(options.header || {}) },
      success(res) {
        if (res.statusCode >= 200 && res.statusCode < 300 && res.data && res.data.code === 0) {
          resolve(res.data)
        } else {
          if (res.statusCode === 401 && !options.skipAuth) {
            getApp().globalData.token = ''
            getApp().globalData.user = null
            wx.removeStorageSync('coffee_token')
          }
          const error = new Error((res.data && res.data.message) || '请求未完成，请稍后重试')
          error.status = res.statusCode
          reject(error)
        }
      },
      fail() { reject(new Error('暂时无法连接服务，请检查网络后重试')) },
    })
  })
}
module.exports = { request }
