const { request } = require('../../utils/request')
const { imageUrl, productView } = require('../../utils/catalog')
Page({
  data: { loading: false, banners: [], categories: [], recommended: [], newProducts: [], error: '' },
  onShow() { this.loadHome() },
  async loadHome() {
    if (this.data.loading) return
    this.setData({ loading: true, error: '' })
    try {
      const [banners, categories, recommended, fresh] = await Promise.all([
        request('/banners'), request('/categories'),
        request('/products?feature=recommended&size=4'), request('/products?feature=new&size=4'),
      ])
      this.setData({ banners: banners.data.map(b => ({ ...b, displayImage: imageUrl(b.imageUrl) })), categories: categories.data,
        recommended: recommended.data.records.map(productView), newProducts: fresh.data.records.map(productView) })
    } catch (e) { this.setData({ error: e.message }) } finally { this.setData({ loading: false }) }
  },
  openProduct(e) { wx.navigateTo({ url: '/pages/product/index?id=' + e.currentTarget.dataset.id }) },
  openBanner(e) { const banner = this.data.banners[e.currentTarget.dataset.index]; if (banner && banner.productId) wx.navigateTo({ url: '/pages/product/index?id=' + banner.productId }) },
  goToMenu(e) { getApp().globalData.menuCategoryId = e.currentTarget.dataset.category || ''; wx.switchTab({ url: '/pages/menu/index' }) },
})
