// Cache only public app assets. User data and proxied map responses are never saved here.
const digest='19980698e663f0c15a6f5bd7f8d74a584e055965d3e4dec7c4d84230a61f3090',bundle='hhx-cae7c321c71f0f.js',integrity='sha256-yufDIccfD2aBbffjxyDH+/lW2OTbwfVgsh3rX7WSAQQ=';
const scope=new URL('./',self.registration.scope),shell=new URL('index.html',scope);
const kitchen='kitchen-89be2e1a83bba7.js',kitchenSri='sha256-ib4uGoO7p5wLo4+XHYyB3VFM6LaeAe56t7ujlNIdFZg=';
const prefix='hhx-shell-',cacheName=prefix+digest.slice(0,16);
async function verifiedAsset(name,sri){
 const url=new URL(name,scope);
 for(let attempt=0;attempt<3;attempt++){
  if(attempt)url.searchParams.set('build',digest+'-'+attempt+'-'+Date.now());
  try{
   const response=await fetch(url,{cache:attempt||!sri?'no-store':'force-cache',credentials:'omit',redirect:'error',...(sri?{integrity:sri}:{})});
   if(!response.ok)continue;
   if(!sri){
    const bytes=new Uint8Array(await crypto.subtle.digest('SHA-256',await response.clone().arrayBuffer()));
    if(Array.from(bytes,x=>x.toString(16).padStart(2,'0')).join('')!==digest)continue;
   }
   return response;
  }catch{}
 }
 throw Error('HHX update incomplete');
}
self.addEventListener('install',event=>event.waitUntil((async()=>{
 const page=await verifiedAsset('index.html?build='+digest);
 const [js,recipes]=await Promise.all([verifiedAsset(bundle,integrity),verifiedAsset(kitchen,kitchenSri)]);
 const cache=await caches.open(cacheName);
 await Promise.all([cache.put(shell,page),cache.put(new URL(bundle,scope),js),cache.put(new URL(kitchen,scope),recipes)]);
 await self.skipWaiting();
})()));
self.addEventListener('activate',event=>event.waitUntil((async()=>{
 for(const k of await caches.keys())if(k.startsWith(prefix)&&k!==cacheName)await caches.delete(k);
 await self.clients.claim();
 try{
  const cache=await caches.open(cacheName);
  await cache.addAll(['hhx-192.png','hhx-512.png','manifest.webmanifest'].map(f=>new URL(f,scope).href));
 }catch{}
})()));
self.addEventListener('message',e=>{
 if(e.data?.type==='HHX_BUILD')e.ports?.[0]?.postMessage({digest,bundle,kitchen});
});
// A short per-host cooldown avoids a failed connection for every tile in one viewport.
const retryAt=new Map();
async function loadMapPart(req,alternate){
 const origin=new URL(req.url).origin;
 if(!(retryAt.get(origin)>Date.now())){
  try{return await fetch(req)}catch(error){if(req.signal.aborted)throw error;retryAt.set(origin,Date.now()+120000)}
 }
 return alternate();
}
self.addEventListener('fetch',event=>{
 const req=event.request,u=new URL(req.url);
 if(u.origin===scope.origin&&u.pathname===scope.pathname+'release.json')return;
 if(req.method==='POST'&&u.origin==='https://jsapi.amap.com'&&u.pathname==='/web_map/get_tile'){
  const copy=req.clone();
  event.respondWith(loadMapPart(req,async()=>{
   const relay=new URL('https://fqutrjerofrsxygglnix.supabase.co/functions/v1/hhx-map/web_map/get_tile');
   relay.searchParams.set('key',u.searchParams.get('key')||'');
   return fetch(relay,{method:'POST',mode:'cors',credentials:'omit',cache:'no-store',referrerPolicy:'origin',headers:{'Content-Type':copy.headers.get('content-type')||'application/octet-stream'},body:await copy.arrayBuffer()});
  }));return;
 }
 if(req.method==='GET'&&/^o[1-4]\.amap\.com$/.test(u.host)&&/^\/(?:style|icon|font)\//.test(u.pathname)){
  event.respondWith(loadMapPart(req,()=>fetch('https://fqutrjerofrsxygglnix.supabase.co/functions/v1/hhx-map/styles/'+u.host.split('.')[0]+u.pathname+u.search,{mode:'cors',credentials:'omit',cache:'no-store',referrerPolicy:'origin'})));
  return;
 }
 if(req.method==='GET'&&u.origin==='https://jsapi.amap.com'&&u.pathname==='/web/init'){
  event.respondWith(loadMapPart(req,()=>{
   const dest=new URL('https://fqutrjerofrsxygglnix.supabase.co/functions/v1/hhx-map/web/init');
   dest.searchParams.set('key',u.searchParams.get('key')||'');
   return fetch(dest,{mode:'cors',credentials:'omit',cache:'no-store',referrerPolicy:'origin'});
  }));return;
 }
 if(req.method==='GET'&&u.origin==='https://webapi.amap.com'&&(
   u.pathname==='/mapsplugin'&&['WebGLRender','AMap.Transfer'].includes(u.searchParams.get('cls'))||/^\/theme\/v2\.0\/logo(?:@[12]x)?\.png$/.test(u.pathname)
  )){
   event.respondWith(loadMapPart(req,()=>{
    const url=new URL('https://fqutrjerofrsxygglnix.supabase.co/functions/v1/hhx-map'+u.pathname);
    if(u.pathname==='/mapsplugin'){url.searchParams.set('cls',u.searchParams.get('cls'));url.searchParams.set('v',u.searchParams.get('v'))}
    return fetch(url,{mode:'cors',credentials:'omit',cache:'no-store',referrerPolicy:'origin'});
   }));
   return;
 }
 if(req.method!=='GET'||u.origin!==scope.origin||!u.pathname.startsWith(scope.pathname))return;
 const name=u.pathname.slice(scope.pathname.length);
 if(req.mode==='navigate'&&(!name||name==='index.html')){
  event.respondWith((async()=>{
   const local=await caches.match(shell,{cacheName});
   if(local&&(!u.searchParams.has('refresh')||u.searchParams.get('refresh')===digest))return local;
   try{
    const response=await fetch(req,{cache:'no-store'});
    if(response.ok||response.status<500)return response;
   }catch{}
   return local||Response.error();
  })());
 }else if(/^assets\/kitchen\/thumb-(atlas|dish-[0-6])-[a-f0-9]{10}\.webp$/.test(name)&&!u.search){
  event.respondWith((async()=>{
   const cache=await caches.open(cacheName);
   const local=await cache.match(req);
   if(local)return local;
   const res=await fetch(req);
   if(res.ok&&res.headers.get('content-type')?.includes('image/webp'))await cache.put(req,res.clone()).catch(()=>{});
   return res;
  })());
 }else if((name===bundle||name===kitchen)&&!u.search){
  event.respondWith(caches.match(req,{cacheName}).then(r=>r||fetch(req)));
 }else if(['hhx-192.png','hhx-512.png','manifest.webmanifest'].includes(name)&&!u.search){
  event.respondWith(caches.match(req,{cacheName}).then(r=>r||fetch(req)));
 }
});
self.addEventListener('notificationclick',event=>{
 if(event.notification.data?.app)return;
 event.notification.close();
 event.waitUntil((async()=>{
  const base=new URL('./',self.registration.scope);
  const views=await self.clients.matchAll({type:'window',includeUncontrolled:true});
  const view=views.find(c=>c.url.split('#')[0]===base.href);
  if(!view)return self.clients.openWindow(base.href+'#memo');
  await view.focus();
  view.postMessage('hhx:open-memo');
 })());
});
self.addEventListener('push',event=>{
 const p=event.data?.json()||{},app=p.app==='kitchen'?'kitchen':'memo',due=p.kind==='due',label=due?'待办提醒':app==='memo'?'便签 · 新待办':'厨房 · 新点单';
 event.waitUntil((async()=>{
  const windows=await self.clients.matchAll({type:'window',includeUncontrolled:true});
  for(const win of windows)if(win.url.startsWith(scope.href)&&!new URL(win.url).searchParams.has('demo'))win.postMessage({hhx:'news',app,event:p.event});
  await self.registration.showNotification('HHX · '+label,{body:due?'待办提醒时间到了，点击查看':app==='memo'?'家庭有新待办，点击查看':'家庭有新点单，点击查看',icon:new URL('hhx-192.png',scope).href,tag:'hhx-'+app+'-'+p.event,
   silent:false,requireInteraction:due,vibrate:due?[420,120,420,120,420]:[160,80,180],data:{app,event:p.event}});
 })());
});
self.addEventListener('notificationclick',event=>{
 const app=event.notification.data?.app;
 if(!['memo','kitchen'].includes(app))return;
 event.notification.close();
 event.waitUntil((async()=>{
  const windows=await self.clients.matchAll({type:'window',includeUncontrolled:true});
  const existing=windows.find(w=>w.url.startsWith(scope.href)&&!new URL(w.url).searchParams.has('demo'));
  if(existing){await existing.focus();existing.postMessage({hhx:'openNews',app,event:event.notification.data.event});return}
  const link=new URL('./',scope);link.searchParams.set('notice',app);link.searchParams.set('event',event.notification.data.event);link.hash=app;await self.clients.openWindow(link.href);
 })());
});
