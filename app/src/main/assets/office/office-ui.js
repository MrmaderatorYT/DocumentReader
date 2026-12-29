// SPDX-License-Identifier: GPL-3.0-only
// The reader's own look and controls around the document viewer.
(() => {
  'use strict';
  const el = id => document.getElementById('reader-' + id);

  // The viewer draws in a shadow tree. Page styles do not reach it, custom properties do.
  const LOOK = `
[hidden]{display:none!important}
.file-viewer-web-toolbar,.loading,.pptx-loading,.pptx-slideshow-button,.excel-wrapper .summary{display:none!important}
.file-viewer-web-shell{--file-viewer-render-surface-background:var(--reader-desk);background:none!important;color:var(--reader-ink)!important}
.file-viewer-web-content{background:none!important}

.docx-fit-viewer .docx-wrapper{padding:calc(var(--reader-top) + 12px) 0 calc(var(--reader-bottom) + var(--reader-strip) + 12px)!important}
.docx-fit-viewer .docx-page-frame{margin-bottom:12px}
.docx-fit-viewer .docx-page-frame>section.docx,.docx-fit-viewer .docx-flow-frame>section.docx,
.docx-fit-viewer[data-docx-dark-mode='true'] .docx-page-frame>section.docx,.docx-fit-viewer[data-docx-dark-mode='true'] .docx-flow-frame>section.docx{background:var(--reader-background)!important;box-shadow:none;outline:1px solid var(--reader-line)}

.pptx-viewer-shell{padding:calc(var(--reader-top) + 12px) 12px calc(var(--reader-bottom) + var(--reader-strip) + 12px)!important;background:none!important}
.flyfish-pptx-slide-slot{animation:reader-slide .18s ease-out}
@keyframes reader-slide{from{opacity:.5;transform:translateX(12px)}to{opacity:1;transform:none}}

.flyfish-rtf-viewer{padding:var(--reader-top) 0 var(--reader-bottom)!important;overflow:visible!important;background:none!important}
.flyfish-rtf-paper{padding:32px 24px!important;border:0!important;box-shadow:none!important;background:var(--reader-background)!important;color:var(--reader-ink)!important}

.excel-wrapper,.excel-wrapper .table-wrapper{background:var(--reader-background)!important;color:var(--reader-ink)!important}
.excel-wrapper .e-virt-table-stage{border:0!important;border-radius:0!important}
.excel-wrapper .e-virt-table-container{mix-blend-mode:multiply}
/* Cells often have black letters of their own. An inverted light table keeps every contrast. */
:host(.night) .excel-wrapper .e-virt-table-container{mix-blend-mode:lighten;filter:invert(var(--reader-invert)) hue-rotate(180deg)}
.excel-wrapper .toolbar{padding:4px 8px!important;background:var(--reader-surface)!important;border-color:var(--reader-line)!important}
:host(.one-sheet) .excel-wrapper .toolbar{display:none!important}
.excel-wrapper .sheet-tab{min-height:48px!important;padding:0 16px!important;border-radius:24px!important;border-color:transparent!important;background:none!important;color:inherit!important;font-size:15px!important}
.excel-wrapper .sheet-tab.active{background:#8883!important;color:var(--reader-accent)!important}
@media (prefers-reduced-motion:reduce){*{animation:none!important}}`;

  window.officeDress = root => {
    const style = document.createElement('style');
    style.textContent = LOOK;
    root.append(style);
  };

  /** Room for the app's bars, which lie over the document. */
  window.officeSetMargins = (top, bottom, cutout) => {
    const room = document.documentElement.style;
    room.setProperty('--reader-top', (top || 0) + 'px');
    room.setProperty('--reader-bottom', (bottom || 0) + 'px');
    room.setProperty('--reader-cutout', (cutout || 0) + 'px');
  };

  window.officeInitNavigation = (controller, config) => {
    const host = document.getElementById('viewer'), root = host.shadowRoot;
    const presentation = config.format === 'pptx', spreadsheet = /^xlsx?$/.test(config.format);
    const scroller = root.querySelector('.docx-fit-viewer') || root.querySelector('.file-viewer-web-content');
    const pages = () => [...root.querySelectorAll(presentation ? '.flyfish-pptx-slide-slot' : '.docx-page-frame')];
    const tabs = () => [...root.querySelectorAll('.sheet-tab')];
    // The viewer's getZoomState() stays one step behind on slides, its view state does not.
    const zoom = () => (controller.getViewState() || {}).zoom || controller.getZoomState() || {};
    const strip = el('navigation'), count = el('position'), thumbnails = el('thumbnails'), jump = el('jump-panel');
    let current = 0, mode = 'scroll', hidden = false, lastInfo = '';
    // After a jump the wanted page stays current until the document is scrolled by hand.
    let aimed = false;
    // The fit chosen last, 'width' or 'page', until the scale is changed by hand.
    let fitting = '';

    // ---- Position ----

    const height = name => parseFloat(getComputedStyle(document.documentElement).getPropertyValue('--reader-' + name)) || 0;
    const atEnd = () => scroller.scrollTop + scroller.clientHeight >= scroller.scrollHeight - 2;

    /** The page that shows the most of itself; of several whole ones the first. */
    function visiblePage(list) {
      const top = height('top'), bottom = innerHeight - height('bottom');
      if (scroller.scrollTop > 0 && atEnd()) return list.length - 1;
      let best = current, most = 0;
      list.forEach((page, i) => {
        const box = page.getBoundingClientRect();
        const share = (Math.min(box.bottom, bottom) - Math.max(box.top, top)) / Math.min(box.height, bottom - top);
        if (share > most + .01) { most = share; best = i; }
      });
      return best;
    }

    function update() {
      const list = pages(), sheets = tabs();
      if (mode === 'scroll' && list.length && !aimed) current = visiblePage(list);
      const sheet = sheets.findIndex(tab => tab.classList.contains('active'));
      const position = spreadsheet ? sheet + 1 : current + 1, total = spreadsheet ? sheets.length : list.length;
      if (spreadsheet) {
        const select = el('sheet');
        if (select.options.length !== sheets.length) select.replaceChildren(...sheets.map(tab => new Option(tab.textContent)));
        select.selectedIndex = sheet;
        select.hidden = sheets.length < 6;
        host.classList.toggle('one-sheet', sheets.length < 2);
      } else {
        count.textContent = position + ' / ' + total;
        count.setAttribute('aria-label', `${presentation ? 'Slide' : 'Page'} ${position} of ${total}. Go to another one`);
        el('previous').disabled = current <= 0;
        el('next').disabled = current >= list.length - 1;
        thumbnails.querySelectorAll('button').forEach((button, i) => button.setAttribute('aria-current', String(i === current)));
      }
      const scale = zoom();
      el('zoom').textContent = Math.round((scale.scale || 1) * 100) + ' %';
      el('zoom-in').disabled = !scale.canZoomIn;
      el('zoom-out').disabled = !scale.canZoomOut;
      const percent = !total ? (atEnd() ? 100 : Math.round(scroller.scrollTop / scroller.scrollHeight * 100))
        : !spreadsheet && mode === 'scroll' && atEnd() ? 100 : Math.round(position / total * 100);
      const info = JSON.stringify({position:Math.max(1, position), total:Math.max(1, total), percent});
      window.officeReadingInfo = JSON.parse(info);
      if (info !== lastInfo) { lastInfo = info; console.info('OFFICE_INFO:' + info); }
    }
    let pending = 0;
    const updateSoon = () => { if (!pending) pending = setTimeout(() => { pending = 0; update(); }, 120); };

    function go(index, smooth = true) {
      const list = pages();
      current = Math.max(0, Math.min(list.length - 1, index));
      aimed = true;
      if (mode === 'slides') { list.forEach((page, i) => page.hidden = i !== current); scroller.scrollTop = 0; }
      else if (list[current]) scroller.scrollTo({
        top:scroller.scrollTop + list[current].getBoundingClientRect().top - scroller.getBoundingClientRect().top - height('top') - 12,
        behavior:smooth ? 'smooth' : 'auto'});
      update();
      window.officeCaptureState();
    }
    function setMode(value) {
      mode = value;
      el('mode').textContent = mode === 'slides' ? 'Scroll' : 'One by one';
      pages().forEach(page => page.hidden = false);
    }
    window.officeGoToPage = go;
    window.officeNavigationState = () => ({current, mode, fitting});
    window.officeRestoreNavigation = state => {
      if (!state) return;
      setMode(state.mode === 'slides' && presentation ? 'slides' : 'scroll');
      if (mode === 'slides') go(Number(state.current) || 0); else { aimed = false; update(); }
      // The window may have another size now, for example after the screen was turned.
      if (state.fitting) return refit(state.fitting === 'page');
    };

    // ---- Scale ----

    /** Changes the scale so that the place under the point does not move. */
    async function keepPlace(x, y, change) {
      let page, before, nearest = Infinity;
      for (const candidate of pages()) {
        const box = candidate.getBoundingClientRect();
        const distance = candidate.hidden ? Infinity : Math.max(box.top - y, y - box.bottom, 0);
        if (distance < nearest) { nearest = distance; page = candidate; before = box; }
      }
      await change();
      // Slides take their new size only in the next frame.
      if (page && page.getBoundingClientRect().height === before.height) await new Promise(done => requestAnimationFrame(done));
      if (page) {
        const after = page.getBoundingClientRect();
        scroller.scrollLeft += after.left + after.width * (x - before.left) / before.width - x;
        scroller.scrollTop += after.top + after.height * (y - before.top) / before.height - y;
      }
      aimed = true;
      updateSoon();
      window.officeCaptureState();
    }
    const limit = scale => Math.max(zoom().minScale || .25, Math.min(zoom().maxScale || 3, scale));
    const inMiddle = change => keepPlace(innerWidth / 2, innerHeight / 2, change);
    const manual = change => { fitting = ''; return change(); };
    const zoomTo = (scale, x, y) => keepPlace(x, y, () => manual(() => controller.applyViewState({scale:limit(scale)})));
    /** Makes the current page as wide as the window or, if asked, visible as a whole. */
    async function fit(whole) {
      fitting = whole ? 'page' : 'width';
      const page = pages()[current];
      if (!page) return controller.fitToView('width');
      const box = (page.querySelector('section.docx,.slide') || page).getBoundingClientRect();
      const room = innerHeight - height('top') - height('bottom') - strip.clientHeight - 24;
      const by = Math.min((scroller.clientWidth - (presentation ? 24 : 0)) / box.width, whole ? room / box.height : Infinity);
      if (by > .999 && by < 1.02) return;
      // Rounded down: a page a few pixels wider than the window would sway under the finger.
      return controller.applyViewState({scale:limit(Math.floor(zoom().scale * by * 100 + .01) / 100)});
    }
    window.officeFit = fit;
    /** What is in the middle of the window stays there; a single slide is shown from its beginning. */
    const refit = whole => mode === 'slides' ? fit(whole).then(() => go(current, false)) : inMiddle(() => fit(whole));
    el('zoom-in').onclick = () => inMiddle(() => manual(() => controller.zoomIn()));
    el('zoom-out').onclick = () => inMiddle(() => manual(() => controller.zoomOut()));
    el('zoom').onclick = () => inMiddle(() => manual(() => controller.resetZoom()));
    el('fit-width').onclick = () => refit(false);
    el('fit-page').onclick = () => fit(true).then(() => go(current, false));

    // Where the finger was put down to read on, see "Bars".
    let start = null;

    // Two fingers stretch the picture at once; the document takes the new scale when they lift.
    let pinch = null;
    const apart = touches => Math.hypot(touches[0].clientX - touches[1].clientX, touches[0].clientY - touches[1].clientY);
    root.addEventListener('touchstart', event => {
      if (event.touches.length !== 2 || !zoom().canZoomIn && !zoom().canZoomOut) return;
      const [a, b] = event.touches, x = (a.clientX + b.clientX) / 2, y = (a.clientY + b.clientY) / 2;
      const picture = root.querySelector('.docx-wrapper, .pptx-render-surface, .table-host');
      if (!picture) return;
      event.stopPropagation();
      const box = picture.getBoundingClientRect();
      picture.style.transformOrigin = `${x - box.left}px ${y - box.top}px`;
      pinch = {picture, x, y, from:apart(event.touches), scale:zoom().scale, by:1};
    }, {capture:true, passive:true});
    root.addEventListener('touchmove', event => {
      if (!pinch) return;
      if (event.cancelable) event.preventDefault();
      event.stopPropagation();
      if (event.touches.length < 2) return;
      pinch.by = limit(pinch.scale * apart(event.touches) / pinch.from) / pinch.scale;
      pinch.picture.style.transform = `scale(${pinch.by})`;
    }, {capture:true, passive:false});
    const lifted = event => {
      if (!pinch || event.touches.length > 1) return;
      const {picture, x, y, scale, by} = pinch;
      pinch = start = null;
      picture.style.transform = picture.style.transformOrigin = '';
      if (Math.abs(by - 1) > .02) zoomTo(scale * by, x, y);
    };
    root.addEventListener('touchend', lifted, {capture:true});
    root.addEventListener('touchcancel', lifted, {capture:true});

    // ---- Bars ----

    /** Shows one of the panels over the document, or none; the back button closes it. */
    function open(panel) {
      const before = !thumbnails.hidden || !jump.hidden;
      for (const other of [thumbnails, jump]) other.hidden = other !== panel;
      if (before !== !!panel) console.info('OFFICE_PANEL:' + !!panel);
    }
    window.officeClosePanels = () => open(null);
    function chrome(value) {
      if (value === hidden) return;
      hidden = value;
      document.body.classList.toggle('bare', hidden);
      el('show-tools').hidden = !hidden;
      open(null);
      console.info(hidden ? 'OFFICE_CHROME_HIDE' : 'OFFICE_CHROME_SHOW');
    }
    window.officeShowControls = visible => chrome(!visible);
    el('hide-tools').onclick = () => chrome(true);
    el('show-tools').onclick = () => chrome(false);

    // Pages can be tapped: once for the bars, twice for a closer look. In a table a tap selects.
    let tapped = 0, single = 0;
    root.addEventListener('click', event => {
      if (spreadsheet || window.officeFinding || event.target.closest('a,button,input,select,textarea')) return;
      const selection = root.getSelection ? root.getSelection() : getSelection();
      if (selection && String(selection)) return;
      clearTimeout(single);
      if (event.timeStamp - tapped > 280 || !zoom().canZoomIn) {
        tapped = event.timeStamp;
        single = setTimeout(() => chrome(!hidden), zoom().canZoomIn ? 280 : 0);
        return;
      }
      tapped = 0;
      const page = pages()[current], close = page && page.getBoundingClientRect().width > scroller.clientWidth * 1.1;
      if (close) keepPlace(event.clientX, event.clientY, () => fit(false));
      else zoomTo(zoom().scale * 2, event.clientX, event.clientY);
    });

    // Reading on hides the bars.
    let swipe = null;
    const byHand = () => { aimed = false; start = scroller.scrollTop; };
    root.addEventListener('touchstart', byHand, {capture:true, passive:true});
    root.addEventListener('wheel', byHand, {capture:true, passive:true});
    scroller.addEventListener('scroll', () => {
      updateSoon();
      if (start === null || hidden || spreadsheet || window.officeFinding || scroller.scrollTop - start <= 72) return;
      start = null;
      chrome(true);
    }, {passive:true});

    // ---- Slides, sheets and keys ----

    root.addEventListener('pointerdown', event => { if (event.pointerType === 'touch') swipe = {x:event.clientX, y:event.clientY, time:Date.now()}; });
    root.addEventListener('pointerup', event => {
      if (!swipe) return;
      const dx = event.clientX - swipe.x, dy = event.clientY - swipe.y;
      if (presentation && mode === 'slides' && Date.now() - swipe.time < 700 && Math.abs(dx) > 70 && Math.abs(dx) > Math.abs(dy) * 1.5) go(current + (dx < 0 ? 1 : -1));
      swipe = null;
    });
    document.addEventListener('keydown', event => {
      if (!presentation || !['ArrowRight', 'ArrowLeft'].includes(event.key) || /INPUT|TEXTAREA|SELECT/.test(event.target.tagName)) return;
      event.preventDefault();
      go(current + (event.key === 'ArrowRight' ? 1 : -1));
    });
    el('previous').onclick = () => go(current - 1);
    el('next').onclick = () => go(current + 1);
    count.onclick = () => {
      open(jump.hidden ? jump : null);
      const input = el('jump');
      input.max = String(pages().length);
      input.value = String(current + 1);
      if (!jump.hidden) { input.focus(); input.select(); }
    };
    el('jump-form').onsubmit = event => {
      event.preventDefault();
      const page = Number(el('jump').value);
      if (!Number.isInteger(page) || page < 1 || page > pages().length) return;
      el('jump').blur();
      open(null);
      go(page - 1);
    };
    el('mode').onclick = () => { setMode(mode === 'slides' ? 'scroll' : 'slides'); go(current); };
    el('thumbnails-toggle').onclick = () => {
      open(thumbnails.hidden ? thumbnails : null);
      const list = pages();
      for (let i = thumbnails.childElementCount; i < list.length; i++) addThumbnail(list[i], i);
      update();
      if (thumbnails.children[current]) thumbnails.children[current].scrollIntoView({block:'nearest'});
    };
    function addThumbnail(page, index) {
      const button = document.createElement('button'), frame = document.createElement('div'), title = document.createElement('span');
      button.className = 'reader-thumbnail';
      button.setAttribute('aria-label', 'Slide ' + (index + 1));
      button.onclick = () => { open(null); go(index); };
      frame.className = 'reader-thumbnail-image';
      frame.page = page;
      title.textContent = String(index + 1);
      button.append(frame, title);
      thumbnails.append(button);
      const size = slideSize();
      frame.style.height = frame.clientWidth * size.height / size.width + 'px';
      seen.observe(frame);
    }
    const slideSize = () => {
      const slide = root.querySelector('.slide');
      return {width:slide && parseFloat(slide.style.width) || 960, height:slide && parseFloat(slide.style.height) || 540};
    };
    // Slides are copied only when their place comes into view.
    let looks;
    const seen = new IntersectionObserver(entries => {
      if (!looks) {
        looks = new CSSStyleSheet();
        looks.replaceSync([...root.querySelectorAll('style')].flatMap(style => [...style.sheet.cssRules]).map(rule => rule.cssText).join('\n'));
      }
      for (const {isIntersecting, target} of entries) {
        const slide = target.page.querySelector('.slide');
        if (!isIntersecting || !slide) continue;
        seen.unobserve(target);
        let copy = slide.cloneNode(true);
        copy.style.cssText += `;margin:0;transform:scale(${target.clientWidth / slideSize().width});transform-origin:top left`;
        // The viewer's styles depend on what is around a slide, so the surroundings come along without a box.
        for (let around = slide.parentElement; around; around = around.parentElement) {
          const shell = around.cloneNode(false);
          shell.style.setProperty('display', 'contents', 'important');
          shell.append(copy);
          copy = shell;
        }
        const shadow = target.attachShadow({mode:'open'});
        shadow.adoptedStyleSheets = [looks];
        shadow.append(copy);
      }
    }, {root:thumbnails, rootMargin:'50%'});
    el('sheet').onchange = event => { const tab = tabs()[event.target.selectedIndex]; if (tab) tab.click(); updateSoon(); };

    // ---- Start ----

    const paged = !spreadsheet && pages().length > 0;
    for (const id of ['previous', 'position', 'next', 'fit-page']) el(id).hidden = !paged;
    for (const id of ['mode', 'thumbnails-toggle']) el(id).hidden = !presentation;
    if (presentation) jump.querySelector('label').textContent = 'Slide number';
    el('sheet').hidden = true;
    document.body.classList.toggle('sheet', spreadsheet);
    // A text without pages is read like a book: it needs no strip.
    strip.hidden = !paged && !spreadsheet;
    if (strip.hidden) document.documentElement.style.setProperty('--reader-strip', '0px');
    if (config.bare) chrome(true);
    // Pages and sheet tabs appear gradually; nothing runs while the document stays the same.
    new MutationObserver(updateSoon).observe(root, {childList:true, subtree:true, attributes:true, attributeFilter:['class']});
    addEventListener('resize', updateSoon);
    updateSoon();
  };
})();
