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
