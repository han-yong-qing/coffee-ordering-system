const { request } = require('../../utils/request')
Page({
  data:{cartItemIds:[],addresses:[],address:null,quote:null,remark:'',loading:true,submitting:false,error:''},
  onLoad(options){this.setData({cartItemIds:(options.cartItemIds||'').split(',').filter(Boolean)})},
  onShow(){this.load()},
  async load(){
    if(!getApp().globalData.token){wx.showToast({title:'请先登录',icon:'none'});wx.switchTab({url:'/pages/profile/index'});return}
    if(!this.data.cartItemIds.length){this.setData({loading:false,error:'没有选择可结算的商品'});return}
    this.setData({loading:true,error:''})
    try{
      const {data:addresses}=await request('/addresses')
      const selected=String(wx.getStorageSync('checkout_address_id')||'')
      const address=addresses.find(a=>String(a.id)===selected)||addresses.find(a=>a.isDefault)||addresses[0]||null
      this.setData({addresses,address})
      if(!address){this.setData({quote:null,error:'请先添加收货地址'});return}
      await this.preview()
    }catch(e){this.setData({error:e.message})}finally{this.setData({loading:false})}
  },
  async preview(){
    if(!this.data.address)return
    this.setData({loading:true,error:''})
    try{const {data}=await request('/orders/preview',{method:'POST',data:{addressId:this.data.address.id,cartItemIds:this.data.cartItemIds,remark:this.data.remark}});this.setData({quote:data})}
    catch(e){this.setData({quote:null,error:e.message})}finally{this.setData({loading:false})}
  },
  chooseAddress(){wx.navigateTo({url:'/pages/address/list?choose=1'})},
  onRemark(e){this.setData({remark:e.detail.value})},
  async submit(){
    if(!this.data.quote||this.data.submitting)return
    this.setData({submitting:true,error:''})
    const requestId='wx-'+Date.now()+'-'+Math.floor(Math.random()*1000000000)
    try{
      const {data}=await request('/orders',{method:'POST',data:{addressId:this.data.address.id,cartItemIds:this.data.cartItemIds,requestId,quoteId:this.data.quote.quoteId,remark:this.data.remark}})
      wx.removeStorageSync('checkout_address_id')
      wx.redirectTo({url:'/pages/order-detail/index?id='+data.id})
    }catch(e){this.setData({error:e.message})}finally{this.setData({submitting:false})}
  },
  backToCart(){wx.navigateBack()},
})
