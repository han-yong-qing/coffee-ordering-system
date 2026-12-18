// 原始小程序 Page 脚本 + 真实 HTTP 适配；不是微信运行时验收。
// 留言标记仅用于开发联调，完成后使用专用 SQL 清理。
const fs=require('node:fs'),path=require('node:path'),vm=require('node:vm'),assert=require('node:assert/strict')
const root=path.resolve(__dirname,'..'),modules=new Map();let definition,forceFailure=false
const app={globalData:{apiBaseUrl:'http://127.0.0.1:8080/api',token:'',user:null}}
const wx={request(o){if(forceFailure){o.fail();return}fetch(o.url,{method:o.method,headers:o.header,body:o.data?JSON.stringify(o.data):undefined,signal:AbortSignal.timeout(o.timeout)}).then(async r=>o.success({statusCode:r.status,data:await r.json()})).catch(()=>o.fail())},showToast(){},removeStorageSync(){},setStorageSync(){},switchTab(){},navigateTo(){}}
function load(file){file=path.resolve(root,file.endsWith('.js')?file:file+'.js');if(modules.has(file))return modules.get(file).exports;const m={exports:{}};modules.set(file,m);vm.runInNewContext(fs.readFileSync(file,'utf8'),{module:m,exports:m.exports,wx,getApp:()=>app,require:p=>load(path.relative(root,path.resolve(path.dirname(file),p))),Page:d=>{definition=d},Promise,Date,Error,console},{filename:file});return m.exports}
function page(file){load(file);return {...definition,data:JSON.parse(JSON.stringify(definition.data)),setData(v){Object.assign(this.data,v)}}}
const request=(p,o)=>load('utils/request.js').request(p,o)
;(async()=>{
 const auth=(await request('/auth/dev-login',{method:'POST'})).data;app.globalData.token=auth.token
 const feedback=page('pages/feedback/index');feedback.input({detail:{value:'第四阶段联调测试留言'}});await feedback.submit();assert.equal(feedback.data.error,'');assert.equal(feedback.data.content,'');const item=feedback.data.messages.find(x=>x.content==='第四阶段联调测试留言');assert.ok(item)
 fs.writeFileSync(path.join(root,'../.local/phase4-message.json'),JSON.stringify({id:item.id}))
 const admin=await request('/admin/auth/login',{method:'POST',data:{username:'admin',password:'CoffeeDev2026!'}})
 await request('/admin/messages/'+item.id+'/reply',{method:'PUT',data:{content:'第四阶段联调测试回复'},header:{Authorization:'Bearer '+admin.data.token}})
 await feedback.load();assert.equal(feedback.data.messages.find(x=>x.id===item.id).replyContent,'第四阶段联调测试回复')
 const chat=page('pages/assistant/index');chat.input({detail:{value:'拿铁是什么？请简要回答。'}});await chat.send();assert.equal(chat.data.error,'');assert.equal(chat.data.messages.length,2);assert.ok(chat.data.messages[1].text.length>0)
 forceFailure=true;chat.input({detail:{value:'请介绍澳白'}});await chat.send();assert.equal(chat.data.question,'请介绍澳白');assert.equal(chat.data.loading,false);assert.ok(chat.data.error)
 const result={runtime:'Node VM + wx.request HTTP adapter; not WeChat runtime',messageSubmit:true,adminReply:true,replyVisibleToOwner:true,liveModelAnswer:true,model:'glm-4-flash-250414',networkFailureRetainsQuestion:true,loadingReset:true}
 fs.writeFileSync(path.join(root,'../docs/verification/phase4-miniprogram.json'),JSON.stringify(result,null,2));console.log(JSON.stringify(result))
})().catch(e=>{console.error(e.stack);process.exitCode=1})
