// Erzeugt Logo, Symbol und Kachel aus symbol.svg: node partner/logo/bauen.js [Name] [Zielordner]
const {chromium}=require('playwright'),fs=require('fs'),p=require('path');
const name=process.argv[2]||'HolDirPartner',ziel=process.argv[3]||__dirname,svg=fs.readFileSync(p.join(__dirname,'symbol.svg'),'utf8');
const font=fs.readFileSync(p.join(__dirname,'../../android/app/src/main/res/font/onest.ttf')).toString('base64');
(async()=>{const b=await chromium.launch(),s=await b.newPage({viewport:{width:1800,height:1000}});
await s.setContent(`<style>@font-face{font-family:O;src:url(data:font/ttf;base64,${font});font-weight:100 900}*{margin:0;box-sizing:border-box}body{background:none;font:800 64px O;color:#1c1413;letter-spacing:-.042em}svg{display:block}
#web{display:inline-flex;align-items:center;gap:24px;height:95px;padding-right:4px}#web svg{width:94px;height:94px}#web span{line-height:94px;margin-top:-4px}
#kachel{width:1434px;height:887px;background:#fff;display:flex;flex-direction:column;align-items:center;justify-content:center;gap:56px;font-size:220px;line-height:1}#kachel svg{width:470px;height:470px}
#sym svg{width:512px;height:512px}#sym{width:512px}</style><div><div id=web>${svg}<span>${name}</span></div></div><div id=sym>${svg}</div><div id=kachel>${svg}<span>${name}</span></div>`);
await s.evaluate(()=>document.fonts.ready);
for(const [i,f] of [['web','logo-web'],['sym','symbol'],['kachel','logo-kachel']])await s.locator('#'+i).screenshot({path:p.join(ziel,f+'.png'),omitBackground:true});
await b.close()})();
