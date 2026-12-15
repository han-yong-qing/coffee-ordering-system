const { API_BASE_URL } = require('../config/env')
const ORIGIN = API_BASE_URL.replace(/\/api\/?$/, '')
function imageUrl(value) {
  // 小程序不依赖远程 SVG 支持，种子占位图由页面咖啡图形表示。
  if (!value || value.endsWith('.svg')) return ''
  return value.startsWith('/') ? ORIGIN + value : value
}
function productView(product) { return { ...product, displayImage: imageUrl(product.imageUrl) } }
module.exports = { imageUrl, productView }
