var clip=''
;(()=>{
const c=document.createElement('canvas'),ctx=c.getContext('2d')
c.width=160;c.height=90
const text=s=>Array.from(s,ch=>ch.charCodeAt(0))
const el=(id,v)=>[...id.match(/../g).map(x=>parseInt(x,16)),0x10, v.length>>16,(v.length>>8)&255,v.length&255,...v]
const ebml=el('1a45dfa3',[...el('4286',[1]),...el('42f7',[1]),...el('42f2',[4]),...el('42f3',[8]),...el('4282',text('webm')),...el('4287',[2]),...el('4285',[2])])
const buf=new ArrayBuffer(8);new DataView(buf).setFloat64(0,4000)
const info=el('1549a966',[...el('2ad7b1',[15,66,64]),...el('4489',[...new Uint8Array(buf)]),...el('4d80',text('test')),...el('5741',text('test'))])
const tracks=el('1654ae6b',el('ae',[...el('d7',[1]),...el('73c5',[1]),...el('83',[1]),...el('86',text('V_VP8')),...el('e0',[...el('b0',[160]),...el('ba',[90])])]))
let frames=el('e7',[0])
for(let i=0;i<40;i++){
 ctx.fillStyle='rgb('+i*5+',20,30)';ctx.fillRect(0,0,160,90)
 let raw=atob(c.toDataURL('image/webp',0.8).split(',')[1])
 frames.push(...el('a3',[129,(i*100)>>8,i*100&255,128,...text(raw.slice(raw.indexOf('VP8 ')+8))]))
}
clip=btoa(String.fromCharCode(...ebml,...el('18538067',[...info,...tracks,...el('1f43b675',frames)])))
})()
