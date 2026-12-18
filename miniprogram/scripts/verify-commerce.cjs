// 在 Node VM 中执行小程序原始 Page JS，通过 wx.request 适配器调用真实 dev API。
// 本脚本仅创建并删除开发用户地址/购物车记录，不创建正式订单。
const fs=require('node:fs'),path=require('node:path'),vm=require('node:vm'),assert=require('node:assert/strict')
const root=path.resolve(__dirname,'..'),modules=new Map(),storage=new Map()
const app={globalData:{apiBaseUrl:'http://127.0.0.1:8080/api',token:'',user:null}}
let definition,navigation
const wx={
 request(options){fetch(options.url,{method:options.method,headers:options.header,body:options.data?JSON.stringify(options.data):undefined,signal:AbortSignal.timeout(options.timeout)})
  .then(async r=>options.success({statusCode:r.status,data:await r.json()})).catch(()=>options.fail())},
 getStorageSync(k){return storage.get(k)},setStorageSync(k,v){storage.set(k,v)},removeStorageSync(k){storage.delete(k)},
 showToast(){},switchTab(v){navigation=v.url},navigateTo(v){navigation=v.url},navigateBack(){navigation='back'},redirectTo(v){navigation=v.url},
}
function load(file){file=path.resolve(root,file.endsWith('.js')?file:file+'.js');if(modules.has(file))return modules.get(file).exports
 const m={exports:{}};modules.set(file,m);vm.runInNewContext(fs.readFileSync(file,'utf8'),{module:m,exports:m.exports,wx,getApp:()=>app,
  require:p=>load(path.relative(root,path.resolve(path.dirname(file),p))),Page:d=>{definition=d},Promise,Date,Error,console},{filename:file});return m.exports}
function page(file){load(file);const instance={...definition,data:JSON.parse(JSON.stringify(definition.data)),setData(value){for(const [key,v]of Object.entries(value)){const parts=key.split('.');let node=this.data;while(parts.length>1){const p=parts.shift();node=node[p]||(node[p]={})}node[parts[0]]=v}}};return instance}
function requestApi(path,options){return load('utils/request.js').request(path,options)}
;(async()=>{
 const profile=page('pages/profile/index');await profile.onShow();await profile.login({currentTarget:{dataset:{mode:'dev'}}});assert.equal(app.globalData.user.role,'USER')
 for(const a of (await requestApi('/addresses')).data.filter(x=>x.contactName==='第三阶段验证用户'))await requestApi('/addresses/'+a.id,{method:'DELETE'})
 const edit=page('pages/address/edit');
 for(const [key,value] of Object.entries({contactName:'第三阶段验证用户',phone:'13700137000',province:'河南省',city:'郑州市',district:'金水区',detailAddress:'开发测试地址 3 号'}))edit.input({currentTarget:{dataset:{key}},detail:{value}})
 await edit.save();assert.equal(navigation,'back')
 const address=page('pages/address/list');await address.load();assert.equal(address.data.addresses.length,1);assert.equal(address.data.addresses[0].isDefault,true)
 const product=page('pages/product/index');product.productId='2';await product.loadProduct();await product.addToCart()
 const cart=page('pages/cart/index');await cart.load();assert.equal(cart.data.items.length,1);assert.equal(cart.data.goodsAmount,'24.00')
 await cart.changeQuantity({currentTarget:{dataset:{item:cart.data.items[0],delta:1}}});assert.equal(cart.data.items[0].quantity,2);assert.equal(cart.data.goodsAmount,'48.00')
 cart.checkout();assert.match(navigation,/^\/pages\/checkout\/index\?cartItemIds=/)
 const checkout=page('pages/checkout/index');checkout.onLoad({cartItemIds:String(cart.data.items[0].id)});await checkout.load()
 assert.equal(checkout.data.quote.totalAmount,'51.00');assert.equal(checkout.data.quote.deliveryFee,'3.00');assert.equal(checkout.data.error,'')
 // Empty the temporary cart, then remove the temporary address through its real page methods.
 const item=cart.data.items[0];await cart.remove({currentTarget:{dataset:{id:item.id}}});assert.equal(cart.data.items.length,0)
 await address.remove({currentTarget:{dataset:{id:address.data.addresses[0].id}}});assert.equal(address.data.addresses.length,0)
 const result={runtime:'Node VM + wx.request fetch adapter (not WeChat runtime)',devLogin:true,addressCrud:true,defaultAddress:true,addToCart:true,quantityUpdate:true,cartTotal:'48.00',serverQuote:'51.00',deliveryFee:'3.00',checkoutPreview:true,temporaryRecordsRemoved:true,orderSubmission:'covered by transactional backend integration tests'}
 fs.writeFileSync(path.join(root,'../docs/verification/phase3-miniprogram.json'),JSON.stringify(result,null,2));console.log(JSON.stringify(result))
})().catch(e=>{console.error(e.stack);process.exitCode=1})
