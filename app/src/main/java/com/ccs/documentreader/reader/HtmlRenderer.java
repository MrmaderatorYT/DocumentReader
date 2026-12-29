// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader.reader;

import android.content.Context;
import android.net.Uri;
import android.os.Build;
import android.view.View;
import android.webkit.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Flowing text: every chapter is an HTML page that an offline WebView lays out. */
public class HtmlRenderer implements DocumentRenderer {
  public interface Listener {
    /** The chapter has been laid out and stands at the saved place. */
    void ready();

    /** A link leads to another chapter. */
    void open(int chapter, String fragment);

    /** A link has led from the given place to another one in this chapter. */
    void jumped(float from);

    /** The button at the end of the chapter. */
    void next();

    void tapped();

    void scrolled(int distance);

    /** The web engine was stopped by the system, usually because memory ran out. */
    void crashed();
  }

  private static final String HOST = "reader.invalid";
  private static final String NEXT = "next-chapter";

  protected List<String> pages = new ArrayList<>(), paths = new ArrayList<>();
  protected Map<String, byte[]> resources = new HashMap<>();
  protected int page;
  protected WebView web;

  /** Room for the bars that lie over the text, in density-independent pixels. */
  protected int top, bottom;

  private Listener listener;
  private float place;
  private int pixels = -1, systemZoom;
  private String fragment;

  /**
   * Loads the code of the web engine in the background, while the document itself is being opened.
   * Otherwise the first text would wait for one after the other.
   */
  public static void loadEngine() {
    if (Build.VERSION.SDK_INT < 28) return;
    new Thread(
            () -> {
              try {
                WebView.getWebViewClassLoader();
              } catch (RuntimeException | LinkageError unavailable) {
                // The first WebView will report the same problem.
              }
            },
            "web-engine")
        .start();
  }

  public void setListener(Listener value) {
    listener = value;
  }

  protected Listener listener() {
    return listener;
  }

  /** Where the next chapter opens: a share of its length or an element inside it. */
  public void openAt(float place, String fragment) {
    this.place = place;
    this.fragment = fragment;
    pixels = -1;
  }

  /** The place as earlier versions stored it. */
  public void openAtPixels(int y) {
    openAt(0, null);
    pixels = y;
  }

  /** The height of the bars in density-independent pixels. */
  public void setMargins(int top, int bottom) {
    this.top = top;
    this.bottom = bottom;
  }

  @Override
  public void open(Context c, Uri uri) throws Exception {
    pages.add("<div class='plain'>" + SafeFiles.escape(SafeFiles.text(c, uri)) + "</div>");
    paths.add("document.html");
  }

  @Override
  public int pageCount() {
    return pages.size();
  }

  @Override
  public void prepare(int p) {
    page = p;
  }

  /** Whether lines may be longer than comfortable reading width, as in tables. */
  protected boolean wide() {
    return false;
  }

  protected InputStream resource(String path) throws IOException {
    byte[] bytes = resources.get(path);
    return bytes == null ? null : new ByteArrayInputStream(bytes);
  }

  @Override
  public View createView(Context c, ReaderStyle style) {
    ChapterView view = new ChapterView(c);
    web = view;
    int shown = page, oldPlace = pixels;
    float target = place;
    String anchor = fragment, css = css(style);
    WebSettings s = view.getSettings();
    s.setJavaScriptEnabled(false);
    s.setAllowFileAccess(false);
    s.setAllowContentAccess(false);
    s.setBlockNetworkLoads(true);
    s.setBuiltInZoomControls(true);
    s.setDisplayZoomControls(false);
    // With a keyboard, the page would otherwise jump to its first link whenever it gets the focus.
    s.setNeedInitialFocus(false);
    systemZoom = s.getTextZoom();
    applySize(style);
    view.setBackgroundColor(style.paper);
    view.setListener(
        new ChapterView.Listener() {
          @Override
          public void tapped() {
            if (listener != null && web == view) listener.tapped();
          }

          @Override
          public void scrolled(int distance) {
            if (listener != null && web == view) listener.scrolled(distance);
          }
        });
    view.setWebViewClient(
        new WebViewClient() {
          private boolean finished;

          @Override
          public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
            return follow(r.getUrl());
          }

          @Override
          public boolean shouldOverrideUrlLoading(WebView v, String u) {
            return follow(Uri.parse(u));
          }

          @Override
          public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
            // This is a background thread: the chapter is unpacked and put together here.
            if (r.isForMainFrame())
              return response(
                  "text/html",
                  new ByteArrayInputStream(document(css, shown).getBytes(StandardCharsets.UTF_8)));
            Uri u = r.getUrl();
            InputStream data = null;
            if (HOST.equals(u.getHost()) && u.getPath() != null && u.getPath().length() > 1)
              try {
                data = resource(u.getPath().substring(1));
              } catch (IOException damaged) {
                // The text stays readable without this picture or style sheet.
              }
            return response(
                mime(u.getPath()), data == null ? new ByteArrayInputStream(new byte[0]) : data);
          }

          @Override
          public void onPageFinished(WebView v, String url) {
            if (finished) return;
            finished = true;
            afterLayout(
                view,
                () -> {
                  if (anchor == null)
                    if (oldPlace >= 0) view.scrollTo(0, oldPlace);
                    else view.scrollToPlace(target);
                  if (listener != null && web == view) listener.ready();
                });
          }

          @Override
          public void doUpdateVisitedHistory(WebView v, String url, boolean isReload) {
            // The web engine follows links inside the chapter without asking and reports it here.
            if (finished)
              afterLayout(
                  view,
                  () -> {
                    if (listener != null && web == view) listener.jumped(view.before());
                  });
          }

          @Override
          public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail detail) {
            if (listener != null && web == view) listener.crashed();
            return true;
          }
        });
    view.loadUrl(address(paths.get(shown), anchor));
    return view;
  }

  private static void afterLayout(WebView view, Runnable action) {
    view.postVisualStateCallback(
        0,
        new WebView.VisualStateCallback() {
          @Override
          public void onComplete(long id) {
            action.run();
          }
        });
  }

  private static WebResourceResponse response(String mime, InputStream data) {
    return new WebResourceResponse(mime, "UTF-8", data);
  }

  private static String address(String path, String fragment) {
    return new Uri.Builder()
        .scheme("https")
        .authority(HOST)
        .path("/" + path)
        .fragment(fragment)
        .build()
        .toString();
  }

  private static String mime(String path) {
    String extension =
        path == null ? "" : path.substring(path.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
    switch (extension) {
      case "css":
        return "text/css";
      case "svg":
        return "image/svg+xml";
      case "ttf":
      case "otf":
      case "woff":
      case "woff2":
        return "font/" + extension;
      default:
        String known = MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension);
        return known == null ? "application/octet-stream" : known;
    }
  }

  private boolean follow(Uri uri) {
    if (!"https".equals(uri.getScheme()) || !HOST.equals(uri.getHost()) || uri.getPath() == null)
      return true;
    if (listener == null || uri.getPath().isEmpty()) return true;
    String path = uri.getPath().substring(1);
    int target = paths.indexOf(path);
    if (path.equals(NEXT)) listener.next();
    else if (target == page) {
      if (uri.getFragment() != null) return false;
      listener.jumped(place());
      moveTo(0);
    } else if (target >= 0) listener.open(target, uri.getFragment());
    return true;
  }

  /** The chapter with the reader's own look in front of it. */
  private String document(String css, int chapter) {
    StringBuilder html = new StringBuilder();
    html.append("<!DOCTYPE html><meta charset='utf-8'>")
        .append("<meta name='viewport' content='width=device-width,initial-scale=1'>")
        .append("<meta http-equiv='Content-Security-Policy' content=\"default-src 'none'; img-src")
        .append(" https://reader.invalid data:; style-src 'unsafe-inline' https://reader.invalid;")
        .append(" font-src https://reader.invalid;\"><style>")
        .append(css)
        .append("</style>")
        .append(pages.get(chapter));
    if (chapter + 1 < pageCount())
      html.append("<a class='reader-next' href='")
          .append(address(NEXT, null))
          .append("'>Next chapter</a>");
    return html.toString();
  }

  private String css(ReaderStyle s) {
    String paper = ReaderStyle.css(s.paper), ink = ReaderStyle.css(s.ink);
    String accent = ReaderStyle.css(s.accent), line = "rgba(128,128,128,.45)";
    StringBuilder css = new StringBuilder();
    css.append(":root{color-scheme:").append(s.dark() ? "dark" : "light").append("}")
        .append("html{background:").append(paper)
        .append(";scroll-padding-top:").append(top + 16).append("px}")
        .append("body{box-sizing:border-box;font-size:").append(ReaderStyle.NORMAL)
        .append("px;font-family:sans-serif;overflow-wrap:anywhere;background:").append(paper)
        .append(";color:").append(ink)
        .append(";max-width:").append(wide() ? "none" : "760px")
        .append(";margin:0 auto!important;padding:").append(top + 20).append("px 24px ")
        .append(bottom + 32).append("px!important;line-height:").append(s.spacing)
        .append("!important}body *{line-height:inherit!important}")
        .append("body h1,body h2,body h3,body h4{line-height:1.25!important}")
        .append("body sup,body sub{line-height:0!important}")
        .append("a{color:").append(accent).append("}")
        .append("img,svg{max-width:100%!important;height:auto!important}")
        .append("table{border-collapse:collapse;display:block;overflow:auto}")
        // Numbers and short words stay whole: a wide table is moved sideways instead.
        .append("td,th{border:1px solid ").append(line)
        .append(";padding:8px;overflow-wrap:break-word;max-width:18em}")
        .append("pre,.plain{white-space:pre-wrap}pre{font-family:monospace}")
        .append("blockquote{margin:16px 0 16px 24px}.poem{margin:16px 0 16px 24px}")
        .append(".poem p,.author{margin:0}.author{text-align:right;font-style:italic}")
        .append(".reader-next{display:block;margin:56px 0 0;padding:16px;text-align:center;")
        .append("border:1px solid;border-radius:16px;text-decoration:none!important}");
    if (s.theme != ReaderStyle.LIGHT) {
      // Colours chosen for white paper would be unreadable here, so the reader's own ones win.
      css.append("html,body{background:").append(paper).append("!important;color:").append(ink)
          .append("!important}body *{background:none!important;color:inherit!important;")
          .append("border-color:").append(line).append("!important;text-shadow:none!important}")
          .append("body a,body a *{color:").append(accent).append("!important}")
          .append("body mark{background:rgba(255,196,64,.35)!important}");
      // Drawings and formulas are often black on transparent ground.
      if (s.dark()) css.append("body img{background:#E4E9E2!important}");
    }
    css.append("body .key{color:").append(s.dark() ? "#C9A6F0" : "#7A4BB0").append("!important}")
        .append("body .number{color:").append(s.dark() ? "#7CD3BF" : "#1D7566")
        .append("!important}");
    if (!ReaderStyle.DOCUMENT_FONT.equals(s.font))
      css.append("body,body *{font-family:").append(s.font).append("!important}")
          .append("body pre,body pre *,body code{font-family:monospace!important}");
    if (s.justify)
      css.append("body p,body li,body .plain{text-align:justify!important;hyphens:auto}");
    return css.toString();
  }

  /** Changes the size of letters without loading the chapter again. */
  public void resize(ReaderStyle style) {
    if (!(web instanceof ChapterView)) return;
    ChapterView view = (ChapterView) web;
    float before = view.place();
    applySize(style);
    afterLayout(view, () -> view.scrollToPlace(before));
  }

  private void applySize(ReaderStyle style) {
    web.getSettings()
        .setTextZoom(Math.round(systemZoom * style.size / (float) ReaderStyle.NORMAL));
  }

  public float place() {
    return web instanceof ChapterView ? ((ChapterView) web).place() : 0;
  }

  /** Percent of the whole document. */
  public int percent() {
    float inChapter = web instanceof ChapterView ? ((ChapterView) web).progress() : 0;
    return Math.round((page + inChapter) * 100 / pageCount());
  }

  public void moveTo(float place) {
    if (web instanceof ChapterView) ((ChapterView) web).scrollToPlace(place);
  }

  /** The share of the chapter that one screen shows; 1 or more when nothing has to be scrolled. */
  public float screen() {
    return web instanceof ChapterView ? ((ChapterView) web).screen() : 1;
  }

  /** Scrolls by one screen. */
  public void turn(boolean forward) {
    if (web == null) return;
    if (forward) web.pageDown(false);
    else web.pageUp(false);
  }

  /** Marks all matches and reports how many there are. */
  public void search(String text, WebView.FindListener found) {
    if (web == null) return;
    web.setFindListener(found);
    if (text.isEmpty()) web.clearMatches();
    else web.findAllAsync(text);
  }

  public void searchNext(boolean forward) {
    if (web != null) web.findNext(forward);
  }

  public void clearSearch() {
    if (web != null) web.clearMatches();
  }

  @Override
  public void detach() {
    listener = null;
    web = null;
  }

  @Override
  public void close() {
    resources.clear();
  }
}
