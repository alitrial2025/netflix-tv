(()=>{
 const pass=[]
 function check(ok,label){if(!ok)throw Error(label);pass.push(label)}
 try{
 check(page==='Home'&&$('.banner .art').naturalWidth&&$('.center')&&$('.track'),'Reel home')
 const original=current
 turn(1);check(current!==original,'turn');turn(-1)
 shiftRow(1);check(row===1,'shelf');shiftRow(-1)
 const key=key=>window.dispatchEvent(new KeyboardEvent('keydown',{key}))
 key('Enter');check(level===1,'actions');key('ArrowUp');key('Enter');check($('.pop'),'menu');back()
 const n=saved.length;toggle(original);check(saved.length!==n,'save');toggle(original)
 select('Series');check(current.type==='tv','series');select('Films');check(current.type==='movie','films')
 select('Home')
 for(const p of ['Explore','Browse','Search','Profiles','Auth','Help','Ambient']){
 go(p);check(main.children.length>0,p)
 if(p==='Search'){const field=$('input');field.value='Blade';field.oninput();check($$('.card').length===1,'filter')}
 back()
 }
 edit(profile);check($('.edit input').value===profile.name,'edit');back()
 details(original);check($('.tabs')&&$('.panel .card'),'details');back()
 details(catalog[5]);check(topic==='Episodes','episode tab');back()
 const p=profile;setup();draft.name='Testing';draft.kid=true
 for(let i=0;i<4;i++)$('.setup .active').click()
 check(profile.kid&&current.kid&&saved.length===0,'kids profile')
 toggle(current);profiles=profiles.filter(x=>x.id!==profile.id);localStorage.removeItem(owner+':'+profile.id)
 selectProfile(p);select('Home');check(saved.length===n,'profile isolation')
 query='';profileIndex=0;return pass
 }catch(e){return {pass,error:e.stack,faults,page,body:main.innerHTML.slice(0,130)}}
})()


