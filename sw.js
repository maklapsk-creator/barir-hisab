// অ্যাপের ফাইল জমা রাখে, যাতে ইন্টারনেট ছাড়াও খোলে। ইন্টারনেট থাকলে সবসময় নতুনটা আনে।
const C='hisab-2',A=['./','index.html','fb.js','config.js','manifest.webmanifest','icon-192.png','icon-512.png'];
self.addEventListener('install',e=>e.waitUntil(caches.open(C).then(c=>c.addAll(A)).then(()=>self.skipWaiting())));
self.addEventListener('activate',e=>e.waitUntil(caches.keys().then(k=>Promise.all(k.filter(x=>x!==C&&x.startsWith('hisab-')).map(x=>caches.delete(x)))).then(()=>self.clients.claim())));
self.addEventListener('fetch',e=>{const u=new URL(e.request.url);if(e.request.method!=='GET'||!(u.origin===location.origin||/^fonts\.(googleapis|gstatic)\.com$/.test(u.hostname)))return;
  e.respondWith(fetch(e.request).then(r=>{if(r.ok){const k=r.clone();caches.open(C).then(c=>c.put(e.request,k))}return r}).catch(async()=>(await caches.match(e.request,{ignoreSearch:e.request.mode==='navigate'}))||Response.error()))});
