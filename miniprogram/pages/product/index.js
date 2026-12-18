const { request } = require('../../utils/request')
const { productView } = require('../../utils/catalog')
const { groupSpecs, selectionView } = require('../../utils/specs')
Page({
  data: { product: null, groups: [], selections: {}, totalPrice: '0.00', loading: true, adding: false, error: '', missingRequired: false, comments:[] },
  onLoad(options) { this.productId = options.id; this.loadProduct(); this.loadComments() },
  async loadComments(){try{const {data}=await request('/products/'+this.productId+'/comments');this.setData({comments:data.records})}catch(e){this.setData({comments:[]})}},
  async loadProduct() {
    this.setData({ loading: true, error: '' })
    try {
      const { data } = await request('/products/' + encodeURIComponent(this.productId || ''))
      const selections = {}
      groupSpecs(data.specs).forEach(g => { const option = g.options.find(s => s.defaultOption); if (option) selections[g.code] = option.id })
      this.setData({ product: productView(data), selections, ...selectionView(data, selections) })
    } catch (e) { this.setData({ product: null, error: e.message }) } finally { this.setData({ loading: false }) }
  },
  selectOption(e) {
    const { group, id, required } = e.currentTarget.dataset
    const selections = { ...this.data.selections }
    if (!required && selections[group] === id) delete selections[group]
    else selections[group] = id
    this.setData({ selections, ...selectionView(this.data.product, selections) })
  },
  async addToCart() {
    if (!getApp().globalData.token) { wx.showToast({ title: '请先登录', icon: 'none' }); wx.switchTab({ url: '/pages/profile/index' }); return }
    if (!this.data.product || this.data.loading || this.data.adding) return
    if (this.data.product.stock < 1) { wx.showToast({ title: '商品暂时售罄', icon: 'none' }); return }
    if (this.data.missingRequired) { wx.showToast({ title: '请补全饮品规格', icon: 'none' }); return }
    this.setData({ adding: true, error: '' })
    try {
      await request('/cart/items', { method: 'POST', data: {
        productId: this.data.product.id,
        specOptionIds: Object.values(this.data.selections).sort((a,b) => String(a).localeCompare(String(b))),
        quantity: 1,
      } })
      wx.showToast({ title: '已加入购物车', icon: 'success' })
    } catch (e) { this.setData({ error: e.message }) } finally { this.setData({ adding: false }) }
  },
  openCart() { wx.navigateTo({ url: '/pages/cart/index' }) },
})
