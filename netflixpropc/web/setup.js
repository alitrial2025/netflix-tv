let step=0
function setup(){
 draft={id:crypto.randomUUID(),name:'',avatar:'sam',genres:[],auto:true,kid:false}
 step=0;go('Setup')
}
pages.Setup=()=>{
 const title=['Make it yours','Viewing preferences','What do you love?','Welcome, '+draft.name][step]
 pageTop('Your profile')
 const left=at(main,92,140,210)
 el(left,'img','portrait').src=avatar(draft)
 el(left,'h2','',esc(draft.name||'New profile'))
 const right=at(main,335,110,510,'<p>STEP '+(step+1)+' / 4</p><h1>'+esc(title)+'</h1>')
 if(step===0){
 el(right,'p','','Choose the name and picture you’ll see on this PC.')
 const field=el(right,'input','');field.placeholder='Profile name';field.maxLength=24;field.value=draft.name;field.focus()
 field.oninput=()=>{draft.name=field.value;left.lastChild.textContent=field.value}
 const faces=el(right,'div','flex')
 avatars.forEach(v=>{const a=button(faces,v,()=>{draft.avatar=v;render()},null,'face'+(v===draft.avatar?' chosen':''),true);el(a,'img','').src=avatar({avatar:v})})
 }
 if(step===1){
 el(right,'p','','Kids profiles show the family collection and files added to that profile. These preferences do not lock access to other profiles.')
 for(const [key,label] of [['kid','Kids profile'],['auto','Auto-play next episode']])button(right,label,()=>{draft[key]=!draft[key];render()},draft[key]?'check':'plus','pill')
 }
 if(step===2){
 el(right,'p','','Choose as many genres as you like.')
 for(const g of new Set((draft.kid?family:catalog).map(x=>x.genre)))button(right,g,()=>{draft.genres=draft.genres.includes(g)?draft.genres.filter(t=>t!==g):draft.genres.concat(g);render()},null,'pill'+(draft.genres.includes(g)?' active':''))
 }
 if(step===3)el(right,'p','','Your profile is ready on this PC.')
 const a=at(main,332,430,480)
 if(step)button(a,'Previous',()=>{step--;render()},'left','pill')
 button(a,step===3?'Start watching':step===2?'Finish setup':'Continue',()=>{
 if(!draft.name.trim())return toast('Enter a name to continue.')
 if(step<3){step++;render();return}
 profiles.push(draft);profileIndex=profiles.indexOf(draft);selectProfile(draft);syncCloudProfiles(profiles,draft.id);select('Home')
 },'right','pill active')
}
