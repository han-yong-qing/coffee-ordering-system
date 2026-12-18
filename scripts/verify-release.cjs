// 仅在专用验收库运行；两个普通用户 JWT 通过环境提供，不新增测试登录入口。
const assert=require('node:assert/strict'),fs=require('node:fs'),crypto=require('node:crypto')
const base=process.env.ACCEPTANCE_URL||'http://127.0.0.1:8090/api',output=process.env.ACCEPTANCE_OUTPUT||'docs/verification/phase5-release-api.json'
const first=process.env.ACCEPTANCE_USER_A,second=process.env.ACCEPTANCE_USER_B
if(!first||!second)throw new Error('Provide acceptance-only USER JWTs in environment')
async function call(path,method='GET',data,token,expected=200){const r=await fetch(base+path,{method,headers:{'Content-Type':'application/json',...(token?{Authorization:'Bearer '+token}:{})},body:data?JSON.stringify(data):undefined,signal:AbortSignal.timeout(26000)});const body=await r.json();assert.equal(r.status,expected,`${method} ${path}: ${r.status} ${body.message}`);return body.data}
;(async()=>{
 assert.equal((await call('/health/ready')).database,'UP');assert.equal((await call('/auth/options')).devLoginEnabled,false);await call('/auth/dev-login','POST',{},null,404)
 const admin=(await call('/admin/auth/login','POST',{username:process.env.ACCEPTANCE_ADMIN||'admin',password:process.env.ACCEPTANCE_PASSWORD||'CoffeeDev2026!'})).token
 assert.equal((await call('/admin/orders','GET',null,admin)).total,'0','Use a fresh seeded acceptance database; this verifier leaves its demonstration orders in that isolated database')
 assert.equal((await call('/auth/me','GET',null,first)).role,'USER');await call('/admin/stats','GET',null,second,403);await call('/orders','GET',null,'expired.invalid.token',401)
 const product=await call('/products/2'),specOptionIds=product.specs.filter(x=>x.defaultOption&&x.status===1).map(x=>x.id)
 const address=await call('/addresses','POST',{contactName:'验收测试联系人',phone:'13800138000',province:'测试省',city:'测试市',district:'测试区',detailAddress:'虚构验收地址1号',isDefault:true},first)
 await call('/addresses/'+address.id+'/default','PUT',{},second,404)
 async function checkout(requestId){const cart=await call('/cart/items','POST',{productId:product.id,specOptionIds,quantity:1},first);const input={addressId:address.id,cartItemIds:[cart.items[0].id],remark:'第五阶段独立验收'};const quote=await call('/orders/preview','POST',input,first);return {...input,requestId,quoteId:quote.quoteId}}
 const submit=await checkout(crypto.randomUUID());const order=await call('/orders','POST',submit,first);assert.equal(order.totalAmount,'27.00');assert.equal(order.status,'PENDING');assert.equal((await call('/orders','POST',submit,first)).id,order.id)
 await call('/orders/'+order.id,'GET',null,second,404);await call('/orders/'+order.id+'/cancel','POST',{},second,404)
 await call('/admin/orders/'+order.id+'/status','PUT',{status:'DELIVERED'},admin,409)
 for(const status of ['PREPARING','DELIVERING','DELIVERED'])await call('/admin/orders/'+order.id+'/status','PUT',{status},admin)
 await call('/orders/'+order.id+'/confirm','POST',{},first);const completed=await call('/orders/'+order.id,'GET',null,first);assert.equal(completed.status,'COMPLETED');assert.match(completed.createdAt,/\+08:00$/)
 await call('/orders/'+order.id+'/comment','POST',{score:5,content:'第五阶段验收评价：口味与配送体验良好。'},first);await call('/orders/'+order.id+'/comment','POST',{score:5,content:'重复评价'},first,409)
 const comment=(await call('/admin/comments','GET',null,admin)).records.find(x=>x.orderId===order.id);await call('/admin/comments/'+comment.id+'/visibility','PUT',{visible:false},admin);assert.equal((await call('/products/2/comments')).total,'0');await call('/admin/comments/'+comment.id+'/visibility','PUT',{visible:true},admin)
 const cancelled=await call('/orders','POST',await checkout(crypto.randomUUID()),first);await call('/orders/'+cancelled.id+'/cancel','POST',{reason:'验收取消回补'},first);await call('/orders/'+cancelled.id+'/cancel','POST',{},first,409)
 const after=await call('/products/2');assert.equal(after.stock,product.stock-1);assert.equal(after.sales,product.sales+1)
 const listing=await call('/orders','GET',null,first);assert.ok(listing.records.every(x=>!x.address.fullAddress&&x.address.phone==='138****8000'))
 const message=await call('/messages','POST',{content:'第五阶段验收留言'},first);await call('/admin/messages/'+message.id+'/reply','PUT',{content:'收到，感谢反馈。'},admin);assert.equal((await call('/messages/mine','GET',null,second)).total,'0');assert.equal((await call('/messages/mine','GET',null,first)).records[0].replyContent,'收到，感谢反馈。')
 const stats=await call('/admin/stats','GET',null,admin);assert.equal(stats.orderCount,'2');assert.equal(stats.completedAmount,'27.00');assert.equal(stats.orderAmount,'27.00');assert.equal(stats.topProducts[0].quantity,'1')
 const result={environment:'isolated acceptance database; packaged JAR prod + built admin assets',testIdentity:'Offline signed USER JWTs for two seeded acceptance accounts; not real WeChat login',health:true,developerLoginDisabled:true,authenticationAndRoleIsolation:true,completedDeliveryFlow:true,idempotentSubmission:true,illegalStateRejected:true,otherUserRejected:true,commentAndVisibility:true,cancellationRestoredOnce:true,orderListPersonalDataMinimized:true,orderTimeOffset:true,messageAndReply:true,stats:{orderCount:'2',completedAmount:'27.00',orderAmount:'27.00',completedQuantity:'1'}}
 if(process.env.ACCEPTANCE_AI==='true'){const answer=await call('/ai/chat','POST',{question:'请简短介绍拿铁。'},first);assert.ok(answer.answer);result.liveFreeAi=true;result.aiModel='glm-4-flash-250414'}
 fs.writeFileSync(output,JSON.stringify(result,null,2));console.log(JSON.stringify(result))
})().catch(e=>{console.error(e.message);process.exitCode=1})
