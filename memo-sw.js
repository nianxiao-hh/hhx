// Static shell only. Supabase, map requests and user media bypass this worker.
const digest='fdf3b1887e1c32dae74890fcea4af82fbdbd7a5a7117e9ec8171b159686a6cc0',bundle='hhx-cede42e73665e2.js',integrity='sha256-zt5C5zZl4neovfc/6fpRWN7NGaB7rEsfg03rFK+W3AU=';
const scope=new URL('./',self.registration.scope),shell=new URL('index.html',scope);
const kitchen='kitchen-675a7e6a1c9281.js',kitchenSri='sha256-Z1p+ahySgW5pgOo3tQGfpy7OrLIgUoe1yA1a73jCFvU=';
const prefix='hhx-shell-',cacheName=prefix+digest.slice(0,16);
self.addEventListener('install',event=>event.waitUntil((async()=>{
 const page=await fetch(shell,{cache:'no-cache',credentials:'omit'});
 if(!page.ok)throw Error('HHX shell unavailable');
 const bytes=new Uint8Array(await crypto.subtle.digest('SHA-256',await page.clone().arrayBuffer()));
 if(Array.from(bytes,x=>x.toString(16).padStart(2,'0')).join('')!==digest)throw Error('HHX update incomplete');
 const cache=await caches.open(cacheName);
 const [js,recipes]=await Promise.all([[bundle,integrity],[kitchen,kitchenSri]].map(([name,sri])=>fetch(new URL(name,scope),{integrity:sri,cache:'force-cache',credentials:'omit'})));
 if(!js.ok||!recipes.ok)throw Error('HHX bundle unavailable');
 await Promise.all([cache.put(shell,page),cache.put(new URL(bundle,scope),js),cache.put(new URL(kitchen,scope),recipes)]);
 await cache.addAll(['hhx-192.png','hhx-512.png','manifest.webmanifest'].map(f=>new URL(f,scope).href));
 await self.skipWaiting();
})()));
self.addEventListener('activate',event=>event.waitUntil((async()=>{
 for(const k of await caches.keys())if(k.startsWith(prefix)&&k!==cacheName)await caches.delete(k);
 await self.clients.claim();
})()));
self.addEventListener('fetch',event=>{
 const req=event.request,u=new URL(req.url);
 if(req.method!=='GET'||u.origin!==scope.origin||!u.pathname.startsWith(scope.pathname))return;
 const name=u.pathname.slice(scope.pathname.length);
 if(req.mode==='navigate'&&(!name||name==='index.html')){
  event.respondWith((async()=>{
   const local=await caches.match(shell,{cacheName});
   if(local&&!u.searchParams.has('refresh'))return local;
   try{
    const response=await fetch(req,{cache:'no-cache'});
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
