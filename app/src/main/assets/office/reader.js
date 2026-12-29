// SPDX-License-Identifier: GPL-3.0-only
(() => {
  'use strict';
  const status = document.getElementById('status');
  let controller, lastState = '', stopped = false;
  const fail = () => {
    stopped = true;
    status.hidden = false;
    status.textContent = 'Could not show the document. The file may be damaged, protected or contain unsupported elements. If your WebView is old, update Android System WebView.';
    window.officeError = true;
    console.info('OFFICE_ERROR');
  };
  window.officeCaptureState = () => {
    if (!controller || stopped || !window.officeReady) return;
    const state = controller.getViewState();
    if (state) {
      const root = document.getElementById('viewer').shadowRoot;
      const host = root && root.querySelector('.file-viewer-web-content');
      if (host) state.extra = Object.assign({}, state.extra, {readerHostScroll:{top:host.scrollTop,left:host.scrollLeft}});
      const sheet = root && root.querySelector('.sheet-tab.active');
      if (window.officeNavigationState) state.extra = Object.assign({},state.extra,{readerNavigation:window.officeNavigationState()});
      if (sheet) state.extra = Object.assign({}, state.extra, {readerSheet:sheet.textContent});
      window.officeViewState = state;
      const value = JSON.stringify(state);
      if (value !== lastState) {
        lastState = value;
        console.info('OFFICE_STATE:' + value);
      }
    }
  };
  const reportSearch = state => console.info('OFFICE_SEARCH:' + JSON.stringify({
    index: state && state.total ? state.currentIndex + 1 : 0, total: state ? state.total : 0}));
  window.officeSearch = async query => {
    window.officeFinding = !!query;
    if (controller) reportSearch(await (query ? controller.searchDocument(query) : controller.clearDocumentSearch()));
  };
  window.officeSearchStep = async forward => {
    if (controller) reportSearch(await (forward ? controller.nextSearchResult() : controller.previousSearchResult()));
  };
  window.officeRestoreState = async state => {
    if (!controller) return;
    await controller.applyViewState(state);
    await new Promise(resolve => requestAnimationFrame(() => requestAnimationFrame(resolve)));
    const root = document.getElementById('viewer').shadowRoot;
    if (root && state.extra && state.extra.readerSheet) {
      const tab = [...root.querySelectorAll('.sheet-tab')].find(button => button.textContent === state.extra.readerSheet);
      if (tab && !tab.classList.contains('active')) tab.click();
    }
    const host = root && root.querySelector('.file-viewer-web-content');
    if (host && state.extra && state.extra.readerHostScroll) host.scrollTo(state.extra.readerHostScroll.left || 0,state.extra.readerHostScroll.top || 0);
    if (state.extra && state.extra.readerNavigation && window.officeRestoreNavigation) await window.officeRestoreNavigation(state.extra.readerNavigation);
    window.officeCaptureState();
  };
  // Reacts to what happens in the document; nothing runs while it is only being read.
  function watch(root) {
    let capture, check;
    const captureSoon = () => { clearTimeout(capture); capture = setTimeout(window.officeCaptureState, 400); };
    const checkSoon = () => {
      if (check) return;
      check = setTimeout(() => {
        check = 0;
        if (!window.officeReady || stopped) return;
        const error = root.querySelector('.excel-wrapper > .error, .pptx-viewer-shell > .pptx-error');
        if (error && error.textContent.trim() && getComputedStyle(error).display !== 'none') fail();
      }, 500);
    };
    // Scrolling does not leave the shadow tree, so it is watched there.
    root.addEventListener('scroll', captureSoon, {capture:true, passive:true});
    for (const type of ['pointerup','keyup','wheel','change'])
      document.addEventListener(type, captureSoon, {capture:true, passive:true});
    document.addEventListener('visibilitychange', window.officeCaptureState);
    new MutationObserver(checkSoon).observe(root, {childList:true, subtree:true, attributes:true, attributeFilter:['style','class','hidden']});
  }
  const timeout = setTimeout(fail, 90000);
  async function start() {
    const configResponse = await fetch('config.json');
    if (!configResponse.ok) throw new Error('config');
    const config = await configResponse.json();
    if (!['doc','docx','rtf','xls','xlsx','pptx'].includes(config.format)) throw new Error('format');
    const colours = {background:config.background, ink:config.foreground, accent:config.accent,
      surface:config.surface, desk:config.desk, line:config.line};
    for (const name in colours) if (colours[name]) document.documentElement.style.setProperty('--reader-' + name, colours[name]);
    // How far a white table is inverted to reach the dark paper.
    const paper = parseInt(config.background.slice(1), 16);
    document.documentElement.style.setProperty('--reader-invert', String(1 - ((paper >> 16) + (paper >> 8 & 255) + (paper & 255)) / 765));
    window.officeSetMargins(config.top, config.bottom, config.cutout);
    const library = window.FlyfishFileViewerWebFull;
    library.setDefaultFullAssetBaseUrl(new URL('vendor/', location.href).href);
    const response = await fetch('document');
    if (!response.ok) throw new Error('document');
    const file = new File([await response.arrayBuffer()], 'document.' + config.format);
    const viewer = document.getElementById('viewer'), spreadsheet = /^xlsx?$/.test(config.format);
    viewer.classList.toggle('night', !!config.dark);
    controller = library.mountViewer(viewer, {
      file,
      options: {
        locale: 'en-US', messages: window.officeMessages,
        // Slides bring their own background, and a dark table is made from the light one.
        theme: config.dark && /^(docx|rtf)$/.test(config.format) ? 'dark' : 'light',
        toolbar: { download:false, print:false, exportHtml:false, zoom:true, search:true, theme:false,
          permissions:{download:false,print:false,exportHtml:false}, position:'bottom-right' },
        docx: { worker:true, workerUrl:new URL('vendor/vendor/docx/docx.worker.js',location.href).href,
          workerJsZipUrl:new URL('vendor/vendor/docx/jszip.min.js',location.href).href,
          visualPagination:true, awaitLayout:true, externalLinkPolicy:'block', externalResourcePolicy:'block' },
        spreadsheet: { worker:'auto', workerUrl:new URL('vendor/vendor/xlsx/sheet.worker.js',location.href).href },
        presentation: { workerUrl:new URL('vendor/vendor/pptx/pptx.worker.js',location.href).href, workerType:'classic' }
      },
      onStateChange: async state => {
        if (stopped) return;
        if (state.error) { clearTimeout(timeout); fail(); return; }
        if (state.ready && !window.officeReady) {
          window.officeReady = true;
          clearTimeout(timeout);
          status.hidden = true;
          window.officeInitNavigation(controller,config);
          if (config.viewState) await window.officeRestoreState(config.viewState);
          else if (!spreadsheet) await window.officeFit(config.format === 'pptx');
          console.info('OFFICE_READY');
          window.officeCaptureState();
        }
      }
    });
    window.officeController = controller;
    window.officeDress(viewer.shadowRoot);
    watch(viewer.shadowRoot);
  }
  start().catch(() => { clearTimeout(timeout); fail(); });
})();
