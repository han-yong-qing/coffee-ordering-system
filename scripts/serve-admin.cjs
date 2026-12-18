// 本地交付验收用静态服务器与固定后端代理，不替代 HTTPS/Nginx。
const http=require('node:http'),fs=require('node:fs'),path=require('node:path')
const args=process.argv.slice(2),root=path.resolve(args[0]||'admin-web/dist'),port=Number(args[1]||8090),upstream=new URL(args[2]||'http://127.0.0.1:8091')
if(upstream.protocol!=='http:'||!['127.0.0.1','localhost'].includes(upstream.hostname))throw new Error('Only a local HTTP backend is supported')
if(!fs.existsSync(path.join(root,'index.html')))throw new Error('Build admin-web first or specify its dist directory')
const types={'.html':'text/html; charset=utf-8','.js':'application/javascript; charset=utf-8','.css':'text/css; charset=utf-8','.svg':'image/svg+xml','.png':'image/png','.json':'application/json; charset=utf-8','.ico':'image/x-icon'}
http.createServer((req,res)=>{
 let name;try{name=decodeURIComponent(new URL(req.url,'http://localhost').pathname)}catch{res.writeHead(400);return res.end()}
 if(name.startsWith('/api/')||name.startsWith('/media/')||name==='/assets/coffee-placeholder.svg'){
  const proxy=http.request({hostname:upstream.hostname,port:upstream.port,path:req.url,method:req.method,headers:{...req.headers,host:upstream.host}},response=>{res.writeHead(response.statusCode,response.headers);response.pipe(res)})
  proxy.setTimeout(30000,()=>proxy.destroy());proxy.on('error',()=>{if(!res.headersSent)res.writeHead(502,{'Content-Type':'application/json'});res.end(JSON.stringify({code:50200,message:'后端连接失败',data:null}))});req.pipe(proxy);return
 }
 if(!['GET','HEAD'].includes(req.method)){res.writeHead(405);return res.end()}
 let file=path.resolve(root,'.'+name)
 if(!file.startsWith(root+path.sep)&&file!==root){res.writeHead(403);return res.end()}
 if(!fs.existsSync(file)||!fs.statSync(file).isFile()){
  if(path.extname(name)){res.writeHead(404);return res.end()}
  file=path.join(root,'index.html')
 }
 res.writeHead(200,{'Content-Type':types[path.extname(file)]||'application/octet-stream','Cache-Control':'no-cache','X-Content-Type-Options':'nosniff'});if(req.method==='HEAD')return res.end();fs.createReadStream(file).pipe(res)
}).listen(port,'127.0.0.1',()=>console.log(`Local release: http://127.0.0.1:${port}`))
