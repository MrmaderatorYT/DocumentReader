// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader.reader;

import android.content.*;
import android.net.Uri;
import android.view.*;
import android.webkit.*;
import java.io.*;
import java.util.*;

public class HtmlRenderer implements DocumentRenderer {
  protected List<String> pages = new ArrayList<>(), paths = new ArrayList<>();
  protected Map<String, byte[]> resources = new HashMap<>();
  protected int page;
  protected WebView web;
  private int restored;

  public interface ChapterListener {
    void open(int page);
  }

  private ChapterListener chapterRequested;

  public void setChapterRequested(ChapterListener callback) {
    chapterRequested = callback;
  }

  private boolean navigateLink(Uri uri) {
    if (!"https".equals(uri.getScheme())
        || !"reader.invalid".equals(uri.getHost())
        || uri.getPath() == null) return true;
    String path = uri.getPath().substring(1);
    if (path.equals(paths.get(page))) return false;
    int target = paths.indexOf(path);
    if (target >= 0 && chapterRequested != null) chapterRequested.open(target);
    return true;
  }

  public void open(Context c, Uri uri) throws Exception {
    pages.add("<pre>" + SafeFiles.escape(SafeFiles.text(c, uri)) + "</pre>");
    paths.add("document.html");
  }

  public int pageCount() {
    return pages.size();
  }

  public void prepare(int p) {
    page = p;
  }

  public View createView(Context c, ReaderStyle style) {
    web = new WebView(c);
    WebSettings s = web.getSettings();
    s.setJavaScriptEnabled(false);
    s.setAllowFileAccess(false);
    s.setAllowContentAccess(false);
    s.setBlockNetworkLoads(true);
    s.setBuiltInZoomControls(true);
    s.setDisplayZoomControls(false);
    web.setBackgroundColor(android.graphics.Color.parseColor(style.background()));
    web.setWebViewClient(
        new WebViewClient() {
          public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
            return navigateLink(r.getUrl());
          }

          public boolean shouldOverrideUrlLoading(WebView v, String u) {
            return navigateLink(Uri.parse(u));
          }

          public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
            Uri u = r.getUrl();
            byte[] bytes =
                "reader.invalid".equals(u.getHost())
                        && u.getPath() != null
                        && u.getPath().length() > 1
                    ? resources.get(u.getPath().substring(1))
                    : null;
            String ext = android.webkit.MimeTypeMap.getFileExtensionFromUrl(u.toString());
            String mime = android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
            if (r.isForMainFrame()) mime = "text/html";
            return new WebResourceResponse(
                mime == null ? "application/octet-stream" : mime,
                "UTF-8",
                new ByteArrayInputStream(bytes == null ? new byte[0] : bytes));
          }

          public void onPageFinished(WebView v, String url) {
            v.postDelayed(() -> v.scrollTo(0, restored), 100);
          }
        });
    String css =
        "<meta name='viewport' content='width=device-width,initial-scale=1'><meta"
            + " http-equiv='Content-Security-Policy' content=\"default-src 'none'; img-src"
            + " https://reader.invalid data:; style-src 'unsafe-inline' https://reader.invalid;"
            + " font-src"
            + " https://reader.invalid;\"><style>body{padding:24px;max-width:760px;margin:0"
            + " auto;background:"
            + style.background()
            + ";color:"
            + style.foreground()
            + ";font-size:"
            + style.size
            + "px;line-height:"
            + style.spacing
            + ";font-family:"
            + style.font
            + ";text-align:"
            + style.align
            + ";overflow-wrap:anywhere}img,svg{max-width:100%;height:auto}table{border-collapse:collapse;display:block;overflow:auto}td,th{border:1px"
            + " solid"
            + " #888;padding:8px}pre{white-space:pre-wrap;font-family:monospace}.key{color:#A279DA}.number{color:#268C7C}.section{margin:16px"
            + " 0;padding:12px;border:1px solid #888}</style>";
    // Serve the main page through the same offline interceptor as chapter assets.
    // Returning an empty response for the main URL can otherwise replace injected HTML.
    resources.put(
        paths.get(page), (css + pages.get(page)).getBytes(java.nio.charset.StandardCharsets.UTF_8));
    web.loadUrl("https://reader.invalid/" + paths.get(page));
    return web;
  }

  public void search(String q) {
    if (web != null) web.findAllAsync(q);
  }

  public int scroll() {
    return web == null ? 0 : web.getScrollY();
  }

  public void restoreScroll(int y) {
    restored = y;
  }

  public void close() {
    resources.clear();
    pages.clear();
  }
}
