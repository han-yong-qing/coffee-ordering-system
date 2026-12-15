const { request } = require('../../utils/request')
const { productView } = require('../../utils/catalog')
Page({
  data: { categories: [], categoryId: '', keyword: '', products: [], loading: false, error: '', page: 1, hasMore: false },
  onLoad() { this.generation = 0 },
  async onShow() {
    const category = getApp().globalData.menuCategoryId
    if (category !== undefined) { this.setData({ categoryId: category }); delete getApp().globalData.menuCategoryId }
    try { this.setData({ categories: (await request('/categories')).data }); await this.loadProducts(true) }
    catch (e) { this.setData({ error: e.message }) }
  },
  onKeyword(e) { this.setData({ keyword: e.detail.value }) },
  search() { this.loadProducts(true) },
  chooseCategory(e) { this.setData({ categoryId: e.currentTarget.dataset.id || '' }); this.loadProducts(true) },
  async loadProducts(reset = true) {
    if (!reset && this.data.loading) return
    const generation = ++this.generation
    const page = reset ? 1 : this.data.page + 1
    this.setData({ loading: true, error: '' })
    try {
      const query = '?page=' + page + '&size=10&keyword=' + encodeURIComponent(this.data.keyword.trim()) + (this.data.categoryId ? '&categoryId=' + this.data.categoryId : '')
      const { data } = await request('/products' + query)
      if (generation !== this.generation) return
      const products = (reset ? [] : this.data.products).concat(data.records.map(productView))
      this.setData({ products, page, hasMore: products.length < Number(data.total) })
    } catch (e) { if (generation === this.generation) this.setData({ error: e.message }) }
    finally { if (generation === this.generation) this.setData({ loading: false }) }
  },
  onReachBottom() { if (this.data.hasMore) this.loadProducts(false) },
  openProduct(e) { wx.navigateTo({ url: '/pages/product/index?id=' + e.currentTarget.dataset.id }) },
})
