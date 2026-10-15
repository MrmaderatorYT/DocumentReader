// SPDX-License-Identifier: GPL-3.0-only
(() => {
 'use strict';
 window.officeInitNavigation = (controller, config) => {
  const root = document.getElementById('viewer').shadowRoot;
  const presentation = config.format === 'pptx', spreadsheet = /xlsx?/.test(config.format);
  const scroller = root.querySelector(presentation ? '.file-viewer-web-content' : '.docx-fit-viewer') || root.querySelector('.file-viewer-web-content');
  const pages = () => [...root.querySelectorAll(presentation ? '.flyfish-pptx-slide-slot' : '.docx-page-frame')];
  const strip = document.getElementById('reader-navigation'), count = document.getElementById('reader-position');
  const thumbPanel = document.getElementById('reader-thumbnails');
  let current = 0, mode = 'scroll', swipe, hidden = false, lastInfo = '';
  const style = document.createElement('style');
  style.textContent = '[hidden]{display:none!important}.file-viewer-web-toolbar{border-radius:0!important}.sheet-tab{min-height:48px!important;font-size:15px!important}.flyfish-pptx-slide-slot{animation:readerSlideIn 180ms ease-out}@keyframes readerSlideIn{from{opacity:.5;transform:translateX(12px)}to{opacity:1;transform:translateX(0)}}.pptx-slideshow-button{display:none!important}';
  root.append(style);
  document.getElementById('reader-thumbnails-toggle').hidden = !presentation;
  document.getElementById('reader-fit-page').hidden = spreadsheet;
  document.getElementById('reader-mode').hidden = !presentation;
  document.getElementById('reader-previous').hidden = spreadsheet;
  document.getElementById('reader-next').hidden = spreadsheet;
  document.getElementById('reader-sheet').hidden = !spreadsheet;
  function update() {
   const list = pages();
   if (mode === 'scroll' && list.length) {
    const top = scroller.getBoundingClientRect().top;
    let distance = Infinity;
    list.forEach((p, i) => {const d = Math.abs(p.getBoundingClientRect().top - top); if (d < distance) {distance = d; current = i;}});
   }
   const tabs = [...root.querySelectorAll('.sheet-tab')], sheet = tabs.findIndex(t => t.classList.contains('active'));
   const position = spreadsheet ? sheet + 1 : current + 1, total = spreadsheet ? tabs.length : list.length;
   count.textContent = spreadsheet ? (tabs[sheet]?.textContent || 'Аркуш') : total ? `${presentation ? 'Слайд' : 'Сторінка'} ${position} / ${total}` : 'Документ';
   const info = JSON.stringify({position:Math.max(1,position),total:Math.max(1,total),percent:total ? Math.round(position/total*100) : 0});
   window.officeReadingInfo = JSON.parse(info);
   if (info !== lastInfo) { lastInfo = info; console.info('OFFICE_INFO:' + info); }
   document.getElementById('reader-previous').disabled = current <= 0;
   document.getElementById('reader-next').disabled = current >= list.length - 1;
   thumbPanel.querySelectorAll('button').forEach((b,i) => b.setAttribute('aria-current', String(i === current)));
  }
  async function go(index) {
   const list = pages();
   current = Math.max(0, Math.min(list.length - 1, index));
   if (mode === 'slides') {list.forEach((p,i) => p.hidden = i !== current); scroller.scrollTop = 0;}
   else if (list[current]) {const host = scroller.getBoundingClientRect();scroller.scrollTo({top:scroller.scrollTop + list[current].getBoundingClientRect().top - host.top,behavior:'smooth'});}
   update(); window.officeCaptureState();
  }
  window.officeGoToPage = go;
  window.officeNavigationState = () => ({current,mode});
  window.officeRestoreNavigation = state => { if (!state) return; mode = state.mode === 'slides' && presentation ? 'slides' : 'scroll'; document.getElementById('reader-mode').textContent = mode === 'slides' ? 'Стрічка' : 'По слайдах'; current=Number(state.current)||0;if(mode==='slides')go(current);else {pages().forEach(p=>p.hidden=false);update();} };
  document.getElementById('reader-previous').onclick = () => go(current-1);
  document.getElementById('reader-next').onclick = () => go(current+1);
  count.onclick = () => {const panel = document.getElementById('reader-jump-panel');panel.hidden = !panel.hidden;const input=document.getElementById('reader-jump');input.max=String(pages().length);input.value=String(current+1);if(!panel.hidden)input.focus();};
  document.getElementById('reader-jump-form').onsubmit = event => {event.preventDefault(); const p=Number(document.getElementById('reader-jump').value);if(Number.isInteger(p)&&p>=1&&p<=pages().length){go(p-1);document.getElementById('reader-jump-panel').hidden=true;}};
  document.getElementById('reader-fit-width').onclick = () => controller.fitToView('width');
  document.getElementById('reader-fit-page').onclick = () => controller.fitToView('page');
  document.getElementById('reader-mode').onclick = () => {mode = mode==='slides'?'scroll':'slides';pages().forEach(p=>p.hidden=false);document.getElementById('reader-mode').textContent=mode==='slides'?'Стрічка':'По слайдах';go(current);};
  document.getElementById('reader-thumbnails-toggle').onclick = () => {
   thumbPanel.hidden = !thumbPanel.hidden;
   if (!thumbPanel.childElementCount) pages().forEach((page,index) => {
    const button=document.createElement('button');button.className='reader-thumbnail';button.setAttribute('aria-label','Слайд '+(index+1));
    const visual=page.querySelector('.slide');
    if(visual){const preview=visual.cloneNode(true);preview.querySelectorAll('[id]').forEach(e=>e.removeAttribute('id'));preview.style.transform='scale(0.12)';preview.style.transformOrigin='top left';preview.style.pointerEvents='none';const frame=document.createElement('div');frame.className='reader-thumbnail-image';const shadow=frame.attachShadow({mode:'open'});root.querySelectorAll('style').forEach(style=>shadow.append(style.cloneNode(true)));shadow.append(preview);button.append(frame);}
    const title=document.createElement('span');title.textContent=String(index+1);button.append(title);button.onclick=()=>{go(index);thumbPanel.hidden=true;};thumbPanel.append(button);
   });update();
  };
  document.getElementById('reader-sheet').onchange = event => {const tabs=root.querySelectorAll('.sheet-tab');if(tabs[event.target.selectedIndex])tabs[event.target.selectedIndex].click();setTimeout(update,100);};
  function sheets() {const select=document.getElementById('reader-sheet');const tabs=[...root.querySelectorAll('.sheet-tab')];if(select.options.length!==tabs.length){select.replaceChildren(...tabs.map(t=>{const option=document.createElement('option');option.textContent=t.textContent;return option;}));}select.selectedIndex=tabs.findIndex(t=>t.classList.contains('active'));}
  function chrome(value) {hidden=value;strip.hidden=hidden;document.getElementById('viewer').style.setProperty('height',hidden?'100%':'calc(100% - 60px)','important');document.getElementById('reader-show-tools').hidden=!hidden;root.querySelector('.file-viewer-web-toolbar').hidden=hidden;console.info(hidden?'OFFICE_CHROME_HIDE':'OFFICE_CHROME_SHOW');}
  document.getElementById('reader-hide-tools').onclick=()=>chrome(true);
  document.getElementById('reader-show-tools').onclick=()=>chrome(false);
  let scrollCount=0;scroller.addEventListener('scroll',()=>{update();if(++scrollCount>6&&!hidden)chrome(true);},{passive:true});
  root.addEventListener('pointerdown',event=>{if(event.pointerType==='touch')swipe={x:event.clientX,y:event.clientY,time:Date.now()};});
  root.addEventListener('pointerup',event=>{if(!swipe)return;const dx=event.clientX-swipe.x,dy=event.clientY-swipe.y; if(presentation&&mode==='slides'&&Date.now()-swipe.time<700&&Math.abs(dx)>70&&Math.abs(dx)>Math.abs(dy)*1.5)go(current+(dx<0?1:-1));swipe=null;});
  document.addEventListener('keydown',event=>{if(/INPUT|TEXTAREA|SELECT/.test(event.target.tagName))return;if(presentation&&['ArrowRight','ArrowLeft'].includes(event.key)){event.preventDefault();go(current+(event.key==='ArrowRight'?1:-1));}});
  setInterval(()=>{if(spreadsheet)sheets();update();},700);update();
 };
})();
