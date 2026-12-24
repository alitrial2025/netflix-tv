const $=q=>document.querySelector(q), main=$('main'), modal=$('dialog'), video=$('video'), player=$('#player')
const send=m=>window.chrome.webview.postMessage(m)
const paths={
 search:'M17 17l5 5M19 10.5a8.5 8.5 0 1 1-17 0 8.5 8.5 0 0 1 17 0',
 folder:'M2 6V4h7l3 3h10v13H2V6M8 14h8m-4-4v8',
 full:'M3 9V3h6m6 0h6v6m0 6v6h-6m-6 0H3v-6',
 plus:'M4 12h16M12 4v16',check:'M3 12l6 6L21 5',close:'M5 5l14 14M5 19L19 5',
 left:'M15 4l-8 8 8 8',right:'M9 4l8 8-8 8',open:'M14 3h7v7M21 3L10 14m0-10H4v16h16v-6',
 info:'M22 12A10 10 0 1 1 2 12a10 10 0 1 1 20 0M12 11v6m0-10v.2'
}
const icon=k=>'<svg aria-hidden="true" viewBox="0 0 24 24"><path d="'+paths[k]+'"/></svg>'
function button(parent,label,fn,key,cls='',only=false){
 const b=document.createElement('button')
 b.className=cls;b.title=label;b.setAttribute('aria-label',label)
 if(key)b.innerHTML=icon(key)
 if(!only)b.append(label)
 b.onclick=fn;parent.append(b);return b
}
const nf=[80185760,26004747,880640,70079583,70131314,70143836,80057281,20557937,70305903,null,80025678,null]
const tags=['Sci-Fi','Thriller','Crime','Action','Sci-Fi','Crime','Sci-Fi','Action','Sci-Fi','Fantasy','Drama','Fantasy']
const lengths=['2h 44m','2h 19m','2h 34m','2h 32m','2h 28m','','','2h 16m','2h 49m','','','']
catalog.forEach((x,i)=>Object.assign(x,{nf:nf[i],genre:tags[i],length:lengths[i]}))
const faults=[];window.addEventListener('error',e=>faults.push([e.message,e.lineno,e.filename]))
