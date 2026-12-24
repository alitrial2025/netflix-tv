const pages={}
const at=(p,x,y,w,html='',cls='')=>{const n=el(p,'div','abs '+cls,html);Object.assign(n.style,{left:x+'px',top:y+'px',width:w+'px'});return n}
function pageTop(name){
 const bar=el(main,'div','top',brand+esc(name));button(bar,'Back',back,'left','pill');return bar
}
function card(p,x,click=()=>details(x)){
 const b=button(p,x.title,click,null,'card',true)
 if(!x.url)el(b,'img','').src=art(x)
 else b.innerHTML=icon('folder')
 el(b,'span','',esc(x.title));return b
}
function keyboard(p,input){
 const keys=el(p,'div','keys')
 for(const s of [...'ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789','Space','Erase','Clear'])button(keys,s,()=>{
 input.value=s==='Erase'?input.value.slice(0,-1):s==='Clear'?'':input.value+(s==='Space'?' ':s.toLowerCase())
 input.dispatchEvent(new Event('input'));input.focus()
 },null,s.length>1?'wide':'')
}
pages.Search=()=>{
 const letters='ABCDEFGHIJKLMNOPQRSTUVWXYZ1234567890'
 const resultsPane=el(main,'div','results')
 pageTop('Search')
 const bar=el(main,'div','searchBar',icon('search')+'<input class="searchField" type="search" placeholder="Titles, people, genres" aria-label="Search">')
 const input=bar.querySelector('input')
 input.value=selectedGenre?selectedGenre.name:query
 el(main,'div','searchLine')

 const padWrap=el(main,'div','searchPad')
 const grid=el(padWrap,'div','keys reelKeys')
 const actionsRow=el(padWrap,'div','reelActions')
 const showBtn=button(padWrap,'Show results',()=>{
  const cards=$$('.results .card')
  if(cards.length)cards[clamp(focusId,0,cards.length-1)].focus()
  else{query='';selectedGenre=null;tmdbResults=[];isSearching=false;input.value='';updateResults()}
 },'right','pill showResBtn')
 const genreRow=el(padWrap,'div','genreRow')
 let genreLabelBtn
 const cycleGenre=d=>{
  searchGenreIndex=mod(searchGenreIndex+d,searchGenres.length)
  genreLabelBtn.textContent=searchGenres[searchGenreIndex].name
  selectSearchGenre(searchGenres[searchGenreIndex])
 }
 button(genreRow,'Previous genre',()=>cycleGenre(-1),'left','genreStep',true)
 genreLabelBtn=button(genreRow,searchGenres[searchGenreIndex].name,()=>selectSearchGenre(searchGenres[searchGenreIndex]),null,'genreLabel')
 button(genreRow,'Next genre',()=>cycleGenre(1),'right','genreStep',true)

 const applyType=val=>{
  selectedGenre=null
  query=val.slice(0,80)
  input.value=query
  focusId=0
  updateResults()
  queueLiveSearch(query)
 }

 for(const ch of letters){
  button(grid,ch,()=>applyType(query+ch.toLowerCase()),null,'')
 }
 button(actionsRow,'Space',()=>applyType(query+' '),null,'')
 button(actionsRow,'Delete',()=>applyType(query.slice(0,-1)),null,'')
 button(actionsRow,'Clear',()=>applyType(''),null,'')

 function currentMatches(){
  const trimmed=query.toLowerCase().trim()
  if(selectedGenre){
   if(isSearching)return []
   return tmdbResults.length?tmdbResults:all().filter(x=>String(x.genre||'').toLowerCase()===selectedGenre.name.toLowerCase())
  }
  if(!trimmed)return (profile.kid?family:[...catalog,...extra]).slice(0,20)
  if(tmdbResults.length&&!isSearching)return tmdbResults
  // Instant synchronous local filter while TMDB query is in flight (keeps UI & test check snappy).
  return all().filter(x=>[x.title,x.genre,x.year].join(' ').toLowerCase().includes(trimmed))
 }

 function updateResults(){
  if(page!=='Search')return
  const popular=!query.trim()&&!selectedGenre
  const titles=currentMatches()
  showBtn.textContent=isSearching&&!titles.length?'Searching…':!titles.length?'Clear search':'Show results  ›'
  genreLabelBtn.textContent=searchGenres[searchGenreIndex].name
  resultsPane.replaceChildren()
  if(!titles.length){
   at(resultsPane,402,192,430,'<h1>'+(isSearching?'Searching…':'No matches')+'</h1>'+(isSearching?'':'<p>Try a different title or genre.</p>'))
   return
  }
  const info=el(resultsPane,'div','searchPreview')
  const countLabel=popular?'Popular searches':selectedGenre?selectedGenre.name+' · '+titles.length+' titles':titles.length+' results'+(isSearching?' · updating…':'')
  const strip=at(resultsPane,387,356,553,'','strip posterStrip')
  function preview(i){
   focusId=clamp(i,0,titles.length-1)
   const x=titles[focusId]
   info.replaceChildren()
   if(!x.url){
    const bg=el(info,'div','heroBox')
    el(bg,'img','').src=art(x)
    el(bg,'div','heroGrad')
   }
   const hWrap=at(info,390,96,300,'<h1>'+logoMarkup(x)+'</h1>')
   hWrap.firstChild.dataset.logoKey=logoKey(x)
   at(info,390,228,430,esc(meta(x)),'searchMeta')
   const acts=at(info,390,264,340,'','searchActs')
   button(acts,'View details',()=>details(x),'right','pill')
   if(owner.startsWith('user:')&&mediaNumericId(x))button(acts,'Play',()=>launch(x),'play','pill active')
   at(info,390,322,520,esc(countLabel)+'<span style="float:right">'+(focusId+1)+' / '+titles.length+'</span>','searchCount')
   Array.from(strip.children).forEach((b,j)=>b.classList.toggle('chosen',j===focusId))
   strip.children[focusId]?.scrollIntoView({inline:'center',block:'nearest',behavior:'smooth'})
  }
  titles.forEach((x,i)=>{
   const b=button(strip,x.title,()=>focusId===i?details(x):preview(i),null,'card posterCard',true)
   if(!x.url)el(b,'img','').src=art(x,true)||art(x)
   else b.innerHTML=icon('folder')
   el(b,'span','',esc(x.title))
   b.onfocus=b.onmouseenter=()=>preview(i)
  })
  preview(focusId)
 }
 window.updateSearchResults=updateResults
 input.oninput=()=>{
  selectedGenre=null
  query=input.value
  focusId=0
  updateResults()
  queueLiveSearch(query)
 }
 input.onkeydown=e=>{if(e.key==='Enter')$('.results .chosen')?.click()}
 updateResults()
 input.focus()
}
pages.Browse=()=>{
 pageTop('Browse')
 const list=all(),filters=['All titles','Series','Films',...new Set(list.map(x=>x.genre).filter(Boolean)),'Local Files','My List']
 const matching=s=>list.filter(x=>s==='All titles'||(s==='Films'?x.type==='movie':s==='Series'?x.type==='tv':s==='Local Files'?x.url:s==='My List'?saved.includes(x.id):x.genre===s))
 const box=at(main,40,88,250)
 const hits=matching(filter)
 el(box,'h2','',esc(filter)+' · '+hits.length)
 const controls=el(box,'div','stack');controls.style.maxHeight='310px'
 filters.forEach(s=>{if(matching(s).length)button(controls,s,()=>{filter=s;focusId=0;render();$('.stack .active').focus()},null,'pill'+(filter===s?' active':''))})
 if(filter!=='All titles')button(box,'Open reel',()=>select(filter==='My List'?'My Netflix':filter),'film','pill');const strips=el(main,'div','strips')
 for(let i=0;i<3;i++){
 const strip=el(strips,'div','filmstrip');strip.style.paddingTop=(i===1?16:48)+'px'
 for(let j=0;j<4;j++){const x=hits[focusId+i+3*j];if(x)card(strip,x)}
 }
 if(hits.length>12){
 const controls=at(main,40,485,260)
 for(const d of [-1,1])button(controls,d<0?'Prev':'Next',()=>{focusId=mod(focusId/12+d,Math.ceil(hits.length/12))*12;render()},d<0?'left':'right','pill')
 }
}
pages.Explore=()=>{
 const list=all(),n=list.length
 for(let j=-1;j<=1;j++)for(let i=-1;i<=1;i++){
 const index=mod(focusId+i+j*3,n),x=list[index]
 if(!x||n<9&&Math.abs(i+j*3)>n/2)continue
 const b=card(main,x,()=>{if(!i&&!j)details(x);else{focusId=index;render()}})
 Object.assign(b.style,{left:324+i*331+'px',top:183+j*192+'px'})
 if(!i&&!j)b.classList.add('chosen')
 }
 pageTop('Explore')
 const x=list[mod(focusId,n)];if(x)el(main,'div','foot',esc(x.title)+'<span style="float:right">'+esc(meta(x))+'　　 OK　Details</span>')
}
function details(x){
 if(page!=='Details'||item!==x)stack.push({page,item,topic,focusId})
 item=x;topic=x.type==='tv'?'Episodes':'More like this';go('Details',false)
}
const cast=['Ryan Gosling · Harrison Ford · Ana de Armas','Brad Pitt · Edward Norton · Helena Bonham Carter','John Travolta · Samuel L. Jackson · Uma Thurman','Christian Bale · Heath Ledger · Aaron Eckhart','Leonardo DiCaprio · Joseph Gordon-Levitt · Elliot Page','Bryan Cranston · Aaron Paul · Anna Gunn','Winona Ryder · David Harbour · Millie Bobby Brown','Keanu Reeves · Laurence Fishburne · Carrie-Anne Moss','Matthew McConaughey · Anne Hathaway · Jessica Chastain','Emilia Clarke · Kit Harington · Peter Dinklage','Claire Foy · Olivia Colman · Imelda Staunton','Emma D’Arcy · Matt Smith · Olivia Cooke']
function seriesKey(x){return x.title.replace(/[ ._-]*s\d{1,2}e\d{1,3}.*$/i,'').replace(/[._-]/g,' ').toLowerCase().trim()}
function episodes(x){return files.filter(y=>seriesKey(y)===seriesKey(x)).sort((a,b)=>a.title.localeCompare(b.title,undefined,{numeric:true}))}
let selectedSeason=1
pages.Details=()=>{
 const x=item
 const isTv=x.type==='tv'
 const infoKey=(isTv?'tv':'movie')+':'+(x.tm||'')
 const detail=x.tm?detailsCache.get(infoKey):null
 if(x.tm&&!detail)ensureDetails(x)
 const seasons=(detail&&detail.seasons&&detail.seasons.length)?detail.seasons:(isTv?[{number:1,name:'Season 1'}]:[])
 if(isTv&&!seasons.some(s=>s.number===selectedSeason))selectedSeason=seasons[0]?.number||1
 const hero=el(main,'div','detailHero')
 const heroImg=!x.url?el(hero,'img','detailBg'):null
 if(heroImg)heroImg.src=art(x)
 el(hero,'div','detailGrad')

 const topBar=el(main,'div','detailTop')
 button(topBar,'Back',back,'left','pill detailIcon',true)
 el(topBar,'span','',brand)
 button(topBar,'Browse',()=>go('Browse'),'grid','pill')
 button(topBar,'Search',()=>{query='';go('Search')},'search','pill detailIcon',true)

 const detTitle=el(main,'div','title',logoMarkup(x));detTitle.dataset.logoKey=logoKey(x)
 // TV-style Watch Arc on the upper right showing playback progress / runtime
 const arcKey=isTv?(x.id+'_s'+selectedSeason+'e1'):x.id
 const arcCw=historyMap[arcKey]||null
 const arcRatio=arcCw&&arcCw.ratio?clamp(arcCw.ratio,0,1):0
 const arcWrap=el(main,'div','watchArc')
 const r=233,cx=233,cy=0
 let ticks=''
 for(let i=1;i<96;i++){
  const u=i/96,a=Math.PI*u,x1=cx-Math.cos(a)*(r-6),y1=cy+Math.sin(a)*(r-6),x2=cx-Math.cos(a)*(r-(i%5===0?14:10)),y2=cy+Math.sin(a)*(r-(i%5===0?14:10))
  ticks+='<line x1="'+x1.toFixed(1)+'" y1="'+y1.toFixed(1)+'" x2="'+x2.toFixed(1)+'" y2="'+y2.toFixed(1)+'" stroke="'+(u<arcRatio?'#74f4e5':'rgba(255,255,255,.32)')+'" stroke-width="1"/>'
 }
 const px=cx-Math.cos(Math.PI*arcRatio)*(r-4),py=cy+Math.sin(Math.PI*arcRatio)*(r-4)
 arcWrap.innerHTML='<svg viewBox="0 0 466 250" width="466" height="250"><path d="M 4 0 A 229 229 0 0 0 462 0" fill="none" stroke="rgba(255,255,255,.22)" stroke-width="1"/>'+ticks+(arcRatio>0?'<path d="M 4 0 A 229 229 0 0 0 '+px.toFixed(1)+' '+py.toFixed(1)+'" fill="none" stroke="#74f4e5" stroke-width="2.2"/><circle cx="'+px.toFixed(1)+'" cy="'+py.toFixed(1)+'" r="4.5" fill="white"/>':'')+'</svg>'
 const arcNote=el(main,'div','watchArcLabel',esc(arcCw&&arcCw.at?stamp(arcCw.at)+' watched':((detail&&detail.runtime)||x.length||'')))
 const soon=typeof isComingSoon==='function'&&isComingSoon(x)
 const theatrical=!!(detail&&detail.theatricalOnly)
 const badge=soon?('COMING '+releaseBadge(x)):theatrical?'IN THEATERS':(detail&&detail.score?('★ '+detail.score):(x.kid?'TV-Y':'HD'))
 const genreLabel=(detail&&detail.genres&&detail.genres[0])||x.genre||(isTv?'Series':'Film')
 const lengthLabel=(detail&&detail.runtime)||x.length||''
 const metaRow=el(main,'div','metadata detailMeta')
 el(metaRow,'span','ratingBadge'+(theatrical||soon?' releaseTag':''),esc(badge))
 el(metaRow,'span','',esc([x.year,lengthLabel,genreLabel].filter(Boolean).join(' · ')))
 el(main,'p','desc',esc((detail&&detail.overview)||x.overview||(x.kid?'Family collection. Add a matching video to watch on this PC.':'Video from this computer.')))
 const byline=detail&&detail.creator?((isTv?'Created by ':'Directed by ')+detail.creator):''
 if(byline)el(main,'div','detailByline',esc(byline))

 const list=episodes(x),match=x.url?x:list[0]
 const a=el(main,'div','detailActions')
 if(match)button(a,historyMap[match.id]?'Resume':'Play',()=>play(match),'play','pill active')
 else if(soon)button(a,reminders.includes(x.id)?'Reminded':'Remind me',()=>{toggleReminder(x);render()},'check','pill active')
 else if(x.tm&&owner.startsWith('user:'))button(a,theatrical?'Check stream':(isTv?('Play S'+selectedSeason+' E1'):(historyMap[x.id]?'Resume':'Play')),()=>startCloudStream(x,isTv?selectedSeason:0,isTv?1:0),'play','pill active')
 if(x.nf&&!(x.tm&&owner.startsWith('user:')))button(a,'Netflix',()=>send('netflix:'+x.nf),'open','pill')
 if(x.tm&&owner.startsWith('user:'))button(a,'Party / TV',()=>openViewingModal(x),'share','pill')
 button(a,saved.includes(x.id)?'In My List':'My List',()=>{toggle(x);render()},saved.includes(x.id)?'check':'plus','pill',true)
 button(a,'Like',()=>{const next=ratings[x.id]===1?0:1;ratings[x.id]=next;persist();pushCloudRating(x,next);render()},'heart','pill'+(ratings[x.id]===1?' active':''),true)
 if(!x.url)button(a,'Add video',()=>send('files'),'folder','pill',true)
 else button(a,'Remove',()=>{files=files.filter(f=>f!==x);saved=saved.filter(id=>id!==x.id);delete historyMap[x.id];delete ratings[x.id];persist();select('Local Files')},'close','pill')

 const tabs=el(main,'div','tabs detailTabs')
 const names=[...(isTv||list.length>1?['Episodes']:[]),...(!x.url?['Cast']:[]),'More like this','Audio & Subtitles','Details']
 if(!names.includes(topic))topic=names[0]
 names.forEach(t=>button(tabs,t,()=>{topic=t;render()},null,t===topic?'chosen':''))
 if(isTv&&seasons.length>0){
  const sel=el(tabs,'select','seasonPick')
  sel.setAttribute('aria-label','Season')
  seasons.forEach(s=>{
   const opt=document.createElement('option');opt.value=String(s.number);opt.textContent='Season '+s.number;opt.selected=s.number===selectedSeason;sel.append(opt)
  })
  sel.onchange=()=>{selectedSeason=Number(sel.value)||1;if(x.tm)ensureSeason(x,selectedSeason);render()}
 }

 const panel=el(main,'div','panel strip detailPanel')
 if(topic==='Cast'){
  const castItems=(detail&&detail.castList)||[]
  if(castItems.length){
   castItems.forEach(c=>{
    const rowEl=el(panel,'div','castTile')
    const av=el(rowEl,'div','castAvatar')
    if(c.profile){const img=el(av,'img','');img.src='https://image.tmdb.org/t/p/w185'+c.profile;img.alt=c.name}
    else av.textContent=c.name.slice(0,1)
    const tx=el(rowEl,'div','castText')
    el(tx,'strong','',esc(c.name))
    if(c.character)el(tx,'small','',esc(c.character))
   })
  } else {
   el(panel,'p','panelNote',esc(cast[catalog.indexOf(x)]||'Cast information is unavailable for this title.'))
  }
 }
 if(topic==='Details'){
  el(panel,'p','panelNote',esc([x.title,meta(x),(detail&&detail.genres?.join(', ')),(detail&&detail.overview)||x.overview].filter(Boolean).join(' · ')))
 }
 if(topic==='Episodes'){
  if(!list.length){
   const seasonEps=x.tm?seasonCache.get(x.tm+':'+selectedSeason):null
   if(x.tm&&!seasonEps)ensureSeason(x,selectedSeason)
   if(seasonEps&&seasonEps.length){
    seasonEps.forEach(ep=>{
     const tile=button(panel,'E'+ep.number+' '+ep.name,()=>startCloudStream(x,ep.season,ep.number),null,'epCard',true)
     if(ep.still){const im=el(tile,'img','');im.src=ep.still}
     el(tile,'div','epGrad')
     el(tile,'span','epNum',String(ep.number).padStart(2,'0'))
     if(ep.runtime)el(tile,'span','epLen',esc(ep.runtime))
     el(tile,'span','epTitle',esc(ep.name))
     const keyId=x.id+'_s'+ep.season+'e'+ep.number
     if(historyMap[keyId]&&historyMap[keyId].ratio>0)el(tile,'div','bar').style.width=(historyMap[keyId].ratio*100)+'%'
     if(ep.still&&heroImg){
      tile.onmouseenter=tile.onfocus=()=>{heroImg.src=ep.still}
      tile.onmouseleave=()=>{heroImg.src=art(x)}
     }
    })
   } else if(x.tm&&!seasonEps){
    el(panel,'p','panelNote','Loading episodes…')
   } else {
    el(panel,'p','panelNote','No episodes available. Add local files named “'+x.title+' S01E01.mp4”.')
   }
  } else {
   list.forEach(y=>button(panel,y.title,()=>play(y),'play','pill'))
  }
 }
 if(topic==='Audio & Subtitles'){
  el(panel,'p','panelNote','During playback, select Audio to change tracks or Subtitles to load a WebVTT or SRT file.')
 }
 if(topic==='More like this'){
  const recs=(detail&&detail.recommendations?.length)?detail.recommendations:all().filter(y=>y.id!==x.id).sort((a,b)=>Number(b.genre===x.genre)-Number(a.genre===x.genre)).slice(0,12)
  recs.forEach(y=>card(panel,y))
 }
}
let draft,profileIndex=0
pages.Profiles=()=>{
 pageTop('')
 at(main,282,64,600,"<h1>Who's watching?</h1>")
 el(main,'div','ring')
 const list=profiles.concat(null);profileIndex=mod(profileIndex,list.length)
 at(main,282,116,300,(profileIndex+1)+'　/　'+list.length)
 list.forEach((p,i)=>{
 const delta=i-profileIndex,t=delta*.32
 if(Math.abs(delta)>2)return
 const b=button(main,p?.name||'Add Profile',()=>{if(delta){profileIndex=i;render()}else chooseProfile()},null,'face'+(!delta?' chosen':''),true)
 b.style.left=(-311+441*Math.cos(t))+'px';b.style.top=(213+441*Math.sin(t))+'px'
 if(p)el(b,'img','').src=avatar(p);else b.textContent='+'
 })
 const p=list[profileIndex],box=at(main,282,201,500,'<h1>'+esc(p?.name||'Add Profile')+(p?.locked?' (PIN)':'')+'</h1>'+(accountInfo&&owner.startsWith('user:')?'<p>'+esc(planLabel(accountInfo))+'</p>':''))
 button(box,p?'Watch':'Create profile',chooseProfile,p?'play':'plus','pill active')
 if(p)button(box,'Edit profile',()=>edit(p),null,'pill')
}
function chooseProfile(){const p=profiles[profileIndex];if(p){selectProfile(p);select('Home')}else setup()}
function edit(p){
 draft=p?structuredClone(p):{id:crypto.randomUUID(),name:'',avatar:'sam',genres:[],auto:true}
 go('Edit')
}
pages.Edit=()=>{
 const existing=profiles.some(p=>p.id===draft.id)
 pageTop(existing?'Edit profile':'Set up your profile')
 const b=el(main,'div','box','<h2>Name and picture</h2><input maxlength="24" placeholder="Profile name" aria-label="Profile name">')
 const input=b.querySelector('input');input.value=draft.name;input.oninput=()=>draft.name=input.value
 const group=el(b,'div','flex')
 avatars.forEach(v=>{const a=button(group,v,()=>{draft.avatar=v;render()},null,'face'+(v===draft.avatar?' chosen':''),true);el(a,'img','').src=avatar({avatar:v})})
 const prefs=at(main,510,105,375,'<h2>Favorite genres</h2><p>Choose as many as you like.</p>')
 for(const g of new Set(catalog.map(x=>x.genre)))button(prefs,g,()=>{draft.genres=draft.genres.includes(g)?draft.genres.filter(t=>t!==g):draft.genres.concat(g);render()},null,'pill'+(draft.genres.includes(g)?' active':''))
 el(b,'p','','')
 for(const [key,label] of [['kid','Kids profile'],['auto','Auto-play next episode']])button(b,label,()=>{draft[key]=!draft[key];render()},draft[key]?'check':'plus','pill')
 const actions=at(main,75,435,810)
 button(actions,'Save profile',()=>{
 if(!draft.name.trim())return toast('Enter a profile name.')
 draft.name=draft.name.trim()
 if(existing)profiles=profiles.map(p=>p.id===draft.id?draft:p);else profiles.push(draft)
 profileIndex=profiles.indexOf(draft);selectProfile(draft);syncCloudProfiles(profiles,draft.id);select('Home')
 },'check','pill active')
 if(existing&&profiles.length>1)button(actions,'Delete profile',()=>{
 const box=el(el(layer,'div','shade'),'div','pop','<p>Delete '+esc(draft.name)+' and their local history?</p>')
 button(box,'Cancel',back).focus()
 button(box,'Delete',()=>{profiles=profiles.filter(p=>p.id!==draft.id);localStorage.removeItem(owner+':'+draft.id);profileIndex=0;selectProfile(profiles[0]);go('Profiles',false)})
 },'close','pill')
}
pages.Auth=()=>{
 // TV-style Auth screen matching TvAuthScreen.kt (NightSky + orbital ticks + ReelKeyboard)
 const skyWrap=el(main,'div','authSky')
 skyWrap.innerHTML='<svg viewBox="0 0 960 540" width="960" height="540"><defs><radialGradient id="authHalo" cx="74%" cy="40%" r="54%"><stop offset="0%" stop-color="#316f71" stop-opacity=".68"/><stop offset="46%" stop-color="#0f1e2e"/><stop offset="100%" stop-color="#090b11"/></radialGradient></defs><rect width="960" height="540" fill="url(#authHalo)"/><circle cx="710" cy="216" r="142" fill="none" stroke="rgba(139,244,228,.16)" stroke-width="1" stroke-dasharray="2 10"/><circle cx="710" cy="216" r="210" fill="none" stroke="rgba(255,255,255,.06)" stroke-width="1"/></svg>'
 const left=el(main,'div','authLeft')
 el(left,'div','authBrand',brand)
 el(left,'h1','','Sign in to your TV')
 el(left,'p','','Use your Netflix Pro account or a connected keyboard.')
 const emailLbl=el(left,'label','authLabel','Email address')
 const emailWrap=el(left,'div','authField activeField',icon('mail')+'<input type="email" placeholder="name@example.com" autocomplete="off" aria-label="Email address">')
 const email=emailWrap.querySelector('input')
 const passLbl=el(left,'label','authLabel','Password')
 const passWrap=el(left,'div','authField',icon('lock')+'<input type="password" placeholder="Enter your password" autocomplete="off" aria-label="Password">')
 const pass=passWrap.querySelector('input')
 let reveal=false,activeField=email,upper=false
 const revealBtn=button(left,'Show password',()=>{
  reveal=!reveal;pass.type=reveal?'text':'password';revealBtn.textContent=reveal?'Hide password':'Show password';pass.focus()
 },null,'authPill subtle')
 const errSlot=el(left,'div','authError','')
 const btnRow=el(left,'div','authBtns')
 const submit=button(btnRow,'Sign In on TV',()=>{
  const addr=email.value.trim()
  if(!addr||!email.checkValidity()){errSlot.textContent='Please enter a valid email address.';return}
  if(pass.value.length<6){errSlot.textContent='Password must be at least 6 characters.';return}
  errSlot.textContent='';submit.disabled=true;submit.textContent='Signing in…'
  send('auth:'+JSON.stringify({email:addr,password:pass.value,returnSecureToken:true}));pass.value=''
 },null,'authPill primary')
 button(btnRow,'Browse as Guest',()=>{owner='guest';loadProfiles();select('Home')},null,'authPill subtle')

 const kb=el(main,'div','authKb')
 const kbHead=el(kb,'div','authKicker','EMAIL ADDRESS')
 const kbGrid=el(kb,'div','authKbGrid')
 const drawKb=()=>{
  kbHead.textContent=activeField===email?'EMAIL ADDRESS':'PASSWORD'
  emailWrap.classList.toggle('activeField',activeField===email)
  passWrap.classList.toggle('activeField',activeField===pass)
  kbGrid.replaceChildren()
  const chars=(upper?'ABCDEFGHIJKLMNOPQRSTUVWXYZ':'abcdefghijklmnopqrstuvwxyz')+"0123456789@._-!'"
  const row1=el(kbGrid,'div','authKbKeys')
  for(const ch of chars){
   button(row1,ch,()=>{activeField.value+=ch;activeField.focus()},null,'authKey')
  }
  const row2=el(kbGrid,'div','authKbActions')
  button(row2,upper?'abc':'ABC',()=>{upper=!upper;drawKb()},null,'authKey act')
  button(row2,'Space',()=>{activeField.value+=' ';activeField.focus()},null,'authKey act')
  button(row2,'Delete',()=>{activeField.value=activeField.value.slice(0,-1);activeField.focus()},null,'authKey act')
  button(row2,'Clear',()=>{activeField.value='';activeField.focus()},null,'authKey act')
  if(activeField===email){
   const row3=el(kbGrid,'div','authKbActions')
   for(const dom of ['@gmail.com','@yahoo.com','.com'])button(row3,dom,()=>{activeField.value+=dom;activeField.focus()},null,'authKey act')
  }
 }
 email.onfocus=()=>{activeField=email;drawKb()}
 pass.onfocus=()=>{activeField=pass;drawKb()}
 email.onkeydown=e=>{if(e.key==='Enter')pass.focus()}
 pass.onkeydown=e=>{if(e.key==='Enter')submit.click()}
 drawKb()
 email.focus()
}
pages.Help=()=>{
 pageTop('Help')
 at(main,82,113,750,'<h1>Watching on Windows</h1><p>Use the arrow keys to spin the reel and change rows. Enter selects actions. Press Up on the first row to reach the menu. Escape goes back. F11 toggles full screen.</p><p>Ctrl+O adds local videos. Use Show S01E01.mp4 for episodes. Space pauses, Left and Right skip ten seconds, M mutes, and C opens subtitles. Scenes shows frames from local videos.</p><p>Sign in with your Netflix Pro account to sync profiles, My List, Continue Watching, Watch Together, TV handoff, and verified HLS streaming. Local guest data stays on this PC.</p>')
 button(at(main,82,395,600),'Ambient screen',()=>go('Ambient'),'tv','pill')
}
pages.Ambient=()=>{
 const list=profile.kid?family:catalog,x=list[Math.floor(Date.now()/12000)%list.length]
 el(main,'img','').src=art(x);el(main,'h1','',esc(x.title));rotate=setTimeout(render,12000)
}
pages.Splash=()=>{el(main,'img','').src='art/netflixpro.svg';rotate=setTimeout(()=>restoreSessionOnBoot(),650)}





