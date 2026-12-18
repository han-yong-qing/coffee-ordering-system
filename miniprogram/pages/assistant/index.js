const { request } = require('../../utils/request')
Page({
  data:{question:'',messages:[],loading:false,error:'',canSend:false},
  input(e){const question=e.detail.value;this.setData({question,canSend:!!question.trim()})},
  async send(){const question=this.data.question.trim();if(!question||this.data.loading)return;const messages=this.data.messages.concat({role:'user',text:question});this.setData({messages,question:'',canSend:false,loading:true,error:''});try{const {data}=await request('/ai/chat',{method:'POST',data:{question},timeout:24000});this.setData({messages:messages.concat({role:'assistant',text:data.answer}),error:''})}catch(e){this.setData({question,canSend:true,error:e.message+'；你可以保留问题后重试。'})}finally{this.setData({loading:false})}},
})
