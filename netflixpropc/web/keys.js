let scale=1, idle, drag, wheelTime=0
function resize(){scale=Math.min(innerWidth/960,innerHeight/540);document.documentElement.style.setProperty('--scale',scale)}
resize();window.onresize=resize
function activity(){
 clearTimeout(idle)
 if(page==='Home'&&!playing&&!layer.children.length)idle=setTimeout(()=>{if(document.hasFocus()&&page==='Home'&&!playing&&!layer.children.length)go('Ambient')},300000)
}
window.onmousemove=activity
window.onpointerdown=e=>{activity();if(page==='Ambient'){back();return}if(page==='Home'&&!playing&&!layer.children.length)drag=[e.clientX,e.clientY]}
window.onpointerup=e=>{
 if(!drag)return
 const dx=e.clientX-drag[0],dy=e.clientY-drag[1];drag=null
 if(Math.max(Math.abs(dx),Math.abs(dy))<55||!current)return
 if(Math.abs(dx)>Math.abs(dy))turn(-Math.sign(dx));else shiftRow(-Math.sign(dy))
 window.addEventListener('click',e=>{e.preventDefault();e.stopImmediatePropagation()},{once:true,capture:true,signal:AbortSignal.timeout(120)})
}
window.onwheel=e=>{
 if(page!=='Home'||playing||layer.children.length||!current||Date.now()-wheelTime<175)return
 wheelTime=Date.now();if(e.shiftKey||Math.abs(e.deltaX)>Math.abs(e.deltaY))turn(Math.sign(e.deltaX||e.deltaY));else shiftRow(Math.sign(e.deltaY))
}
function move(k){
 const root=playing?($('.popup').children.length?$('.popup'):hud):layer.children.length?layer:main
 const choices=Array.from(root.querySelectorAll('button,input')).filter(x=>x.offsetWidth&&!x.disabled)
 const target=document.activeElement
 if(!choices.includes(target)){(root.querySelector('.chosen')||choices[0])?.focus();return}
 const center=b=>{const rect=b.getBoundingClientRect();return [rect.x+rect.width/2,rect.y+rect.height/2]}
 const axis=+(k==='ArrowDown'||k==='ArrowUp'),sign=k==='ArrowDown'||k==='ArrowRight'?1:-1
 const a=center(target);let best,min=Infinity
 for(const b of choices){
 const point=center(b),d=sign*(point[axis]-a[axis]),cross=Math.abs(point[1-axis]-a[1-axis])
 if(d<3)continue
 if(d+cross*2<min){min=d+cross*2;best=b}
 }
 best?.focus()
}
window.onkeydown=e=>{
 activity()
 const k=e.key,t=document.activeElement,h=k==='ArrowLeft'?-1:k==='ArrowRight'?1:0,v=k==='ArrowUp'?-1:k==='ArrowDown'?1:0
 if(k==='F11'){e.preventDefault();send('fullscreen');return}
 if(page==='Ambient'){e.preventDefault();back();return}
 if(playing){
 if(k==='Escape'){e.preventDefault();if($('.popup').children.length)dismiss();else stopPlayer();return}
 if(k===' '||k==='MediaPlayPause'){e.preventDefault();togglePlay();return}
 if(k==='Enter'&&hud.classList.contains('quiet')){e.preventDefault();wake();return}
 wake()
 if($('.popup').children.length){if((v||h)&&t.tagName!=='INPUT'){e.preventDefault();move(k)}return}
 if(h&&(!t.closest('.transport')||t===$('#timeline'))){e.preventDefault();seek(h*10);return}
 if(v||h){e.preventDefault();move(k);return}
 if(k==='Enter'&&t.tagName!=='BUTTON'){e.preventDefault();togglePlay()}
 if(k.toLowerCase()==='m')video.muted=!video.muted
 if(k.toLowerCase()==='c')options(true)
 return
 }
 if(k==='Escape'||k==='Backspace'&&t.tagName!=='INPUT'){e.preventDefault();back();return}
 if(layer.children.length){if(v||h){e.preventDefault();move(k)}return}
 if(e.ctrlKey&&['f','o'].includes(k.toLowerCase())){e.preventDefault();if(k.toLowerCase()==='o')send('files');else{query='';go('Search')}return}
 if(page==='Home'&&current){
 if(k==='Tab')return
 if(k==='Enter'&&t.tagName==='BUTTON'&&t.matches(':focus-visible'))return
 if(v||h||k==='Enter'||k===' '){
 e.preventDefault()
 if(h){if(!level)return turn(h);if(level===1)action=mod(action+h,3);else head=mod(head+h,6)}
 else if(v){if(!level)return shiftRow(v);level=v<0?2:0}
 else{if(!level)return enterActions();if(level===1)return activate();return activateHead()}
 render()
 }
 return
 }
 if(page==='Profiles'&&v){e.preventDefault();profileIndex=mod(profileIndex+v,profiles.length+1);render();return}
 if(page==='Profiles'&&k==='Enter'&&t.tagName!=='BUTTON'){e.preventDefault();chooseProfile();return}
 if(page==='Explore'){
 if(h||v){e.preventDefault();focusId=mod(focusId+h+3*v,all().length);render();return}
 if(k==='Enter'&&t.tagName!=='BUTTON'){$('.chosen')?.click();return}
 }
 if((v||h)&&!(h&&t.tagName==='INPUT')){e.preventDefault();move(k)}
}
window.chrome.webview.addEventListener('message',({data})=>{
 if(Array.isArray(data)){
 for(const f of data)if(!files.some(x=>x.url===f.url))files.unshift({...f,id:crypto.randomUUID(),type:/s\d+e\d+/i.test(f.title)?'tv':'local'})
 persist();select('Local Files')
 }else if(data.type==='subtitle')subtitles(data.text,data.name)
 else if(data.type==='rpc')handleRpcReply(data)
 else if(data.type==='auth'&&page==='Auth'){
 if(data.uid){owner='user:'+data.uid;loadProfiles();profileIndex=0;stack=[];go('Profiles',false);syncAccountAfterLogin()}
 else{render();toast(data.error)}
 }else if(data.type==='trending'){
 extra=data.items.filter(x=>x.backdrop_path&&x.poster_path&&[x.backdrop_path,x.poster_path].every(p=>/^\/[\w.-]+$/.test(p))&&['tv','movie'].includes(x.media_type)&&!movies.includes(x.id)).map(x=>({id:x.media_type+x.id,tm:x.id,title:x.title||x.name,poster:x.poster_path,backdrop:x.backdrop_path,type:x.media_type,year:(x.release_date||x.first_air_date||'').slice(0,4),overview:x.overview,remote:true}))
 save('extra',extra);if(page==='Home'&&!playing)render()
 }else if(data.error)toast(data.error)
})
loadProfiles();extra=read('extra',[]);go('Splash',false);loadCatalog();activity()


