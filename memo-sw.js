// Static shell only. Supabase, map requests and user media bypass this worker.
const digest='fb36c9d885f9d3090c5ff2f849dc5f39cc572eae9e211258284604dd8902df77';
const scope=new URL('./',self.registration.scope),shell=new URL('index.html',scope);
const prefix='hhx-shell-',cacheName=prefix+digest.slice(0,16);
self.addEventListener('install',event=>event.waitUntil((async()=>{
 const page=await fetch(shell,{cache:'no-store',credentials:'omit'});
 if(!page.ok)throw Error('HHX shell unavailable');
 const bytes=new Uint8Array(await crypto.subtle.digest('SHA-256',await page.clone().arrayBuffer()));
 if(Array.from(bytes,x=>x.toString(16).padStart(2,'0')).join('')!==digest)throw Error('HHX update incomplete');
 const cache=await caches.open(cacheName);
 await cache.put(shell,page);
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
   try{
    const response=await fetch(req,{cache:'no-cache'});
    if(response.ok||response.status<500)return response;
   }catch{}
   return (await caches.match(shell,{cacheName}))||Response.error();
  })());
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
