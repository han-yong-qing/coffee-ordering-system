const { request } = require('../../utils/request')
Page({
  data:{addresses:[],loading:false,error:'',chooseMode:false},
  onLoad(options){this.setData({chooseMode:options.choose==='1'})},
  onShow(){this.load()},
  async load(){
    if(!getApp().globalData.token){wx.showToast({title:'请先登录',icon:'none'});wx.switchTab({url:'/pages/profile/index'});return}
    this.setData({loading:true,error:''})
    try{this.setData({addresses:(await request('/addresses')).data})}catch(e){this.setData({error:e.message})}finally{this.setData({loading:false})}
  },
  add(){wx.navigateTo({url:'/pages/address/edit'})},
  edit(e){wx.navigateTo({url:'/pages/address/edit?id='+e.currentTarget.dataset.id})},
  async setDefault(e){try{await request('/addresses/'+e.currentTarget.dataset.id+'/default',{method:'PUT'});await this.load()}catch(err){this.setData({error:err.message})}},
  async remove(e){try{await request('/addresses/'+e.currentTarget.dataset.id,{method:'DELETE'});await this.load()}catch(err){this.setData({error:err.message})}},
  choose(e){if(!this.data.chooseMode)return;wx.setStorageSync('checkout_address_id',String(e.currentTarget.dataset.id));wx.navigateBack()},
})
