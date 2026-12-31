// Erzeugt das Logo für den Shop-Kopf und die Kachel für die Startseite aus symbol.png (vorher bauen.py starten): node shop/logo/bauen.js
const {chromium}=require('playwright'),fs=require('fs'),p=require('path');
const b64=f=>fs.readFileSync(p.join(__dirname,f)).toString('base64');
const bild=(f,t)=>`<img src="data:image/${t};base64,${b64(f)}">`;
(async()=>{const b=await chromium.launch(),s=await b.newPage({viewport:{width:1800,height:1000}});
await s.setContent(`<style>@font-face{font-family:O;src:url(data:font/ttf;base64,${b64('../../android/app/src/main/res/font/onest.ttf')});font-weight:100 900}*{margin:0;box-sizing:border-box}body{background:none;font:800 64px O;color:#1c1413;letter-spacing:-.042em}img{display:block}
#web{display:inline-flex;align-items:center;gap:20px;height:95px;padding-right:4px}#web img{width:94px;height:94px}#web span{line-height:94px;margin-top:-4px}
#kachel{width:1434px;height:887px;background:#fff;display:flex;align-items:center;justify-content:center}#kachel img{width:800px;height:800px}</style>
<div><div id=web>${bild('symbol.png','png')}<span>OneBerlinShop</span></div></div><div id=kachel>${bild('gross.png','png')}</div>`);
await s.evaluate(()=>document.fonts.ready);
for(const [i,f] of [['web','logo-web'],['kachel','logo-kachel']])await s.locator('#'+i).screenshot({path:p.join(__dirname,f+'.png'),omitBackground:true});
fs.copyFileSync(p.join(__dirname,'logo-web.png'),p.join(__dirname,'../plugin/holdirshop/logo.png'));
await b.close()})();
