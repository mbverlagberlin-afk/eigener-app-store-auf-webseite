// Prüft wordpress/*.html im echten Seitenrahmen. Aufruf: node pruefen.js <Ordner für Bilder>
const {chromium}=require('playwright');const fs=require('fs');const S=(process.argv[2]||'.')+'/',W=__dirname+'/wordpress/';const LIVE=process.argv[3]==='live';
(async()=>{const b=await chromium.launch();const ctx=await b.newContext();const base='https://oneberlinmedia.de/app-store/';
let page=await(await ctx.request.get(base+'?p='+Date.now())).text();
if(!LIVE){const neu=['1-start','2-details','3-script'].map(f=>fs.readFileSync(W+f+'.html','utf8')).join('');const i=page.indexOf('<div class="entry-content'),j=page.indexOf('>',i)+1,k=page.indexOf('</main>',j);page=page.slice(0,j)+neu+'</div>'+page.slice(k)}
await Promise.all([['s1',1280,2300,''],['s2',390,3000,''],['s3',1280,1900,'#oneclean'],['s4',390,2600,'#zaehlerheld'],['s5',800,1500,'#zechkumpel']].map(async([n,w,h,u])=>{const p=await b.newPage({viewport:{width:w,height:h}});p.on('pageerror',e=>console.log(n,'FEHLER',e.message.slice(0,150)));
await p.route('https://oneberlinmedia.de/app-store/**',r=>r.request().resourceType()==='document'?r.fulfill({body:page,contentType:'text/html; charset=utf-8'}):r.continue());
await p.route('https://i0.wp.com/**',r=>r.continue({url:r.request().url().replace('https://i0.wp.com/','https://').split('?')[0]}).catch(()=>{}));
await p.goto(base+u,{waitUntil:'domcontentloaded',timeout:30000});await p.waitForTimeout(4500);
console.log(n,await p.evaluate(()=>({titel:document.title,breiter:document.documentElement.scrollWidth-innerWidth,offen:[...document.querySelectorAll('.hd-d')].filter(x=>!x.hidden).map(x=>x.id+' '+x.querySelector('.hd-f').innerText.replace(/\n/g,' ')+' '+x.querySelector('.hd-btn').href),kaputt:[...document.querySelectorAll('.hd img')].filter(i=>i.complete&&!i.naturalWidth&&i.offsetParent).length,bew:(document.getElementById('hd-rev')||{}).innerText})));
await p.evaluate(()=>document.querySelectorAll('#usercentrics-root,#usercentrics-cmp-ui,[class*=cookie],.woocommerce-store-notice,.wc-geolocation').forEach(e=>e.remove()));
await p.screenshot({path:S+n+'.png'});
if(n==='s1'){await p.fill('#hd-find','kneipe');console.log('Suche',await p.$$eval('#hd-list .hd-t',a=>a.filter(x=>!x.hidden).map(x=>x.querySelector('h3').innerText)));await p.fill('#hd-find','');await p.click('#hd-chips button:nth-child(4)');console.log('Filter',await p.$$eval('#hd-list .hd-t',a=>a.filter(x=>!x.hidden).map(x=>x.querySelector('h3').innerText)));await p.click('#hd-list a[href="#rundumheldmobil"]');await p.waitForTimeout(400);await p.click('#rundumheldmobil .hd-back');await p.waitForTimeout(400);console.log('Zurück',await p.evaluate(()=>!document.getElementById('hd-home').hidden+' '+document.title))}
}));await b.close()})()
