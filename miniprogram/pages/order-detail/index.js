const { request } = require('../../utils/request')
Page({
  data:{order:null,loading:true,error:'',busy:false,score:5,comment:'',stars:[1,2,3,4,5]},
  onLoad(options){this.orderId=options.id},
  onShow(){this.load()},
  async load(){
    this.setData({loading:true,error:''})
    try{const {data}=await request('/orders/'+this.orderId);this.setData({order:data})}
    catch(e){this.setData({error:e.message})}finally{this.setData({loading:false})}
  },
  async cancel(){
    if(this.data.busy)return
    this.setData({busy:true,error:''})
    try{const {data}=await request('/orders/'+this.orderId+'/cancel',{method:'POST',data:{reason:'用户取消'}});this.setData({order:data});wx.showToast({title:'订单已取消',icon:'success'})}
    catch(e){this.setData({error:e.message})}finally{this.setData({busy:false})}
  },
  async confirm(){
    if(this.data.busy)return
    this.setData({busy:true,error:''})
    try{const {data}=await request('/orders/'+this.orderId+'/confirm',{method:'POST'});this.setData({order:data});wx.showToast({title:'已确认收货',icon:'success'})}
    catch(e){this.setData({error:e.message})}finally{this.setData({busy:false})}
  },
  setScore(e){this.setData({score:Number(e.currentTarget.dataset.score)})},
  setComment(e){this.setData({comment:e.detail.value})},
  async submitComment(){if(this.data.busy)return;this.setData({busy:true,error:''});try{await request('/orders/'+this.orderId+'/comment',{method:'POST',data:{score:this.data.score,content:this.data.comment}});await this.load();wx.showToast({title:'感谢你的评价',icon:'success'})}catch(e){this.setData({error:e.message})}finally{this.setData({busy:false})}},
  goOrders(){wx.switchTab({url:'/pages/orders/index'})},
})
