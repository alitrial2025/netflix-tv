const hud=$('#hud')
let sleepTimer,sceneVideo,trackUrl,keepCredits=false,nextFile,wasPlaying,subName,seekRun=0,hlsInstance=null,netRetries=0,mediaRetries=0
const stamp=t=>{t=Math.floor(Number.isFinite(t)?t:0);return (t>=3600?Math.floor(t/3600)+':':'')+String(Math.floor(t/60)%60).padStart(2,'0')+':'+String(t%60).padStart(2,'0')}
const clock=t=>new Date(t).toLocaleTimeString([],{hour:'numeric',minute:'2-digit'})
function storePosition(force=false){
 if(!playing||!Number.isFinite(video.duration)||!video.duration)return
 const at=video.currentTime,ratio=at/video.duration,ended=video.ended||ratio>.98
 if(ended)delete historyMap[playing.id]
 else if(at>0)historyMap[playing.id]={at,ratio,time:Date.now(),season:playing.season,episode:playing.episode}
 persist()
 pushCloudProgress(playing,at,video.duration,ended,force)
}
function updatePlayerLabels(){
 const ab=$('.sound b'),sb=$('.subs b')
 if(ab){
  let name='Default'
  if(hlsInstance&&hlsInstance.audioTracks?.length&&hlsInstance.audioTrack>=0){
   const t=hlsInstance.audioTracks[hlsInstance.audioTrack]
   name=(t?.name||t?.lang||'Default').replace(/^\d+\.\s*/,'')
  }
  ab.textContent=name.slice(0,14)
 }
 if(sb){
  let name='Off'
  if(hlsInstance&&hlsInstance.subtitleTracks?.length&&hlsInstance.subtitleTrack>=0){
   const t=hlsInstance.subtitleTracks[hlsInstance.subtitleTrack]
   name=t?.name||t?.lang||'On'
  }else{
   const showing=Array.from(video.textTracks||[]).find(t=>t.mode==='showing')
   if(showing)name=showing.label||showing.language||'On'
  }
  sb.textContent=name.slice(0,14)
 }
}
function applySubtitleChoice(hlsIdx,textTrack){
 Array.from(video.textTracks||[]).forEach(t=>{t.mode=textTrack&&t===textTrack?'showing':'disabled'})
 if(hlsInstance){
  hlsInstance.subtitleTrack=typeof hlsIdx==='number'?hlsIdx:-1
  hlsInstance.subtitleDisplay=typeof hlsIdx==='number'&&hlsIdx>=0
 }
 updatePlayerLabels()
}
function destroyHls(){
 if(hlsInstance){try{hlsInstance.destroy()}catch(_){}hlsInstance=null}
 netRetries=mediaRetries=0
}
function cleanTracks(){
 if(trackUrl)URL.revokeObjectURL(trackUrl)
 trackUrl=null;video.replaceChildren();subName=''
}
function releaseScenes(){
 seekRun++
 if(sceneVideo){sceneVideo.removeAttribute('src');sceneVideo.load();sceneVideo=null}
}
function buildPlayerHud(x){
 hud.innerHTML='<div class="playerbg"></div><div class="pTop"></div><div class="pTitle" data-logo-key="'+esc(logoKey(x))+'"></div><div class="pEp"></div><div class="end"></div><div class="elapsed"></div><div class="total"></div><input id="timeline" aria-label="Seek" type="range" min="0" step=".1" max="1" value="0"><div class="transport"></div><div class="popup"></div><div class="status">Loading…</div>'
 const top=$('.pTop')
 const leftG=el(top,'div','pTopLeft')
 button(leftG,'Back',stopPlayer,'left','pIconBtn',true)
 el(leftG,'span','pBrand',brand)
 const rightG=el(top,'div','pTopRight')
 button(rightG,'Information',playerInfo,'info','pIconBtn',true)
 button(rightG,'Watch Together',()=>openViewingModal(x),'people','pPartyBtn')
 el(rightG,'span','pDivider')
 el(rightG,'span','clock')
 button(rightG,'Full screen',()=>send('fullscreen'),'full','pIconBtn',true)
 $('.pTitle').innerHTML=logoMarkup(x)
 $('.pEp').textContent=x.type==='tv'?x.title.replace(/^.*?(S\d+E\d+.*)$/i,'$1'):''
 if(!x.cloud){
  const sc=button(hud,'Scenes',scenes,'up','scenesBtn')
  sc.innerHTML=icon('up')+'<span>Scenes</span>'
 }
 const c=$('.transport')
 const audioBtn=button(c,'Audio',()=>options(false),'graphicEq','sound pValBtn')
 audioBtn.innerHTML=icon('graphicEq')+'<span class="pMeta"><small>Audio</small><b>Default</b></span>'
 const rew=button(c,'−10',()=>seek(-10),'replay10','rew pIconBtn tenBtn',true);rew.innerHTML=icon('replay10')+'<span class="tenNum">10</span>'
 button(c,'Play',togglePlay,'play','toggle',true)
 const fwd=button(c,'+10',()=>seek(10),'forward10','fwd pIconBtn tenBtn',true);fwd.innerHTML=icon('forward10')+'<span class="tenNum">10</span>'
 const subBtn=button(c,'Subtitles',()=>options(true),'cc','subs pValBtn')
 subBtn.innerHTML=icon('cc')+'<span class="pMeta"><small>Subtitles</small><b>Off</b></span>'
 if(nextFile){
  const nxt=button(c,'Up next',()=>play(nextFile),'skipNext','upnext pValBtn')
  nxt.innerHTML=icon('skipNext')+'<span class="pMeta"><small>Up next</small><b>'+esc(nextFile.title.slice(0,14))+'</b></span>'
 }
 const marker=read(owner+':'+profile.id+':intro:'+seriesKey(x),0)
 if(marker>0)button(hud,'Skip intro',()=>{video.currentTime=marker;wake()},'right','skipIntro pill active').hidden=true
 const line=$('#timeline')
 line.oninput=()=>{video.currentTime=Number(line.value);wake()}
}
function openPlayerShell(x){
 if(playing)storePosition(true)
 clearTimeout(rotate);releaseScenes();cleanTracks();destroyHls();playing=x;keepCredits=false;nextFile=null
 stage.inert=true;player.hidden=false;video.onerror=null;video.pause();video.removeAttribute('src');video.load()
 buildPlayerHud(x)
 wake()
}
function play(x){
 if(playing&&playing.url!==x.url&&playing.id!==x.id)storePosition(true)
 clearTimeout(rotate);releaseScenes();cleanTracks();destroyHls();playing=x;keepCredits=false
 const eps=episodes(x),index=eps.indexOf(x);nextFile=index<0?null:eps[index+1]
 stage.inert=true;player.hidden=false;video.onerror=null;video.pause()
 const isHls=/\.m3u8(\?|$)/i.test(x.url||'')
 if(isHls&&window.Hls&&Hls.isSupported()){
  const hls=hlsInstance=new Hls({enableWorker:false,lowLatencyMode:false,backBufferLength:60,renderTextTracksNatively:true})
  hls.on(Hls.Events.MANIFEST_PARSED,()=>{
   if(playing!==x)return
   if(historyMap[x.id]&&Number.isFinite(video.duration))video.currentTime=clamp(historyMap[x.id].at,0,video.duration)
   // Default to English subtitles when available on the stream (matches TV).
   const subs=hls.subtitleTracks||[]
   if(subs.length){
    const en=subs.findIndex(t=>/^en/i.test(t.lang||'')||/english/i.test(t.name||''))
    if(en>=0){hls.subtitleTrack=en;hls.subtitleDisplay=true}
   }
   updatePlayerLabels()
   $('.status').textContent='';video.play().catch(()=>{if(playing)$('.status').textContent='Select Play to start.'});tick()
  })
  hls.on(Hls.Events.AUDIO_TRACKS_UPDATED,updatePlayerLabels)
  hls.on(Hls.Events.AUDIO_TRACK_SWITCHED,updatePlayerLabels)
  hls.on(Hls.Events.SUBTITLE_TRACKS_UPDATED,()=>{
   if(playing!==x)return
   const subs=hls.subtitleTracks||[]
   if(hls.subtitleTrack<0&&subs.length){
    const en=subs.findIndex(t=>/^en/i.test(t.lang||'')||/english/i.test(t.name||''))
    if(en>=0){hls.subtitleTrack=en;hls.subtitleDisplay=true}
   }
   updatePlayerLabels()
  })
  hls.on(Hls.Events.SUBTITLE_TRACK_SWITCH,updatePlayerLabels)
  hls.on(Hls.Events.ERROR,(_,data)=>{
   if(!data||!data.fatal||playing!==x)return
   if(data.type===Hls.ErrorTypes.NETWORK_ERROR&&netRetries<2){netRetries++;$('.status').textContent='Reconnecting…';hls.startLoad()}
   else if(data.type===Hls.ErrorTypes.MEDIA_ERROR&&mediaRetries<2){mediaRetries++;$('.status').textContent='Recovering playback…';hls.recoverMediaError()}
   else{$('.status').textContent='Stream interrupted. Go back and retry.';wake()}
  })
  hls.loadSource(x.url)
  hls.attachMedia(video)
 }else{
  video.src=x.url
 }
 buildPlayerHud(x)
 video.onloadedmetadata=()=>{
 if(!playing)return
 if(historyMap[x.id]&&Number.isFinite(video.duration))video.currentTime=clamp(historyMap[x.id].at,0,video.duration)
 $('.status').textContent='';video.play().catch(()=>{if(playing)$('.status').textContent='Select Play to start.'});tick()
 }
 video.onerror=()=>{if(playing){$('.status').textContent='Cannot play this file. Check its location or try H.264 MP4 or WebM.';wake()}}
 video.onplaying=()=>{$('.status').textContent='';wake()}
 video.onwaiting=()=>{if(playing)$('.status').textContent='Loading…'}
 video.onpause=video.onplay=()=>{if(playing){const b=$('.toggle');b.innerHTML=icon(video.paused?'play':'pause');b.title=video.paused?'Play':'Pause';b.setAttribute('aria-label',b.title);wake()}}
 video.ontimeupdate=()=>{if(playing){storePosition();tick()}}
 video.onended=()=>{storePosition();if(nextFile&&profile.auto&&!keepCredits)play(nextFile);else wake()}
 wake()
}
function tick(){
 const currentTime=video.currentTime,duration=video.duration||0,remain=duration-currentTime
 const skip=$('.skipIntro')
 if(skip){
 const end=read(owner+':'+profile.id+':intro:'+seriesKey(playing),0)
 skip.hidden=!(currentTime<end&&end<duration)
 }
 $('.elapsed').textContent=stamp(currentTime);$('.total').textContent=stamp(duration)
 const line=$('#timeline')
 if(line){
  const pct=Number.isFinite(duration)&&duration>0?clamp(currentTime/duration*100,0,100):0
  line.max=duration||1;line.value=currentTime
  line.style.setProperty('--pct',pct.toFixed(2)+'%')
 }
 $('.clock').textContent=clock(Date.now());$('.end').textContent=duration&&Number.isFinite(duration)?'Ends at '+clock(Date.now()+remain/video.playbackRate*1000):''
 if(nextFile&&duration>15&&remain<=10&&!keepCredits&&profile.auto){
 hud.classList.remove('quiet')
 if(!$('.countdown')){
 const box=el(hud,'div','countdown')
 button(box,'Watch credits',()=>{keepCredits=true;box.remove();wake()},null,'pill')
 button(box,'Next episode',()=>play(nextFile),'play','pill active')
 }
 $('.countdown button:last-child').textContent='Next episode · '+Math.ceil(remain)
 }else $('.countdown')?.remove()
}
function wake(){
 clearTimeout(sleepTimer);hud.classList.remove('quiet')
 sleepTimer=setTimeout(()=>{if(playing&&!video.paused&&!$('.popup').children.length&&!$('.countdown')){hud.classList.add('quiet');document.activeElement.blur()}},3200)
}
function togglePlay(){if(video.paused)video.play().catch(()=>{});else video.pause();wake()}
function seek(seconds){if(Number.isFinite(video.duration))video.currentTime=clamp(video.currentTime+seconds,0,video.duration);wake()}
function stopPlayer(){
 if(!playing)return
 if(typeof playSeq==='number')playSeq++
 const wasCloud=!!playing.cloud
 storePosition(true);playing=null;video.pause();video.onerror=null;releaseScenes();cleanTracks();destroyHls()
 video.removeAttribute('src');video.load();player.hidden=true;stage.inert=false;hud.replaceChildren();clearTimeout(sleepTimer)
 if(wasCloud)stopLeaseHeartbeat(true)
 render()
}
function dismiss(){
 releaseScenes();$('.popup').replaceChildren()
 if(wasPlaying){video.play().catch(()=>{});wasPlaying=false}
 wake()
}
function playerInfo(){
 const x=playing,popup=$('.popup');popup.replaceChildren()
 const panel=el(popup,'div','settings','<h2>'+esc(x.title)+'</h2><p>'+video.videoWidth+' × '+video.videoHeight+' · '+stamp(video.duration)+'</p>')
 button(panel,'Done',dismiss,'check','pill').focus()
 button(panel,'Start over',()=>{video.currentTime=0;dismiss()},'left','pill')
 for(const n of [1,-1])button(panel,n===1?'Like':'Dislike',()=>{const next=ratings[x.id]===n?0:n;ratings[x.id]=next;persist();pushCloudRating(x,next);playerInfo()},null,'pill'+(ratings[x.id]===n?' active':''))
 if(x.type==='tv'){
 const k=owner+':'+profile.id+':intro:'+seriesKey(x)
 el(panel,'p','','Set the intro end for this series at the current position. The skip button appears on future plays.')
 button(panel,'Set intro end · '+stamp(video.currentTime),()=>{save(k,video.currentTime);dismiss()},null,'pill')
 if(read(k,0))button(panel,'Clear intro',()=>{localStorage.removeItem(k);dismiss()},null,'pill')
 }
}
function options(sub){
 const popup=$('.popup');popup.replaceChildren()
 const box=el(popup,'div','settings','<h2>'+(sub?'Subtitles':'Audio & speed')+'</h2>')
 button(box,'Done',dismiss,'check','pill').focus()
 if(sub){
 const tracks=Array.from(video.textTracks).filter(t=>!(hlsInstance&&hlsInstance.subtitleTracks?.some(hs=>hs.name===t.label||hs.lang===t.language)))
 const hlsOff=!hlsInstance||hlsInstance.subtitleTrack<0
 const noneActive=hlsOff&&!tracks.some(t=>t.mode==='showing')
 button(box,'Off',()=>{applySubtitleChoice(-1,null);dismiss()},null,'pill'+(noneActive?' active':''))
 if(hlsInstance&&hlsInstance.subtitleTracks?.length)hlsInstance.subtitleTracks.forEach((t,i)=>button(box,t.name||t.lang||'Stream CC '+(i+1),()=>{applySubtitleChoice(i,null);dismiss()},null,'pill'+(hlsInstance.subtitleTrack===i?' active':'')))
 tracks.forEach(t=>button(box,t.label||t.language||'Captions',()=>{applySubtitleChoice(-1,t);dismiss()},null,'pill'+(t.mode==='showing'?' active':'')))
 button(box,'Load SRT or VTT',()=>send('subtitles'),'folder','pill')
 }else{
 if(hlsInstance&&hlsInstance.audioTracks?.length)hlsInstance.audioTracks.forEach((t,i)=>button(box,t.name||t.lang||'Track '+(i+1),()=>{hlsInstance.audioTrack=i;updatePlayerLabels();dismiss()},null,'pill'+(hlsInstance.audioTrack===i?' active':'')))
 const tracks=Array.from(video.audioTracks||[])
 tracks.forEach((t,i)=>button(box,t.label||t.language||'Track '+(i+1),()=>{tracks.forEach(y=>y.enabled=y===t);updatePlayerLabels();dismiss()},null,'pill'+(t.enabled?' active':'')))
 el(box,'p','','Volume')
 const vol=el(box,'input','');vol.type='range';vol.min=0;vol.max=1;vol.step=.01;vol.value=video.muted?0:video.volume
 vol.oninput=()=>{video.muted=false;video.volume=Number(vol.value)}
 button(box,video.muted?'Unmute':'Mute',()=>{video.muted=!video.muted;options(false)},'audio','pill')
 el(box,'p','','Playback speed')
 for(const v of [.5,.75,1,1.25,1.5,2])button(box,v+'×',()=>{video.playbackRate=v;dismiss()},null,'pill'+(v===video.playbackRate?' active':''))
 }
}
function subtitles(text,name){
 if(!playing)return
 cleanTracks()
 const vtt=text.trim().startsWith('WEBVTT')?text:'WEBVTT\n\n'+text.replace(/(\d\d:\d\d:\d\d),(\d{3})/g,'$1.$2')
 trackUrl=URL.createObjectURL(new Blob([vtt],{type:'text/vtt'}))
 const node=el(video,'track','');node.kind='subtitles';node.label=name;node.default=true;node.src=trackUrl;node.track.mode='showing'
 node.onerror=()=>{if(playing)$('.status').textContent='Unable to read these subtitles.'}
 updatePlayerLabels()
 dismiss()
}
function scenes(){
 if(!Number.isFinite(video.duration))return
 wasPlaying=!video.paused;video.pause()
 const popup=$('.popup');popup.replaceChildren()
 const box=el(popup,'div','sceneBox','<h2>Scenes</h2>'),strip=el(box,'div','strip')
 button(box,'Back',dismiss,'left','pill')
 const sample=sceneVideo=document.createElement('video'),seq=++seekRun
 sample.muted=true;sample.preload='auto';sample.src=playing.url
 let i=0
 const buttons=Array.from({length:12},(_,n)=>{
 const target=n*video.duration/12,b=button(strip,stamp(target),()=>{video.currentTime=target;wasPlaying=true;dismiss()},null,'card',true)
 const canvas=el(b,'canvas','');canvas.width=320;canvas.height=180;el(b,'span','',stamp(target))
 return b
 })
 buttons[clamp(Math.floor(video.currentTime/video.duration*12),0,11)].focus()
 sample.onloadedmetadata=()=>{if(seq===seekRun)sample.currentTime=.01}
 sample.onseeked=()=>{
 if(seq!==seekRun||i>=12)return
 const ctx=buttons[i].firstChild.getContext('2d');ctx.drawImage(sample,0,0,320,180)
 if(++i<12)sample.currentTime=i*video.duration/12
 }
}
player.onmousemove=wake;video.onclick=togglePlay;video.ondblclick=()=>send('fullscreen')
window.addEventListener('pagehide',storePosition)

