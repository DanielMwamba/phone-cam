/* Shared light/dark + direction switch for index.html, concept.html and icons.html.
   One choice per browser; defaults to the OS colour scheme and the "console" direction. */
(function(){
  var root=document.documentElement, T='pc-theme', D='pc-dir', t=null, d=null;
  try{ t=localStorage.getItem(T); d=localStorage.getItem(D); }catch(e){}
  var q=new URLSearchParams(location.search); if(q.has('theme')) t=q.get('theme')==='dark'?'dark':''; if(q.has('dir')) d=q.get('dir');
  if(t===null && window.matchMedia && matchMedia('(prefers-color-scheme: dark)').matches) t='dark';
  function apply(){ if(t) root.setAttribute('data-theme',t); else root.removeAttribute('data-theme');
    root.setAttribute('data-dir',d||'console'); }
  apply();
  document.addEventListener('DOMContentLoaded',function(){
    var ts=document.getElementById('themeSel'), ds=document.getElementById('dirSel');
    if(ts){ ts.value=t||''; ts.addEventListener('change',function(){ t=ts.value; apply(); try{localStorage.setItem(T,t);}catch(e){} }); }
    if(ds){ ds.value=d||'console'; ds.addEventListener('change',function(){ d=ds.value; apply(); try{localStorage.setItem(D,d);}catch(e){} }); }
  });
})();
