// 执行真实小程序页面 JS；wx.request 由 Node fetch 适配，不替代微信编译/真机。
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const assert = require('node:assert/strict')
const root = path.resolve(__dirname, '..')
const app = { globalData: { apiBaseUrl: 'http://127.0.0.1:8080/api', token: '', user: null } }
const storage = new Map(), modules = new Map()
let failNetwork = false, pageDefinition, navigation
const wx = {
  request(options) {
    if (failNetwork) { options.fail(); return }
    fetch(options.url, { method: options.method, headers: options.header,
      body: options.data ? JSON.stringify(options.data) : undefined, signal: AbortSignal.timeout(options.timeout) })
      .then(async r => options.success({ statusCode: r.status, data: await r.json() })).catch(() => options.fail())
  },
  setStorageSync(k,v) { storage.set(k,v) }, getStorageSync(k) { return storage.get(k) }, removeStorageSync(k) { storage.delete(k) },
  navigateTo(value) { navigation=value.url }, switchTab(value) { navigation=value.url }, showToast() {},
}
function load(filename) {
  filename=path.resolve(filename)
  if (!filename.endsWith('.js')) filename += '.js'
  if (modules.has(filename)) return modules.get(filename).exports
  const module = { exports: {} }; modules.set(filename,module)
  vm.runInNewContext(fs.readFileSync(filename,'utf8'), {
    module, exports: module.exports, wx, getApp: () => app,
    require: value => load(path.resolve(path.dirname(filename),value)),
    Page: value => { pageDefinition=value }, Promise, Date, Error, console,
  }, { filename })
  return module.exports
}
function page(name) {
  load(path.join(root,'pages',name,'index.js'))
  return { ...pageDefinition, data: JSON.parse(JSON.stringify(pageDefinition.data)),
    setData(value) { Object.assign(this.data,value) } }
}
;(async()=>{
  const home=page('home');await home.loadHome()
  assert.ok(home.data.categories.length>=3);assert.ok(home.data.recommended.length>0);assert.equal(home.data.error,'')
  home.openProduct({currentTarget:{dataset:{id:'2'}}});assert.equal(navigation,'/pages/product/index?id=2')
  const menu=page('menu');menu.generation=0;await menu.onShow()
  assert.ok(menu.data.products.length>=8)
  menu.setData({keyword:'拿铁'});await menu.loadProducts(true)
  assert.ok(menu.data.products.length>0);assert.ok(menu.data.products.every(p=>p.name.includes('拿铁')))
  const detail=page('product');detail.productId='2';await detail.loadProduct()
  assert.equal(detail.data.totalPrice,'24.00');assert.equal(detail.data.missingRequired,false)
  const extra=detail.data.groups.find(g=>g.code==='SHOT').options[0]
  detail.selectOption({currentTarget:{dataset:{group:'SHOT',id:extra.id,required:false}}})
  assert.equal(detail.data.totalPrice,'27.00')
  detail.selectOption({currentTarget:{dataset:{group:'SHOT',id:extra.id,required:false}}})
  assert.equal(detail.data.totalPrice,'24.00')
  const profile=page('profile');await profile.onShow();assert.equal(profile.data.devLoginEnabled,true)
  await profile.login({currentTarget:{dataset:{mode:'dev'}}})
  assert.equal(profile.data.user.role,'USER');assert.equal(profile.data.user.id,'2');assert.ok(storage.get('coffee_token'))
  await profile.onShow();assert.equal(profile.data.user.id,'2')
  profile.logout();assert.equal(app.globalData.token,'');assert.equal(storage.has('coffee_token'),false)
  failNetwork=true;await home.loadHome();assert.ok(home.data.error);assert.equal(home.data.loading,false)
  const result={ runtime:'Node VM + wx.request fetch adapter (not WeChat runtime)',
    home:true,search:true,detail:true,specBase:'24.00',specWithExtra:'27.00',devLogin:true,me:true,logout:true,networkFailure:'handled' }
  fs.writeFileSync(path.join(root,'../docs/verification/phase2-miniprogram.json'),JSON.stringify(result,null,2))
  console.log(JSON.stringify(result))
})().catch(e=>{console.error(e.stack);process.exitCode=1})
