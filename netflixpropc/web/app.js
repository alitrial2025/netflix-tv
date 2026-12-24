const layer=$('#layer'),stage=$('#stage'), $$=q=>Array.from(document.querySelectorAll(q))
const read=(key,initial)=>JSON.parse(localStorage.getItem(key)||'null')??initial
const save=(key,data)=>localStorage.setItem(key,JSON.stringify(data))
const esc=s=>String(s??'').replace(/[&<>"']/g,c=>'&#'+c.charCodeAt(0)+';')
const mod=(i,n)=>((i%n)+n)%n, clamp=(v,l,h)=>Math.min(h,Math.max(l,v))
const el=(p,tag,cls,html='')=>{const n=document.createElement(tag);n.className=cls;n.innerHTML=html;p.append(n);return n}
Object.assign(paths,{
 grid:'M3 3h7v7H3zM14 3h7v7h-7zM3 14h7v7H3zM14 14h7v7h-7z',
 share:'M8 11l8-5M8 13l8 5M8 12a3 3 0 1 1-6 0 3 3 0 1 1 6 0M22 5a3 3 0 1 1-6 0 3 3 0 1 1 6 0M22 19a3 3 0 1 1-6 0 3 3 0 1 1 6 0',
 mark:'M5 3h14v18l-7-5-7 5z',
 down:'M6 9l6 6 6-6',
 up:'M6 15l6-6 6 6',
 sort:'M7 8l5-5 5 5M7 16l5 5 5-5',
 play:'M6 3v18l14-9z',
 pause:'M7 4h4v16H7zM13 4h4v16h-4z',
 home:'M2 11l10-9 10 9M5 10v11h14V10',
 tv:'M2 5h20v13H2zM9 21h6',
 film:'M2 5h20v15H2zM2 10h20M6 5l3 5m4-5 3 5',
 audio:'M3 10v4m5-9v14m5-17v20m5-16v12m4-8v4',
 graphicEq:'M7 18v-2M11 22V2M3 14v-4M15 18V6M19 14v-4',
 people:'M16 11a4 4 0 1 0-8 0 4 4 0 0 0 8 0M3 20c0-3.3 4-5 9-5s9 1.7 9 5M19 8a3 3 0 0 1 0 6M22 18c0-2-1.5-3.2-3.5-3.7',
 replay10:'M12 5V2L7.5 5.5 12 9V6.8a6.2 6.2 0 1 1-6.2 6.2',
 forward10:'M12 5V2l4.5 3.5L12 9V6.8a6.2 6.2 0 1 0 6.2 6.2',
 skipNext:'M6 5l9 7-9 7V5zm11 0h2v14h-2z',
 heart:'M12 21s-7-4.5-9-9.2C1.6 8.3 3.8 5 7.4 5c2 0 3.5 1.1 4.6 2.5C13.1 6.1 14.6 5 16.6 5 20.2 5 22.4 8.3 21 11.8 19 16.5 12 21 12 21z',
 mail:'M4 5h16a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2zm18 2l-10 6L2 7',
 edit:'M12 20h9M16.5 3.5a2.1 2.1 0 0 1 3 3L7 19l-4 1 1-4z',
 lock:'M5 11h14v10H5zM8 11V7a4 4 0 0 1 8 0v4',
 cc:'M2 4h20v16H2zM10 10a3 3 0 1 0 0 4m9-4a3 3 0 1 0 0 4'
})
const brand='<b class="brand"><img src="art/npro.svg" alt="N">PRO</b>'
const avatars=['alex','sam','kids','new'], avatar=p=>p?.avatarUrl&&/^https:\/\/[\w.-]+\.nflxso\.net\//.test(p.avatarUrl)?p.avatarUrl:('art/avatar-'+(p?.avatar||'alex')+'.jpg')
const movies=[335984,550,680,155,27205,1396,66732,603,157336,1399,65494,94997]
catalog.forEach((x,i)=>{x.tm=movies[i];x.accent=['#ffa91c','#995785','#bb6341','#426b98','#4a89b8','#c89732','#ac252c','#397656','#7491b3','#547486','#7564a4','#984931'][i]})
const family=['Bluey','Bluey Minisodes','Trolls World Tour','Trolls Band Together'].map((title,i)=>({title,id:'kid'+i,type:i<2?'tv':'movie',genre:'Family',year:[2018,2024,2020,2023][i],kid:true,backdrop_file:['tv_82728','tv_256953','movie_446893','movie_901362'][i]+'.png',accent:'#446fc1'}))
let owner='guest',profiles,profile,files,saved,historyMap,ratings,reminders=[],extra=[],row=0,col=0,level=0,head=2,action=0,section='Home',page='Home',stack=[],shelves=[],current,playing=null,rotate,notice,slot={},filter='All titles',query='',topic='',item,focusId=0
const profileKey=()=>owner+':profiles'
function loadProfiles(){
 profiles=read(profileKey(),[{id:'main',name:'Alex',avatar:'alex',genres:[],auto:true}])
 selectProfile(profiles.find(p=>p.id===read(owner+':active','main'))||profiles[0])
}
function selectProfile(p){
 profile=p;save(owner+':active',p.id);save(profileKey(),profiles)
 const data=read(owner+':'+p.id,owner==='guest'&&p.id==='main'?{files:read('files',[]),saved:read('saved',[]),historyMap:read('progress',{})}:{})
 files=data.files||[];saved=data.saved||[];historyMap=data.historyMap||{};ratings=data.ratings||{};reminders=data.reminders||[]
 section='Home';row=col=level=0;slot={};query='';filter='All titles';stack=[]
 if(typeof pullProfileCloudState==='function')pullProfileCloudState()
}
function persist(){save(owner+':'+profile.id,{files,saved,historyMap,ratings,reminders})}
function toggleReminder(x){
 const on=!reminders.includes(x.id)
 reminders=on?[x.id,...reminders]:reminders.filter(id=>id!==x.id)
 persist();toast(on?'We will remind you when it releases':'Reminder removed')
}
function uniqueById(list){
 const seen=new Set();return list.filter(x=>{if(!x||seen.has(x.id))return false;seen.add(x.id);return true})
}
const all=()=>uniqueById([...files,...(profile.kid?family:[...catalog,...extra,...(typeof cloudWatchItems!=='undefined'?cloudWatchItems:[]),...tmdbResults.filter(r=>!catalog.some(c=>c.tm===r.tm)&&!extra.some(e=>e.id===r.id))])]),find=id=>all().find(x=>x.id===id)
const art=(x,poster=false)=>x.url?'':x.remote?'https://image.tmdb.org/t/p/'+(poster?'w342':'w1280')+(poster?x.poster:x.backdrop):'art/'+(poster&&x.poster_file||x.backdrop_file)
const meta=x=>[x.year,x.genre|| (x.type==='tv'?'Series':x.url?'Local video':'Film'),x.length,typeof isComingSoon==='function'&&isComingSoon(x)?('Releases '+releaseBadge(x)):''].filter(Boolean).join('  ·  ')
function word(x){return x.id===catalog[0].id?'<div class="blade">BLADE RUNNER<small>2049</small></div>':esc(x.title)}
function toast(msg){const t=$('#toast');t.hidden=false;t.textContent=msg;clearTimeout(notice);notice=setTimeout(()=>t.hidden=true,3400)}
function toggle(x){const adding=!saved.includes(x.id);saved=adding?[x.id,...saved]:saved.filter(id=>id!==x.id);persist();pushCloudList(x,adding);toast(adding?'Added to My List':'Removed from My List')}
function select(s){section=s;row=col=level=0;slot={};stack=[];go('Home',false)}
function go(name,push=true){
 if(push&&page!==name)stack.push({page,item,topic,focusId})
 page=name;layer.replaceChildren();clearTimeout(rotate);render()
}
function back(){
 if(layer.childElementCount){layer.replaceChildren();return}
 if(!player.hidden){stopPlayer();return}
 if(stack.length){const state=stack.pop();item=state.item;topic=state.topic;focusId=state.focusId;go(state.page,false);return}
 if(level||row){if(level)level=0;else row=0;render();return}
 if(section!=='Home'||page!=='Home')select('Home');else send('exit')
}
function render(){
 clearTimeout(rotate);main.className=page.toLowerCase();main.replaceChildren()
 if(page==='Home')home()
 else pages[page]()
}
function rows(){
 const titles=profile.kid?family:[...catalog,...extra],list=saved.map(find).filter(Boolean)
 const watching=all().filter(x=>historyMap[x.id]&&historyMap[x.id].at>0).sort((a,b)=>(historyMap[b.id].time||0)-(historyMap[a.id].time||0))
 const set=section==='My Netflix'?[['Continue Watching',watching],['My List',list],['Local Files',files],['Liked',all().filter(x=>ratings[x.id]===1)]]:
 section==='Local Files'?[['Local Files',files]]:section==='Home'?[['Featured',titles],['Continue Watching',watching],['Trending Now',titles.slice().reverse()],['My List',list],['For You',titles.filter(x=>profile.genres?.includes(x.genre)||all().some(y=>ratings[y.id]===1&&y.genre===x.genre))],['Series',titles.filter(x=>x.type==='tv')],['Films',titles.filter(x=>x.type==='movie')],['Local Files',files]]:
 [[section,titles.filter(x=>section==='Series'?x.type==='tv':section==='Films'?x.type==='movie':x.genre===section)]]
 return set.filter(([,a])=>a.length)
}
function sky(x){
 const c=el(main,'canvas','sky');c.width=1920;c.height=1080
 const ctx=c.getContext('2d');ctx.scale(2,2)
 let seed=x.title.length+7;const rnd=()=> (seed=seed*16807%2147483647)/2147483647
 const accent=x.accent||'#426d92',light=accent==='#ffa91c'||accent==='#c89732'
 const mix=(factor)=>'rgb('+accent.match(/\w\w/g).map(v=>Math.round(parseInt(v,16)*factor)).join(',')+')'
 const g=ctx.createLinearGradient(0,0,0,540)
 for(const [v,color] of [[0,light?accent:mix(.65)],[.42,accent],[.82,mix(.17)],[1,'#090b11']])g.addColorStop(v,color)
 ctx.fillStyle=g;ctx.fillRect(0,0,960,540)
 const circle=(x,y,r,color)=>{ctx.fillStyle=color;ctx.beginPath();ctx.arc(x,y,r,0,7);ctx.fill()}
 for(let i=0;i<82;i++)circle(rnd()*960,rnd()*310,.25+rnd(),'rgba(255,255,255,'+rnd()*.75+')')
 const glow=ctx.createRadialGradient(46,147,0,46,147,108);glow.addColorStop(0,'#ffe2aa');glow.addColorStop(1,'#ffe2aa00')
 circle(46,147,108,glow);circle(46,147,40,x.tm===157336?mix(.17):'#ffe2aacf')
 for(let s=0;s<2;s++)for(let d=0;d<3;d++)for(let j=0;j<18;j++){
 const u=s*850+j*7,h=114+rnd()*100-d*39,y=356-h;ctx.fillStyle=mix(.71-.23*d)
 if(x.genre==='Fantasy'||x.tm===66732){ctx.beginPath();ctx.moveTo(u,y);ctx.lineTo(u+18,356);ctx.lineTo(u-18,356);ctx.fill()}
 else if(x.tm!==157336){ctx.fillRect(u,y,12,h);ctx.fillRect(u+4,y-16,1,16);ctx.fillStyle=accent+'7b';for(let k=4;k<h;k+=8)ctx.fillRect(u+2,y+k,3,1)}
 }
 const fade=ctx.createLinearGradient(0,243,0,540);fade.addColorStop(0,'#090b1100');fade.addColorStop(.64,'#090b11e6');fade.addColorStop(1,'#090b11');ctx.fillStyle=fade;ctx.fillRect(0,243,960,297)
 main.style.setProperty('--tone',light?accent:mix(.42));main.style.setProperty('--ink',light?'#160f09':'white')
 main.classList.toggle('lightBanner',light)
}
function header(title){
 const nav=el(main,'nav','',brand)
 const labels=['Explore','Browse',title,'Search','My Netflix','Profile']
 labels.forEach((t,i)=>{
 const b=button(nav,t,()=>{head=i;activateHead()},['share','grid',null,'search','mark',null][i],level===2&&head===i?'on':'',i>=3)
 if(i===2)b.innerHTML+=icon('sort')
 if(i===5){b.innerHTML='<img src="'+esc(avatar(profile))+'" alt="">';const im=b.querySelector('img');if(im)im.onerror=()=>{im.src='art/avatar-'+(profile.avatar||'alex')+'.jpg'}}
 })
}
function activateHead(){
 if(head===2||head===5)return menu(head===5)
 if(head===4)return select('My Netflix')
 focusId=head===0?Math.max(0,all().findIndex(x=>x.id===current?.id)):0;filter='All titles';query=''
 go(['Explore','Browse','','Search'][head])
}
function menu(person){
 layer.replaceChildren();const overlay=el(layer,'div','shade'),m=el(overlay,'div','pop'+(person?' person':''))
 overlay.onclick=e=>{if(e.target===overlay)back()}
 if(person){
  const headBox=el(m,'div','popHead')
  const av=el(headBox,'img','popAv');av.src=avatar(profile);av.alt=profile.name;av.onerror=()=>{av.src='art/avatar-'+(profile.avatar||'alex')+'.jpg'}
  const info=el(headBox,'div','popMeta')
  el(info,'strong','',esc(profile.name))
  el(info,'small','',esc(owner==='guest'?'Guest mode':planLabel(accountInfo)))
  el(m,'div','popSep')
 }
 const opts=person?['Switch Profiles','Edit profile','Local Files','Add videos','Full screen','Help',owner==='guest'?'Sign in':'Sign out']:['Home','Series','Films','My Netflix']
 opts.forEach((s,i)=>button(m,s,()=>{
 layer.replaceChildren()
 if(!person||i===2)return select(s)
 if(i===0){profileIndex=profiles.indexOf(profile);go('Profiles')}
 if(i===1)edit(profile)
 if(i===3)send('files')
 if(i===4)send('fullscreen')
 if(i===5)go('Help')
 if(i===6){if(owner!=='guest'){send('signout');stopLeaseHeartbeat(false);accountInfo=null;cloudWatchItems=[];owner='guest';loadProfiles();go('Auth',false)}else go('Auth')}
 },person?['people','edit','folder','plus','full','info','open'][i]:['home','tv','film','mark'][i],section===s?'selected':''))
 const targetBtn=m.querySelector('button')
 if(targetBtn)targetBtn.focus()
}
function home(){
 shelves=rows();row=clamp(row,0,Math.max(0,shelves.length-1))
 const [title,list]=shelves[row]||[section,[]]
 col=mod(slot[title]||0,list.length||1);current=list[col]
 sky(current||catalog[3]);header(section==='Home'?title:row===0||title===section?section:section+' · '+title)
 if(!current){
 const e=el(main,'div','empty','<h1>'+esc(section)+'</h1><p>Add videos from this PC or save titles to My List.</p>')
 button(e,'Add videos',()=>send('files'),'folder','pill');button(e,'Home',()=>select('Home'),'home','pill');return
 }
 const x=current,b=el(main,'section','banner'+(x.kid?' kid':''))
 if(!x.url)el(b,'img','art').src=art(x);else el(b,'div','localart',icon('film'))
 el(b,'div','wash');const ttl=el(b,'div','title',logoMarkup(x));ttl.dataset.logoKey=logoKey(x);el(b,'div','metadata',esc(meta(x)))
 el(b,'span','count',String(col+1).padStart(2,'0')+'　─　'+list.length)
 const controls=el(b,'div','actions')
 const yes=saved.includes(x.id)
 const soon=typeof isComingSoon==='function'&&isComingSoon(x)
 const canLocal=x.url||episodes(x).length
 const canCloud=owner.startsWith('user:')&&!!mediaNumericId(x)
 const canPlay=canLocal||canCloud
 const primaryLabel=soon?(reminders.includes(x.id)?'Reminded':'Remind me'):canPlay?(historyMap[x.id]?'Resume':'Play'):(x.nf?'Netflix':'Add video')
 const primaryIcon=soon?'check':canPlay?'play':(x.nf?'open':'folder')
 ;[primaryLabel,yes?'Remove from My List':'My List','Details'].forEach((t,i)=>button(controls,t,()=>{action=i;activate()},[primaryIcon,yes?'check':'plus','info'][i],level===1&&action===i?'on':level!==1&&!i?'primary':'',i!==0))
 const wheel=el(main,'div','wheel'),track=el(wheel,'canvas','track');track.width=1920;track.height=372
 const ctx=track.getContext('2d');ctx.scale(2,2);ctx.translate(480,958)
 for(let j=-65;j<=65;j++){ctx.save();ctx.rotate(j*.008);ctx.fillStyle=Math.abs(j)<6?'#ffe2aa':'#ffffff70';if(j)ctx.fillRect(0,-948,1,j%5?4:8);else{ctx.translate(0,-944);ctx.rotate(.785);ctx.shadowBlur=14;ctx.shadowColor='#ffe2aa';ctx.fillRect(-3,-3,6,6)}ctx.restore()}
 const left=Math.min(4,Math.floor(list.length/2)),right=Math.min(4,list.length-left-1)
 for(let i=-left;i<=right;i++){
 const y=list[mod(col+i,list.length)],t=(i*112+Math.sign(i)*88)/948
 const tile=button(wheel,y.title,()=>i?turn(i):enterActions(),null,'tile'+(i?'':' center'),true)
 tile.dataset.id=y.id
 tile.style.transform='translate('+948*Math.sin(t)+'px,'+(948*(1-Math.cos(t))+(i?17:0))+'px) rotate('+t+'rad)'
 if(!y.url)el(tile,'img','').src=art(y,!!i)
 if(i||y.url)el(tile,'strong','',esc(y.title))
 if(historyMap[y.id])el(tile,'div','bar').style.width=historyMap[y.id].ratio*100+'%'
 }
 el(wheel,'div','frame'+(level?' thin':''))
 if(list.length>1)for(const sign of [-1,1])button(wheel,sign<0?'Previous':'Next',()=>turn(sign),sign<0?'left':'right','arrow '+(sign<0?'prev':'next'),true)
 if(row<shelves.length-1&&!level)button(wheel,shelves[row+1][0],()=>shiftRow(1),'down','below')
 if(!level&&!row&&title==='Featured')rotate=setTimeout(()=>{if(document.hasFocus()&&!layer.childElementCount&&player.hidden)turn(1)},60000)
}
function turn(n){
 const old=new Map($$('.tile').map(t=>[t.dataset.id,t.getBoundingClientRect()]))
 slot[shelves[row][0]]=col+n;level=0;render()
 for(const t of $$('.tile')){
 const prev=old.get(t.dataset.id),now=t.getBoundingClientRect()
 if(prev&&Math.abs(prev.x-now.x)<innerWidth*.65){const dx=(prev.x+prev.width/2-now.x-now.width/2)/scale,dy=(prev.y-now.y)/scale
 t.animate([{transform:'translate('+dx+'px,'+dy+'px) '+t.style.transform,width:(prev.width/scale)+'px'},{transform:t.style.transform,width:t.offsetWidth+'px'}],{duration:290,easing:'cubic-bezier(.2,.8,.25,1)'})}
 }
}
function shiftRow(n){if(!row&&n<0)level=2;else{row=clamp(row+n,0,Math.max(0,shelves.length-1));level=0}render()}
function enterActions(){level=1;action=0;render()}
function activate(){
 if(!current)return
 if(action===1){toggle(current);render()}
 else if(action===2)details(current)
 else launch(current)
}
function launch(x){
 if(typeof isComingSoon==='function'&&isComingSoon(x)){toggleReminder(x);if(page==='Home'||page==='Details')render();return}
 const local=x.url?x:episodes(x)[0]
 if(local)play(local)
 else if(owner.startsWith('user:')&&mediaNumericId(x)){
  const h=historyMap[x.id]
  startCloudStream(x,h?.season||1,h?.episode||1)
 }
 else if(x.nf)send('netflix:'+x.nf)
 else send('files')
}




