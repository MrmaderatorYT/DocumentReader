// SPDX-License-Identifier: GPL-3.0-only
(() => {
  'use strict';
  const status = document.getElementById('status');
  let controller, lastState = '', stopped = false;
  const fail = () => {
    stopped = true;
    status.hidden = false;
    status.textContent = 'Не вдалося відтворити документ. Файл може бути пошкодженим, захищеним або містити непідтримувані елементи. Якщо WebView застарів, оновіть Android System WebView.';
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
  window.officeSearch = query => controller && controller.searchDocument(query);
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
    if (state.extra && state.extra.readerNavigation && window.officeRestoreNavigation) window.officeRestoreNavigation(state.extra.readerNavigation);
    window.officeCaptureState();
  };
  const timeout = setTimeout(fail, 90000);
  async function start() {
    const configResponse = await fetch('config.json');
    if (!configResponse.ok) throw new Error('config');
    const config = await configResponse.json();
    if (!['doc','docx','rtf','xls','xlsx','pptx'].includes(config.format)) throw new Error('format');
    document.body.style.background = config.background;
    document.body.style.color = config.dark ? '#ece6f0' : '#24212a';
    document.body.style.setProperty('--reader-background', config.background);
    const library = window.FlyfishFileViewerWebFull;
    library.setDefaultFullAssetBaseUrl(new URL('vendor/', location.href).href);
    const response = await fetch('document');
    if (!response.ok) throw new Error('document');
    const file = new File([await response.arrayBuffer()], 'document.' + config.format);
    controller = library.mountViewer(document.getElementById('viewer'), {
      file,
      options: {
        locale: 'en-US', messages: window.officeUkrainianMessages,
        theme: config.dark ? 'dark' : 'light',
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
          else if (config.format !== 'xlsx' && config.format !== 'xls') await controller.fitToView('width');
          console.info('OFFICE_READY');
          window.officeCaptureState();
        }
      }
    });
    window.officeController = controller;
    setInterval(window.officeCaptureState, 1000);
    setInterval(() => {
      if(!window.officeReady || stopped)return;
      const root=document.getElementById('viewer').shadowRoot;
      const error=root && root.querySelector('.excel-wrapper > .error, .pptx-viewer-shell > .pptx-error');
      if(error && error.textContent.trim() && getComputedStyle(error).display!=='none') fail();
    },1000);
  }
  start().catch(() => { clearTimeout(timeout); fail(); });
})();
