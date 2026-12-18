const { request } = require('../../utils/request')
Page({
  data:{orders:[],loading:false,error:'',filter:'',page:1,hasMore:false},
  onShow(){this.load(true)},
  async load(reset=true){
    if(!getApp().globalData.token){this.setData({orders:[],error:'请先登录后查看订单'});return}
    if(this.data.loading)return
    this.setData({loading:true,error:''})
    try{const page=reset?1:this.data.page+1;const {data}=await request('/orders?page='+page+'&size=10'+(this.data.filter?'&status='+this.data.filter:''));this.setData({orders:(reset?[]:this.data.orders).concat(data.records),page,hasMore:(reset?0:this.data.orders.length)+data.records.length<Number(data.total)})}
    catch(e){this.setData({error:e.message})}finally{this.setData({loading:false})}
  },
  setFilter(e){this.setData({filter:e.currentTarget.dataset.status||''});this.load(true)},
  onReachBottom(){if(this.data.hasMore)this.load(false)},
  open(e){wx.navigateTo({url:'/pages/order-detail/index?id='+e.currentTarget.dataset.id})},
  login(){wx.switchTab({url:this.data.error==='请先登录后查看订单'?'/pages/profile/index':'/pages/menu/index'})},
})
