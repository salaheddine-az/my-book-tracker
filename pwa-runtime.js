/* Runtime for the installable web app.
   Signed out: the library lives in this browser (IndexedDB).
   Signed in (Firebase): the library syncs to the person's account, works offline, and the family circle is on. */
(function(){
  var CFG=window.FIREBASE_CONFIG||null,LS={get:function(k){try{return localStorage.getItem(k)}catch(e){return null}},set:function(k,v){try{v==null?localStorage.removeItem(k):localStorage.setItem(k,v)}catch(e){}}};
  /* invite links: remember ?join=CODE, then tidy the address */
  try{var u=new URL(location.href),j=u.searchParams.get("join");if(j&&/^[A-Za-z0-9]{10,40}$/.test(j)){LS.set("bt-join",j);u.searchParams.delete("join");history.replaceState(null,"",u.pathname+u.search+u.hash)}}catch(e){}
  if(CFG&&LS.get("bt-signed")==="1")document.documentElement.classList.add("cloud");
  var seg=function(p){return p.split("/").length},clone=function(d){return d===undefined?undefined:JSON.parse(JSON.stringify(d))};
  var hex=function(n){var a=new Uint8Array(n||16);crypto.getRandomValues(a);return Array.from(a,function(x){return x.toString(16).padStart(2,"0")}).join("")};
  function err(m){return {code:"invalid_argument",message:m}}
  function b64(bl){return new Promise(function(res,rej){var fr=new FileReader();fr.onload=function(){res(String(fr.result).split(",")[1]||"")};fr.onerror=rej;fr.readAsDataURL(bl)})}

  /* ---------- this browser's storage ---------- */
  var idb=null,store={},subs=[];
  var openDb=new Promise(function(res){
    try{var r=indexedDB.open("book-tracker",1);
      r.onupgradeneeded=function(){var d=r.result;if(!d.objectStoreNames.contains("kv"))d.createObjectStore("kv");if(!d.objectStoreNames.contains("blobs"))d.createObjectStore("blobs")};
      r.onsuccess=function(){idb=r.result;var q=idb.transaction("kv").objectStore("kv").openCursor();
        q.onsuccess=function(){var c=q.result;if(c){store[c.key]=c.value;c.continue()}else res()};q.onerror=function(){res()}};
      r.onerror=function(){res()}}catch(e){res()}});
  try{navigator.storage&&navigator.storage.persist&&navigator.storage.persist()}catch(e){}
  function idbReq(st,mode,fn){return new Promise(function(res,rej){if(!idb)return res(null);var t=idb.transaction(st,mode),q=fn(t.objectStore(st));t.oncomplete=function(){res(q&&q.result)};t.onerror=function(){rej({code:"error",message:"Couldn't save on this device"})}})}
  var putKV=function(k,v){return idbReq("kv","readwrite",function(s){return v===undefined?s.delete(k):s.put(v,k)})};
  var putBlob=function(id,bl){return idbReq("blobs","readwrite",function(s){return s.put(bl,id)})};
  var getBlob=function(id){return idbReq("blobs","readonly",function(s){return s.get(id)})};
  function localCaps(){
    var pend=null;function changed(){if(pend)return;pend=setTimeout(function(){pend=null;subs.slice().forEach(function(f){try{f()}catch(e){console.error(e)}})},40)}
    function snapDoc(p){return {id:p.split("/").pop(),exists:Object.prototype.hasOwnProperty.call(store,p),data:function(){return clone(store[p])},metadata:{}}}
    function sub(f){subs.push(f);setTimeout(f,0);return function(){var i=subs.indexOf(f);if(i>=0)subs.splice(i,1)}}
    function doc(p){if(seg(p)%2)throw err("doc path must have even segments: "+p);
      return {id:p.split("/").pop(),path:p,get:async function(){return snapDoc(p)},
        set:async function(d){store[p]=clone(d);changed();await putKV(p,store[p])},
        update:async function(d){store[p]=Object.assign({},store[p],clone(d));changed();await putKV(p,store[p])},
        delete:async function(){delete store[p];changed();await putKV(p,undefined)},
        onSnapshot:function(n){return sub(function(){n(snapDoc(p))})}}}
    function col(p){if(seg(p)%2===0)throw err("collection path must have odd segments: "+p);
      var list=function(){return Object.keys(store).filter(function(k){return k.indexOf(p+"/")===0&&seg(k)===seg(p)+1}).map(snapDoc)};
      return {path:p,doc:function(id){return doc(p+"/"+id)},get:async function(){var d=list();return {docs:d,size:d.length,empty:!d.length}},
        onSnapshot:function(n){return sub(function(){var d=list();n({docs:d,size:d.length,empty:!d.length,docChanges:function(){return []},metadata:{}})})}}}
    return {db:{doc:doc,collection:col},
      user:{id:async function(){return "me"},profiles:async function(ids){var o={};ids.forEach(function(i){o[i]={name:"Me"}});return o}},
      assets:{upload:async function(bl){var id=hex();await putBlob(id,bl);return {id:id}}}}}

  /* ---------- Firebase account ---------- */
  var F=null,auth=null,fs=null,USER=null,CIRCLE="";
  function loadSdk(){return new Promise(function(res,rej){if(window.FB)return res(window.FB);var s=document.createElement("script");s.src="fb.js";s.onload=function(){res(window.FB)};s.onerror=rej;document.head.appendChild(s)})}
  var wrapSnap=function(s){return {id:s.id,exists:s.exists(),data:function(){return s.data()},metadata:{}}};
  var fire=function(p){p.catch(function(e){console.error("sync",e);if(e&&e.code==="permission-denied")dispatchEvent(new CustomEvent("bt-sync-error"))});return Promise.resolve()};
  /* on a new device the first answer can come from an empty local copy; wait briefly for the server so the app doesn't think the library is empty */
  function settle(isEmpty,key,deliver){var served=false,timer=null,last=null;
    return function(s){if(!served&&s.metadata.fromCache&&isEmpty(s)&&navigator.onLine){if(!timer)timer=setTimeout(function(){served=true;last=key(s);deliver(s)},6000);return}
      clearTimeout(timer);var k=key(s);if(served&&k===last)return;served=true;last=k;deliver(s)}}
  function cloudCaps(){
    var uid=USER.uid,mp=function(p){return p==="circle"?"circles/"+CIRCLE+"/members":p.indexOf("circle/")===0?"circles/"+CIRCLE+"/members/"+p.slice(7):p};
    function doc(p){if(seg(p)%2)throw err("doc path must have even segments: "+p);var r=F.doc(fs,mp(p)),me=p==="circle/"+uid;
      var fix=function(d){d=clone(d)||{};if(me){d.name=USER.displayName||"";d.photo=USER.photoURL||""}return d};
      return {id:p.split("/").pop(),path:p,get:async function(){return wrapSnap(await F.getDoc(r))},
        set:function(d){return fire(F.setDoc(r,fix(d)))},update:function(d){return fire(F.setDoc(r,fix(d),{merge:true}))},
        delete:function(){return fire(F.deleteDoc(r))},
        onSnapshot:function(n,e){return F.onSnapshot(r,{includeMetadataChanges:true},settle(function(s){return !s.exists()},function(s){return JSON.stringify([s.exists(),s.data()])},function(s){n(wrapSnap(s))}),e)}}}
    function col(p){if(seg(p)%2===0)throw err("collection path must have odd segments: "+p);var r=F.collection(fs,mp(p));
      var wrapQ=function(q){var d=q.docs.map(wrapSnap);return {docs:d,size:d.length,empty:!d.length,docChanges:function(){return []},metadata:{}}};
      return {path:p,doc:function(id){return doc(p+"/"+id)},get:async function(){return wrapQ(await F.getDocs(r))},
        onSnapshot:function(n,e){return F.onSnapshot(r,{includeMetadataChanges:true},settle(function(q){return q.empty},function(q){return q.docs.map(function(d){return d.id+":"+JSON.stringify(d.data())}).join("|")},function(q){n(wrapQ(q))}),e)}}}
    /* your uploaded covers follow you to your other devices */
    F.onSnapshot(F.collection(fs,"data/users/"+uid+"/lib/blobs"),async function(q){var got=0;
      for(var i=0;i<q.docs.length;i++){var d=q.docs[i];try{if(!(await getBlob(d.id))){var x=d.data(),bin=atob(x.d||""),a=new Uint8Array(bin.length);for(var k=0;k<bin.length;k++)a[k]=bin.charCodeAt(k);await putBlob(d.id,new Blob([a],{type:x.t||"image/jpeg"}));got++}}catch(e){}}
      if(got)document.querySelectorAll('img[src*="_blob/"]').forEach(function(im){var s=im.src;im.src="";im.src=s})},function(){});
    return {db:{doc:doc,collection:col},
      user:{id:async function(){return uid},profiles:async function(ids){var o={};await Promise.all(ids.map(async function(i){try{var s=await F.getDoc(F.doc(fs,"circles/"+CIRCLE+"/members/"+i));var d=s.exists()?s.data():{};o[i]={name:d.name||""}}catch(e){o[i]={name:""}}}));return o}},
      assets:{upload:async function(bl){if(bl.size>700000)throw {code:"too_large",message:"That picture is too big."};var id=hex();await putBlob(id,bl);
        fire(F.setDoc(F.doc(fs,"data/users/"+uid+"/lib/blobs/"+id),{d:await b64(bl),t:bl.type||"image/jpeg"}));return {id:id}}}}}
  async function setupCircle(){var uid=USER.uid,meta=F.doc(fs,"data/users/"+uid+"/meta"),cached=LS.get("bt-circle-"+uid),join=LS.get("bt-join"),m={};
    try{var s=await F.getDoc(meta);m=s.exists()?s.data():{}}catch(e){}
    CIRCLE=join||m.circle||cached||"";var fresh=!CIRCLE;if(fresh)CIRCLE=hex(8);
    LS.set("bt-circle-"+uid,CIRCLE);
    if(join||fresh||m.circle!==CIRCLE)fire(F.setDoc(meta,{circle:CIRCLE},{merge:true}));
    if(join){LS.set("bt-join",null);fire(F.setDoc(F.doc(fs,"data/users/"+uid+"/settings"),{share:true},{merge:true}));setTimeout(function(){dispatchEvent(new CustomEvent("bt-joined"))},1500)}}
  async function migrate(){var uid=USER.uid,flag="bt-migrated-"+uid;if(LS.get(flag))return;
    var mine=Object.keys(store).filter(function(k){return k.indexOf("data/users/me/")===0});
    if(!mine.length){LS.set(flag,"1");return}
    var cloudBooks;try{cloudBooks=await F.getDocsFromServer(F.collection(fs,"data/users/"+uid+"/lib/books"))}catch(e){return}
    var ops=[];
    if(cloudBooks.empty){mine.forEach(function(k){var d=store[k];if(d&&typeof d==="object")ops.push([F.doc(fs,"data/users/"+uid+"/"+k.slice(14)),clone(d)])})}
    var ids=[];try{ids=await idbReq("blobs","readonly",function(s){return s.getAllKeys()})||[]}catch(e){}
    for(var i=0;i<ids.length;i++){try{var bl=await getBlob(ids[i]);if(bl&&bl.size<700000)ops.push([F.doc(fs,"data/users/"+uid+"/lib/blobs/"+ids[i]),{d:await b64(bl),t:bl.type||"image/jpeg"}])}catch(e){}}
    try{for(var a=0;a<ops.length;a+=25){var wb=F.writeBatch(fs);ops.slice(a,a+25).forEach(function(o){wb.set(o[0],o[1])});await wb.commit()}LS.set(flag,"1");
      if(ops.length)setTimeout(function(){dispatchEvent(new CustomEvent("bt-migrated"))},1500)}catch(e){console.error("copy to account failed",e)}}
  async function startCloud(){
    try{F=await loadSdk()}catch(e){return null}
    var app=F.initializeApp(CFG);auth=F.getAuth(app);
    fs=F.initializeFirestore(app,{localCache:F.persistentLocalCache({tabManager:F.persistentMultipleTabManager()}),ignoreUndefinedProperties:true});
    if(CFG.emulator){F.connectAuthEmulator(auth,"http://localhost:9099",{disableWarnings:true});F.connectFirestoreEmulator(fs,"localhost",8085)}
    try{if(F.isSignInWithEmailLink(auth,location.href)){var em=LS.get("bt-email")||prompt("Confirm your email to finish signing in");if(em){await F.signInWithEmailLink(auth,em,location.href);LS.set("bt-email",null)}history.replaceState(null,"",location.pathname+location.hash)}}catch(e){console.error(e);setTimeout(function(){dispatchEvent(new CustomEvent("bt-auth-error",{detail:e&&e.code}))},1500)}
    try{await F.getRedirectResult(auth)}catch(e){}
    USER=await new Promise(function(res){var off=F.onAuthStateChanged(auth,function(u){off();res(u)})});
    LS.set("bt-signed",USER?"1":null);document.documentElement.classList.toggle("cloud",!!USER);
    F.onAuthStateChanged(auth,function(u){if(!!u!==!!USER||(u&&USER&&u.uid!==USER.uid)){LS.set("bt-signed",u?"1":null);location.reload()}});
    if(!USER)return null;
    await setupCircle();await migrate();
    return cloudCaps()}
  var downloads={save:async function(r){var bl=r.data instanceof Blob?r.data:new Blob([typeof r.data==="string"?r.data:JSON.stringify(r.data)],{type:/\.json$/.test(r.filename)?"application/json":"application/octet-stream"});
    var u=URL.createObjectURL(bl),a=document.createElement("a");a.href=u;a.download=r.filename;document.body.appendChild(a);a.click();a.remove();setTimeout(function(){URL.revokeObjectURL(u)},4000);return {}}};
  var capsP=openDb.then(async function(){var c=null;if(CFG){try{c=await startCloud()}catch(e){console.error(e)}}
    if(!c){if(!idb)return {downloads:downloads};c=localCaps()}c.downloads=downloads;return c});
  window.claude={use:async function(n){var c=await capsP;return c[n]||null}};

  /* what the app's screens use to sign in and invite */
  window.BTAuth={
    enabled:!!CFG,
    signedHint:function(){return !!CFG&&LS.get("bt-signed")==="1"},
    ready:capsP,
    user:function(){return USER?{name:USER.displayName||"",email:USER.email||"",photo:USER.photoURL||"",uid:USER.uid}:null},
    google:async function(){var p=new F.GoogleAuthProvider();p.setCustomParameters({prompt:"select_account"});
      try{await F.signInWithPopup(auth,p)}catch(e){if(e&&/popup-blocked|operation-not-supported|web-storage/.test(e.code||""))await F.signInWithRedirect(auth,p);else throw e}},
    emailLink:async function(email){await F.sendSignInLinkToEmail(auth,email,{url:location.origin+location.pathname,handleCodeInApp:true});LS.set("bt-email",email)},
    testSignIn:async function(email,pw){if(!CFG||!CFG.emulator)return;try{await F.createUserWithEmailAndPassword(auth,email,pw)}catch(e){await F.signInWithEmailAndPassword(auth,email,pw)}},
    signOut:async function(){LS.set("bt-signed",null);await F.signOut(auth)},
    inviteUrl:function(){return CIRCLE?location.origin+location.pathname+"?join="+CIRCLE:""}
  };

  /* offline support */
  if("serviceWorker" in navigator){var hadSW=!!navigator.serviceWorker.controller,shown=false;
    addEventListener("load",function(){navigator.serviceWorker.register("sw.js").then(function(reg){document.addEventListener("visibilitychange",function(){if(!document.hidden)reg.update().catch(function(){})});setInterval(function(){reg.update().catch(function(){})},30*60*1000)}).catch(function(){})});
    navigator.serviceWorker.addEventListener("controllerchange",function(){if(!hadSW||shown)return;shown=true;var ar=LS.get("bt-lang")==="ar",t=document.createElement("div");t.className="banner toast sharet";t.setAttribute("role","status");
      t.innerHTML='<span dir="auto">'+(ar?"نسخة جديدة من التطبيق جاهزة.":"A new version of the app is ready.")+'</span><button class="go sm" dir="auto">'+(ar?"تحديث":"Update")+'</button>';
      t.querySelector("button").onclick=function(){if(window.__flush)window.__flush();location.reload()};document.body.appendChild(t)})}
  /* "Install app" button, shown when the browser offers installation */
  var promptEv=null;
  addEventListener("beforeinstallprompt",function(e){e.preventDefault();promptEv=e;var b=document.getElementById("installBtn");if(b)b.hidden=false;else{b=document.createElement("button");b.id="installBtn";b.className="go";b.textContent=(LS.get("bt-lang")==="ar")?"ثبّت التطبيق":"Install app";b.setAttribute("dir","auto");
    b.style.cssText="position:fixed;z-index:60;right:16px;bottom:calc(84px + env(safe-area-inset-bottom));box-shadow:0 8px 24px rgba(0,0,0,.35)";
    b.onclick=function(){if(!promptEv)return;promptEv.prompt();promptEv.userChoice.finally(function(){promptEv=null;b.hidden=true})};document.body.appendChild(b)}});
  addEventListener("appinstalled",function(){var b=document.getElementById("installBtn");if(b)b.hidden=true});
})();
