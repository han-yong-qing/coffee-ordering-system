const { request } = require('../../utils/request')
const { productView } = require('../../utils/catalog')
const { groupSpecs, selectionView } = require('../../utils/specs')
Page({
  data: { product: null, groups: [], selections: {}, totalPrice: '0.00', loading: true, error: '', missingRequired: false },
  onLoad(options) { this.productId = options.id; this.loadProduct() },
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
})
