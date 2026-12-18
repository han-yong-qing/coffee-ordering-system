const { request } = require('../../utils/request')
Page({
  data:{id:'',loading:false,saving:false,error:'',form:{contactName:'',phone:'',province:'',city:'',district:'',detailAddress:'',isDefault:false}},
  onLoad(options){if(options.id){this.setData({id:options.id});this.load(options.id)}},
  async load(id){this.setData({loading:true});try{const {data}=await request('/addresses');const found=data.find(a=>String(a.id)===String(id));if(!found)throw new Error('地址不存在');this.setData({form:{contactName:found.contactName,phone:found.phone,province:found.province,city:found.city,district:found.district,detailAddress:found.detailAddress,isDefault:found.isDefault}})}catch(e){this.setData({error:e.message})}finally{this.setData({loading:false})}},
  input(e){const key=e.currentTarget.dataset.key;this.setData({['form.'+key]:e.detail.value})},
  toggleDefault(e){this.setData({'form.isDefault':e.detail.value})},
  async save(){
    if(this.data.saving)return
    const f=this.data.form
    if(!f.contactName.trim()||!/^1[3-9]\d{9}$/.test(f.phone)||!f.detailAddress.trim()){this.setData({error:'请填写联系人、有效手机号和详细地址'});return}
    this.setData({saving:true,error:''})
    try{const body={...f,contactName:f.contactName.trim(),detailAddress:f.detailAddress.trim()};await request(this.data.id?'/addresses/'+this.data.id:'/addresses',{method:this.data.id?'PUT':'POST',data:body});wx.showToast({title:'地址已保存',icon:'success'});wx.navigateBack()}
    catch(e){this.setData({error:e.message})}finally{this.setData({saving:false})}
  },
})
