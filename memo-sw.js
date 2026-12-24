// Static shell only. Supabase, map requests and user media bypass this worker.
const digest='9328e8680c4ef82eae4cbbb70aab5385155a3a6f3657507c2262e39a141217bc',bundle='hhx-4e5a164705010c.js',integrity='sha256-TloWRwUBDLScmN0zujJfXT2vF63Nux0vgRpboVMnPJI=';
const scope=new URL('./',self.registration.scope),shell=new URL('index.html',scope);
const prefix='hhx-shell-',cacheName=prefix+digest.slice(0,16);
self.addEventListener('install',event=>event.waitUntil((async()=>{
 const page=await fetch(shell,{cache:'no-store',credentials:'omit'});
 if(!page.ok)throw Error('HHX shell unavailable');
 const bytes=new Uint8Array(await crypto.subtle.digest('SHA-256',await page.clone().arrayBuffer()));
 if(Array.from(bytes,x=>x.toString(16).padStart(2,'0')).join('')!==digest)throw Error('HHX update incomplete');
 const cache=await caches.open(cacheName);
 const js=await fetch(new URL(bundle,scope),{integrity,cache:'no-cache',credentials:'omit'});
 if(!js.ok)throw Error('HHX bundle unavailable');
 await Promise.all([cache.put(shell,page),cache.put(new URL(bundle,scope),js)]);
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
   if(local&&req.cache!=='reload'&&req.cache!=='no-cache')return local;
   try{
    const response=await fetch(req,{cache:'no-cache'});
    if(response.ok||response.status<500)return response;
   }catch{}
   return local||Response.error();
  })());
 }else if(name===bundle&&!u.search){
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
