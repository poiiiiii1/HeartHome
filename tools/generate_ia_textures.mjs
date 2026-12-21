import fs from 'node:fs';
import path from 'node:path';
import zlib from 'node:zlib';

const root=path.resolve('ia/contents/hearthome/resourcepack/assets/hearthome/textures/item');
const C={clear:[0,0,0,0],ink:[55,38,68,255],shadow:[104,49,86,255],cream:[255,238,210,255],white:[255,255,245,255],rose:[230,91,142,255],pink:[255,153,190,255],red:[202,53,95,255],gold:[245,183,73,255],lightGold:[255,222,126,255],blue:[82,164,224,255],sky:[151,216,245,255],navy:[53,95,160,255],green:[74,164,111,255],lightGreen:[139,205,134,255],brown:[119,76,57,255],skin:[246,192,151,255],darkSkin:[197,127,105,255],purple:[161,113,220,255],lavender:[213,184,255,255],gray:[118,124,145,255]};
const crcTable=Array.from({length:256},(_,n)=>{let c=n;for(let k=0;k<8;k++)c=(c&1)?0xedb88320^(c>>>1):c>>>1;return c>>>0;});
function crc32(buf){let c=0xffffffff;for(const b of buf)c=crcTable[(c^b)&255]^(c>>>8);return(c^0xffffffff)>>>0;}
function chunk(name,data){const type=Buffer.from(name),body=Buffer.concat([type,data]),out=Buffer.alloc(8);out.writeUInt32BE(data.length,0);out.writeUInt32BE(crc32(body),4);return Buffer.concat([out.subarray(0,4),body,out.subarray(4)]);}
function png(pixels){const size=32,raw=Buffer.alloc((size*4+1)*size);for(let y=0;y<size;y++){const row=y*(size*4+1);raw[row]=0;for(let x=0;x<size;x++){const p=pixels[Math.floor(y/2)][Math.floor(x/2)];const at=row+1+x*4;raw.set(p,at);}}const ihdr=Buffer.alloc(13);ihdr.writeUInt32BE(size,0);ihdr.writeUInt32BE(size,4);ihdr[8]=8;ihdr[9]=6;return Buffer.concat([Buffer.from([137,80,78,71,13,10,26,10]),chunk('IHDR',ihdr),chunk('IDAT',zlib.deflateSync(raw,{level:9})),chunk('IEND',Buffer.alloc(0))]);}
function canvas(){const p=Array.from({length:16},()=>Array.from({length:16},()=>C.clear));return{p,set(x,y,color){if(x>=0&&x<16&&y>=0&&y<16)this.p[y][x]=C[color]??color;},rect(x1,y1,x2,y2,color){for(let y=y1;y<=y2;y++)for(let x=x1;x<=x2;x++)this.set(x,y,color);},ellipse(cx,cy,rx,ry,color){for(let y=0;y<16;y++)for(let x=0;x<16;x++)if(((x-cx)/rx)**2+((y-cy)/ry)**2<=1)this.set(x,y,color);},poly(points,color){for(let y=0;y<16;y++)for(let x=0;x<16;x++){let inside=false;for(let i=0,j=points.length-1;i<points.length;j=i++){const [xi,yi]=points[i],[xj,yj]=points[j];if(((yi>y)!==(yj>y))&&(x<(xj-xi)*(y-yi)/(yj-yi)+xi))inside=!inside;}if(inside)this.set(x,y,color);}},line(x1,y1,x2,y2,color){let dx=Math.abs(x2-x1),sx=x1<x2?1:-1,dy=-Math.abs(y2-y1),sy=y1<y2?1:-1,e=dx+dy;while(true){this.set(x1,y1,color);if(x1===x2&&y1===y2)break;const e2=2*e;if(e2>=dy){e+=dy;x1+=sx;}if(e2<=dx){e+=dx;y1+=sy;}}}};}
const art={};
{
 const a=canvas();a.ellipse(8,8,7,7,'ink');a.ellipse(8,7,6,6,'lavender');a.ellipse(8,6,4,4,'skin');a.ellipse(8,12,5,4,'rose');a.rect(5,6,5,6,'ink');a.rect(10,6,10,6,'ink');a.set(7,8,'red');a.set(9,8,'red');a.rect(5,11,5,12,'pink');a.rect(10,11,10,12,'pink');a.set(11,3,'lightGold');art.menu_profile=a.p;
}
{
 const a=canvas();a.ellipse(8,9,6,6,'ink');a.ellipse(8,8,5,5,'gold');a.ellipse(8,8,3,3,'clear');a.ellipse(8,8,2,2,'ink');a.ellipse(8,4,2,2,'ink');a.ellipse(8,4,1,1,'lavender');a.set(8,3,'white');a.set(6,11,'lightGold');a.set(10,11,'lightGold');art.menu_ring=a.p;
}
{
 const a=canvas();a.ellipse(5,5,2,2,'ink');a.ellipse(5,5,1,1,'sky');a.ellipse(11,5,2,2,'ink');a.ellipse(11,5,1,1,'pink');a.ellipse(8,6,2,2,'ink');a.ellipse(8,6,1,1,'cream');a.ellipse(5,11,4,4,'navy');a.ellipse(11,11,4,4,'rose');a.ellipse(8,12,3,3,'gold');a.rect(4,5,4,5,'ink');a.rect(10,5,10,5,'ink');a.set(7,6,'red');a.set(9,6,'red');art.menu_family=a.p;
}
{
 const a=canvas();a.rect(7,10,8,14,'brown');a.poly([[8,1],[3,7],[5,7],[2,11],[6,11],[4,14],[12,14],[10,11],[14,11],[11,7],[13,7]],'ink');a.poly([[8,2],[4,7],[6,7],[3,10],[7,10],[5,13],[11,13],[9,10],[13,10],[10,7],[12,7]],'green');a.set(7,4,'lightGreen');a.set(5,8,'lightGreen');a.set(10,9,'lightGreen');a.set(8,12,'lightGreen');a.set(7,14,'gold');art.menu_tree=a.p;
}
{
 const a=canvas();a.rect(2,4,13,12,'ink');a.rect(3,5,12,11,'cream');a.rect(4,6,11,10,'white');a.line(3,5,8,9,'red');a.line(12,5,8,9,'red');a.line(3,11,7,8,'pink');a.line(12,11,9,8,'pink');a.set(5,7,'rose');a.set(10,7,'rose');art.menu_mail=a.p;
}
{
 const a=canvas();a.rect(4,4,11,13,'ink');a.rect(5,5,10,12,'lavender');a.rect(6,6,9,11,'cream');a.rect(6,2,9,4,'ink');a.rect(7,1,8,2,'gold');a.rect(6,7,9,7,'purple');a.set(7,9,'red');a.set(8,10,'red');a.set(9,9,'red');a.line(3,13,12,13,'gold');art.menu_invite=a.p;
}
{
 const a=canvas();a.ellipse(8,10,6,5,'ink');a.ellipse(8,9,5,4,'pink');a.ellipse(8,6,3,3,'ink');a.ellipse(8,6,2,2,'skin');a.set(7,6,'ink');a.set(9,6,'ink');a.set(8,8,'red');a.poly([[2,10],[8,7],[14,10],[12,14],[4,14]],'rose');a.set(6,11,'white');a.set(10,12,'white');a.set(12,4,'lightGold');art.menu_baby=a.p;
}
{
 const a=canvas();a.poly([[8,1],[10,5],[14,5],[11,8],[12,13],[8,10],[4,13],[5,8],[2,5],[6,5]],'ink');a.poly([[8,2],[10,6],[13,6],[10,8],[11,12],[8,10],[5,12],[6,8],[3,6],[6,6]],'rose');a.set(7,4,'pink');a.set(9,5,'pink');a.set(8,8,'red');a.set(7,9,'red');a.set(6,7,'lightGold');art.menu_heart=a.p;
}
{
 const a=canvas();a.poly([[1,4],[7,5],[8,7],[9,5],[15,4],[15,12],[9,13],[8,14],[7,13],[1,12]],'ink');a.poly([[2,5],[7,6],[7,12],[2,11]],'cream');a.poly([[9,6],[14,5],[14,11],[9,12]],'white');a.line(8,7,8,13,'gold');a.line(3,7,6,8,'sky');a.line(3,9,6,10,'sky');a.line(10,8,13,7,'lavender');a.line(10,10,13,9,'lavender');art.menu_guide=a.p;
}
{
 const a=canvas();a.ellipse(8,8,7,7,'ink');a.ellipse(8,8,6,6,'gold');a.ellipse(8,8,5,5,'cream');a.ellipse(8,8,1,1,'red');a.line(8,8,8,4,'red');a.line(8,8,11,9,'red');a.set(8,2,'white');a.set(12,8,'white');a.set(8,13,'white');a.set(3,8,'white');art.menu_history=a.p;
}
{
 const a=canvas();a.poly([[3,9],[8,3],[13,7],[8,13]],'ink');a.poly([[4,9],[8,4],[12,7],[8,12]],'cream');a.poly([[4,9],[8,4],[8,8],[6,11]],'blue');a.poly([[8,8],[8,4],[12,7],[9,11]],'rose');a.set(6,7,'sky');a.set(10,8,'pink');art.contraceptive_pill=a.p;
}
function babyPalette(kind){
 const girl=kind==='baby_girl',hood=girl?'rose':'blue',hoodLight=girl?'pink':'sky',blanket=girl?'pink':'sky',blanketDark=girl?'red':'navy';
 const a=canvas();a.ellipse(8,8,6,7,'ink');a.ellipse(8,7,5,6,hood);a.ellipse(8,7,3,3,'skin');a.set(7,7,'ink');a.set(9,7,'ink');a.set(8,9,'darkSkin');a.poly([[2,10],[5,8],[8,10],[11,8],[14,10],[12,14],[4,14]],'ink');a.poly([[3,10],[5,9],[8,11],[11,9],[13,10],[11,13],[5,13]],blanket);a.line(4,12,7,10,hoodLight);a.line(8,13,11,11,blanketDark);a.set(6,5,hoodLight);a.set(10,5,hoodLight);a.set(5,11,'white');a.set(12,11,'white');if(girl){a.set(5,3,'lightGold');a.set(6,2,'lightGold');a.set(7,3,'lightGold');a.set(6,4,'lightGold');}else{a.rect(6,2,9,2,'hoodLight');a.set(8,1,'white');}return a.p;
}
art.baby_boy=babyPalette('baby_boy');
art.baby_girl=babyPalette('baby_girl');
fs.mkdirSync(root,{recursive:true});
for(const [name,pixels] of Object.entries(art)) fs.writeFileSync(path.join(root,name+'.png'),png(pixels));
console.log(`Generated ${Object.keys(art).length} 32x32 ItemsAdder pixel textures in ${root}`);
