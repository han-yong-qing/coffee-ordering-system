const { request } = require('../../utils/request')
const { productView } = require('../../utils/catalog')
Page({
  data: { items: [], selectedIds: [], goodsAmount: '0.00', loading: false, error: '' },
  onShow() { this.load() },
  goToMenu() { wx.switchTab({ url: '/pages/menu/index' }) },
  async load() {
    if (!getApp().globalData.token) { wx.showToast({ title: '请先登录', icon: 'none' }); wx.switchTab({ url: '/pages/profile/index' }); return }
    this.setData({ loading: true, error: '' })
    try {
      const { data } = await request('/cart')
      const items = data.items.map(item => ({ ...item, checked: item.available, displayImage: productView({ imageUrl: item.imageUrl }).displayImage }))
      this.setData({ items, selectedIds: items.filter(i => i.available).map(i => i.id), goodsAmount: data.goodsAmount })
    } catch (e) { this.setData({ error: e.message }) } finally { this.setData({ loading: false }) }
  },
  onSelect(e) {
    const values = e.detail.value.map(String)
    const items = this.data.items.map(item => ({ ...item, checked: item.available && values.includes(String(item.id)) }))
    const cents=items.filter(i => i.checked).reduce((sum,i)=>sum+Math.round(Number(i.subtotal)*100),0)
    this.setData({ items, selectedIds: items.filter(i => i.checked).map(i => i.id), goodsAmount:(cents/100).toFixed(2) })
  },
  async changeQuantity(e) {
    const item=e.currentTarget.dataset.item, delta=Number(e.currentTarget.dataset.delta)
    const quantity=Number(item.quantity)+delta
    if(quantity<1) return
    try { await request('/cart/items/'+item.id,{method:'PUT',data:{quantity}});await this.load() } catch(e) { this.setData({error:e.message}) }
  },
  async remove(e) {
    const id=e.currentTarget.dataset.id
    try { await request('/cart/items/'+id,{method:'DELETE'});await this.load() } catch(e) { this.setData({error:e.message}) }
  },
  checkout() {
    const ids=this.data.items.filter(i=>i.checked&&i.available).map(i=>i.id)
    if(!ids.length) { wx.showToast({title:'请选择可购买的商品',icon:'none'});return }
    wx.navigateTo({url:'/pages/checkout/index?cartItemIds='+encodeURIComponent(ids.join(','))})
  },
})
