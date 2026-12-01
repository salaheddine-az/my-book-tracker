/* On-device stand-in for the claude.ai runtime, used by the installable web app.
   Library data and uploaded covers live in this browser's IndexedDB. */
(function(){
  var DBN="book-tracker",store={},idb=null,subs=[];
  var openDb=new Promise(function(res){
    try{var r=indexedDB.open(DBN,1);
      r.onupgradeneeded=function(){var d=r.result;if(!d.objectStoreNames.contains("kv"))d.createObjectStore("kv");if(!d.objectStoreNames.contains("blobs"))d.createObjectStore("blobs")};
      r.onsuccess=function(){idb=r.result;var t=idb.transaction("kv").objectStore("kv"),q=t.openCursor();
        q.onsuccess=function(){var c=q.result;if(c){store[c.key]=c.value;c.continue()}else res()};q.onerror=function(){res()}};
      r.onerror=function(){res()}}catch(e){res()}});
  try{navigator.storage&&navigator.storage.persist&&navigator.storage.persist()}catch(e){}
  function put(k,v){if(!idb)return Promise.resolve();return new Promise(function(res,rej){var t=idb.transaction("kv","readwrite");v===undefined?t.objectStore("kv").delete(k):t.objectStore("kv").put(v,k);t.oncomplete=res;t.onerror=function(){rej({code:"error",message:"Couldn't save on this device"})}})}
  var seg=function(p){return p.split("/").length};
  var clone=function(d){return d===undefined?undefined:JSON.parse(JSON.stringify(d))};
  function changed(){setTimeout(function(){subs.slice().forEach(function(f){try{f()}catch(e){console.error(e)}})},0)}
  function snapDoc(path){return {id:path.split("/").pop(),exists:Object.prototype.hasOwnProperty.call(store,path),data:function(){return clone(store[path])},metadata:{}}}
  function err(m){return {code:"invalid_argument",message:m}}
  function sub(f){subs.push(f);setTimeout(f,0);return function(){var i=subs.indexOf(f);if(i>=0)subs.splice(i,1)}}
  function doc(path){if(seg(path)%2)throw err("doc path must have even segments: "+path);
    return {id:path.split("/").pop(),path:path,
      get:async function(){return snapDoc(path)},
      set:async function(d){store[path]=clone(d);changed();await put(path,store[path])},
      update:async function(d){store[path]=Object.assign({},store[path],clone(d));changed();await put(path,store[path])},
      delete:async function(){delete store[path];changed();await put(path,undefined)},
      onSnapshot:function(n){return sub(function(){n(snapDoc(path))})}}}
  function col(path){if(seg(path)%2===0)throw err("collection path must have odd segments: "+path);
    var list=function(){return Object.keys(store).filter(function(k){return k.indexOf(path+"/")===0&&seg(k)===seg(path)+1}).map(snapDoc)};
    return {path:path,doc:function(id){return doc(path+"/"+id)},
      get:async function(){var d=list();return {docs:d,size:d.length,empty:!d.length}},
      onSnapshot:function(n){return sub(function(){var d=list();n({docs:d,size:d.length,empty:!d.length,docChanges:function(){return []},metadata:{}})})}}}
  var hex=function(){var a=new Uint8Array(16);crypto.getRandomValues(a);return Array.from(a,function(x){return x.toString(16).padStart(2,"0")}).join("")};
  var assets={upload:async function(blob){var id=hex();if(!idb)throw {code:"unavailable"};
    await new Promise(function(res,rej){var t=idb.transaction("blobs","readwrite");t.objectStore("blobs").put(blob,id);t.oncomplete=res;t.onerror=rej});return {id:id}}};
  var downloads={save:async function(r){var bl=r.data instanceof Blob?r.data:new Blob([typeof r.data==="string"?r.data:JSON.stringify(r.data)],{type:/\.json$/.test(r.filename)?"application/json":"application/octet-stream"});
    var u=URL.createObjectURL(bl),a=document.createElement("a");a.href=u;a.download=r.filename;document.body.appendChild(a);a.click();a.remove();setTimeout(function(){URL.revokeObjectURL(u)},4000);return {}}};
  var user={id:async function(){return "me"},profiles:async function(ids){var o={};ids.forEach(function(i){o[i]={name:"Me"}});return o}};
  var caps={db:{doc:doc,collection:col},user:user,assets:assets,downloads:downloads};
  window.claude={use:async function(n){await openDb;return idb||n!=="db"?caps[n]||null:null}};
  /* offline support */
  if("serviceWorker" in navigator)addEventListener("load",function(){navigator.serviceWorker.register("sw.js").catch(function(){})});
  /* "Install app" button, shown when the browser offers installation */
  var promptEv=null;
  addEventListener("beforeinstallprompt",function(e){e.preventDefault();promptEv=e;var b=document.getElementById("installBtn");if(b)b.hidden=false;else{b=document.createElement("button");b.id="installBtn";b.className="go";b.textContent=(localStorage.getItem("bt-lang")==="ar")?"ثبّت التطبيق":"Install app";b.setAttribute("dir","auto");
    b.style.cssText="position:fixed;z-index:60;right:16px;bottom:calc(84px + env(safe-area-inset-bottom));box-shadow:0 8px 24px rgba(0,0,0,.35)";
    b.onclick=function(){if(!promptEv)return;promptEv.prompt();promptEv.userChoice.finally(function(){promptEv=null;b.hidden=true})};document.body.appendChild(b)}});
  addEventListener("appinstalled",function(){var b=document.getElementById("installBtn");if(b)b.hidden=true});
})();
