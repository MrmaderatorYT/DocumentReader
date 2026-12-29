// SPDX-License-Identifier: GPL-3.0-only
// Run with Playwright installed and READER_BROWSER_EXECUTABLE pointing to Chromium.
const fs = require('node:fs');
const path = require('node:path');
const assert = require('node:assert/strict');
const { chromium } = require('playwright');
const root = path.resolve(__dirname, '..');
const assets = path.join(root, 'app/src/main/assets');
const fixtures = path.join(root, 'app/src/androidTest/assets/office');
(async () => {
 const browser = await chromium.launch({headless:true, executablePath:process.env.READER_BROWSER_EXECUTABLE});
 try {
  const inputs=process.argv.slice(2);
  for (const test of inputs.length ? inputs.map(file=>({format:path.extname(file).slice(1).toLowerCase(),file})) : ['docx','pptx','xlsx','rtf'].map(format=>({format,file:path.join(fixtures,'layout.'+format)}))) {
   const {format,file:inputFile}=test;const real=inputs.length>0;
   const context = await browser.newContext({viewport:{width:1100,height:760}});
   const page = await context.newPage();
   const errors = [];
   page.on('pageerror', error => errors.push(error.message));
   page.on('console', msg => {if(msg.type()==='error')errors.push(msg.text());});
   await page.route('**/*', async route => {
    const url = new URL(route.request().url());
    if(url.hostname!=='reader.invalid') return route.abort();
    const p = decodeURIComponent(url.pathname);
    if(p==='/office/config.json') return route.fulfill({contentType:'application/json',body:JSON.stringify({format,dark:false,background:'#F6F8F4',foreground:'#1C2C23',accent:'#22694F',surface:'#EDF2EC',desk:'#E6EDE4',line:'#D6DDD5',top:0,bottom:0,cutout:0,viewState:null})});
    if(p==='/office/document') return route.fulfill({contentType:'application/octet-stream',body:fs.readFileSync(inputFile)});
    const file = path.resolve(assets, '.'+p);
    if(!file.startsWith(assets+path.sep) || !fs.existsSync(file)) return route.fulfill({status:404,body:''});
    const ext = path.extname(file);
    await route.fulfill({contentType:({'.html':'text/html','.js':'application/javascript','.css':'text/css','.json':'application/json'})[ext]||'application/octet-stream',body:fs.readFileSync(file)});
   });
   await page.goto('https://reader.invalid/office/index.html');
   await page.waitForFunction(()=>window.officeReady || window.officeError,{},{timeout:95000});
   await page.waitForTimeout(700);
   const result = await page.evaluate(()=>{
    const roots=[document];
    for(let i=0;i<roots.length;i++) for(const e of roots[i].querySelectorAll('*')) if(e.shadowRoot) roots.push(e.shadowRoot);
    window.officeRoots=roots;
    const images=roots.flatMap(r=>[...r.querySelectorAll('img')]).filter(i=>i.complete&&i.naturalWidth>0).length;
    const text=roots.map(r=>r.textContent).join(' ');
    return {ready:window.officeReady,error:window.officeError,text:text.slice(-500),images,scrollables:roots.flatMap(r=>[...r.querySelectorAll('*')]).filter(e=>e.scrollHeight>e.clientHeight+100&&e.clientHeight>100&&['auto','scroll'].includes(getComputedStyle(e).overflowY)).map(e=>({cls:e.className,top:e.scrollTop,height:e.clientHeight,total:e.scrollHeight})),canvases:roots.flatMap(r=>[...r.querySelectorAll('canvas')]).length,state:window.officeController&&window.officeController.getViewState()};
   });
   console.log(format,JSON.stringify(result),errors.slice(0,8));
   assert.equal(result.ready,true, format+' should render');
   assert.ok(!result.error, format+' should have no render failure');
   if(!real&&(format==='docx'||format==='pptx'||format==='xlsx')) assert.ok(result.images>0,format+' must render embedded image');
   if(!real) {
   const search = await page.evaluate(async format => (await window.officeController.searchDocument(format==='rtf'?'FORMAT TEST':'IMAGE TEST')).total, format);
   assert.ok(search>0,format+' search must find rendered document text');
   await page.evaluate(()=>window.officeController.clearDocumentSearch());
   if(format==='xlsx') {
    const selected = await page.evaluate(async () => {
     const root=document.getElementById('viewer').shadowRoot;
     root.querySelectorAll('.sheet-tab')[1].click();
     await new Promise(resolve=>setTimeout(resolve,300));
     window.officeCaptureState();
     const state=JSON.parse(JSON.stringify(window.officeViewState));
     root.querySelectorAll('.sheet-tab')[0].click();
     await window.officeRestoreState(state);
     return root.querySelector('.sheet-tab.active').textContent;
    });
    assert.equal(selected,'Second sheet','must restore selected worksheet');
    await page.evaluate(()=>document.getElementById('viewer').shadowRoot.querySelectorAll('.sheet-tab')[0].click());
    await page.waitForTimeout(300);
   }
   if(format==='docx'||format==='pptx') {
    const restored = await page.evaluate(async format => {
     const root=document.getElementById('viewer').shadowRoot;
     const scroller=root.querySelector(format==='docx'?'.docx-fit-viewer':'.file-viewer-web-content');
     scroller.scrollTop=150;
     window.officeCaptureState();
     const snapshot=JSON.parse(JSON.stringify(window.officeViewState));
     scroller.scrollTop=0;
     await window.officeRestoreState(snapshot);
     return scroller.scrollTop;
    },format);
    assert.ok(restored>100,format+' must restore scroll position');
    await page.evaluate(()=>{for(const r of window.officeRoots)for(const e of r.querySelectorAll('*'))e.scrollTop=0;});
   }
   }
   if(format==='pptx') {
    await page.locator('#reader-mode').click();
    await page.locator('#reader-next').click();
    assert.equal(await page.evaluate(()=>window.officeReadingInfo.position),2);
    await page.locator('#reader-thumbnails-toggle').click();
    assert.ok(await page.locator('.reader-thumbnail').count()>1);
    await page.locator('.reader-thumbnail').first().click();
    assert.equal(await page.evaluate(()=>window.officeReadingInfo.position),1);
    await page.locator('#reader-mode').click();
   }
   if(format==='rtf') assert.equal(await page.locator('#reader-navigation').isVisible(),false,'a text without pages needs no controls');
   else {
    if(!['xls','xlsx'].includes(format)) await page.locator('#reader-fit-page').click();
    // The controls slide away, so their state is awaited.
    await page.locator('#reader-hide-tools').click();
    await page.locator('#reader-navigation').waitFor({state:'hidden'});
    await page.locator('#reader-show-tools').click();
    await page.locator('#reader-navigation').waitFor({state:'visible'});
   }
   const shots = real ? path.dirname(inputFile) : path.join(root,'docs/screenshots');fs.mkdirSync(shots,{recursive:true});
   await page.screenshot({path:path.join(shots,'office-'+format+'.png')});
   await context.close();
  }
 } finally {await browser.close();}
})().catch(error=>{console.error(error);process.exitCode=1;});
