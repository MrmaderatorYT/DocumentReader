// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader.reader;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.view.View;
import android.webkit.*;
import androidx.core.graphics.ColorUtils;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;
import org.json.JSONObject;

/** Local JS Office renderer. Original documents are never sent to a server. */
public final class OfficeDocumentRendererImpl extends HtmlRenderer {
  private static final int INPUT_LIMIT = 256 * 1024 * 1024;
  private static final int UNPACKED_LIMIT = 256 * 1024 * 1024;
  private final String requestedFormat;
  private File local;
  private String format;
  private SharedPreferences preferences;
  private String stateKey, viewState = "null";
  private boolean ready;
  private volatile PdfRendererImpl fixed;
  private File converted;
  private int viewGeneration, cutout;
  private boolean requiresPageLayout, bare;

  public interface FailureListener {
    void failed(String message);
  }

  public interface PanelListener {
    /** Page previews or the field for a page number lie over the document, or no longer do. */
    void changed(boolean open);
  }

  private FailureListener failureListener;
  private PanelListener panelListener;
  private Runnable chromeHidden, chromeShown, onReady, onMove;
  private WebView.FindListener found;

  public void setReadyListener(Runnable listener) {
    onReady = listener;
  }

  /** Called when the visible place of the document has changed. */
  public void setMoveListener(Runnable listener) {
    onMove = listener;
  }

  public void setChromeCallbacks(Runnable hidden, Runnable shown) {
    chromeHidden = hidden;
    chromeShown = shown;
  }

  public void setFailureListener(FailureListener listener) {
    failureListener = listener;
  }

  public void setPanelListener(PanelListener listener) {
    panelListener = listener;
  }

  public void closePanels() {
    if (web != null && ready) web.evaluateJavascript("window.officeClosePanels()", null);
  }

  /** The height of the bars, and of the camera cutout for the time when there are no bars. */
  public void setMargins(int top, int bottom, int cutout) {
    setMargins(top, bottom);
    this.cutout = cutout;
    if (web != null && ready)
      web.evaluateJavascript(
          "window.officeSetMargins(" + top + "," + bottom + "," + cutout + ")", null);
  }

  /** The viewer's own controls come and go together with the bars of the screen. */
  public void showControls(boolean visible) {
    bare = !visible;
    if (web != null && ready)
      web.evaluateJavascript("window.officeShowControls(" + visible + ")", null);
  }

  public OfficeDocumentRendererImpl(String format) {
    requestedFormat = format;
  }

  @Override
  public void open(Context context, Uri uri) throws Exception {
    preferences = context.getSharedPreferences("office-view-state", Context.MODE_PRIVATE);
    stateKey = uri.toString();
    viewState = preferences.getString(stateKey, "null");
    local = File.createTempFile("office-", ".document", context.getCacheDir());
    try {
      try (InputStream input = context.getContentResolver().openInputStream(uri);
          OutputStream output = new FileOutputStream(local)) {
        if (input == null) throw new ReaderException("There is no access to the file.");
        byte[] buffer = new byte[8192];
        long total = 0;
        int n;
        while ((n = input.read(buffer)) != -1) {
          total += n;
          if (total > INPUT_LIMIT) throw new ReaderException("The Office file is over the 256 MB limit.");
          output.write(buffer, 0, n);
        }
      }
      requiresPageLayout = local.length() > 24L * 1024 * 1024;
      format = detectFormat();
      if ("xls".equals(format)) {
        converted =
            ConvertedSpreadsheet.prepare(LibreOfficeConverter.convert(context, local, "xlsx"));
        format = "xlsx";
      }
      boolean onlyPages = "ppt".equals(format) || "doc".equals(format);
      if (onlyPages || requiresPageLayout && LibreOfficeConverter.isAvailable(context)) {
        File rendered = null;
        PdfRendererImpl initialized = new PdfRendererImpl();
        try {
          rendered = LibreOfficeConverter.toPdf(context, local);
          initialized.open(context, Uri.fromFile(rendered));
          if (converted != null) converted.delete();
          converted = rendered;
          fixed = initialized;
        } catch (Exception nativeError) {
          initialized.close();
          if (rendered != null) rendered.delete();
          if (onlyPages) throw nativeError;
        }
      }
    } catch (Exception error) {
      close();
      throw error;
    }
  }

  private String detectFormat() throws IOException {
    byte[] header = new byte[8];
    try (InputStream in = new FileInputStream(local)) {
      if (in.read(header) < 5) throw new ReaderException("The Office file is empty or damaged.");
    }
    if (header[0] == 'P' && header[1] == 'K') {
      String detected = null;
      long total = 0;
      int count = 0;
      byte[] buffer = new byte[8192];
      try (ZipInputStream zip = new ZipInputStream(new FileInputStream(local))) {
        ZipEntry entry;
        while ((entry = zip.getNextEntry()) != null) {
          if (++count > 4000) throw new ReaderException("The document has too many parts.");
          String path = entry.getName().replace('\\', '/');
          if (path.startsWith("/") || Arrays.asList(path.split("/")).contains(".."))
            throw new ReaderException("Unsafe path in the document.");
          if (path.toLowerCase(Locale.ROOT).matches(".*\\.(wmf|emf)")
              || path.startsWith("ppt/charts/")) requiresPageLayout = true;
          String candidate =
              "word/document.xml".equals(path)
                  ? "docx"
                  : "ppt/presentation.xml".equals(path)
                      ? "pptx"
                      : "xl/workbook.xml".equals(path) ? "xlsx" : null;
          if (candidate != null) {
            if (detected != null && !detected.equals(candidate))
              throw new ReaderException("The structure of the Office document is ambiguous.");
            detected = candidate;
          }
          int n;
          while ((n = zip.read(buffer)) != -1) {
            total += n;
            if (total > UNPACKED_LIMIT)
              throw new ReaderException("The unpacked document is over 256 MB.");
          }
        }
      }
      if (detected != null) return detected;
    }
    if (new String(header, StandardCharsets.US_ASCII).startsWith("{\\rtf")) return "rtf";
    byte[] compound = {
      (byte) 0xd0, (byte) 0xcf, 0x11, (byte) 0xe0, (byte) 0xa1, (byte) 0xb1, 0x1a, (byte) 0xe1
    };
    if (Arrays.equals(header, compound)) {
      return CompoundOfficeFormat.detect(local);
    }
    throw new ReaderException(
        "The content does not match a supported Office format, or the file is encrypted.");
  }

  @Override
  public int pageCount() {
    return fixed == null ? 1 : fixed.pageCount();
  }

  @Override
  public void prepare(int page) {
    if (fixed != null) fixed.prepare(page);
  }

  /** Pages exist only after a conversion; the interactive view scrolls through the document. */
  @Override
  public PageSource pages() {
    return fixed;
  }

  /** The scripts are the app's own viewer; it gets no access to files or to the network. */
  @SuppressLint("SetJavaScriptEnabled")
  @Override
  public View createView(Context context, ReaderStyle style) {
    if (fixed != null) return fixed.createView(context, style);
    ready = false;
    final int generation = ++viewGeneration;
    web = new WebView(context);
    WebSettings settings = web.getSettings();
    settings.setJavaScriptEnabled(true);
    settings.setDomStorageEnabled(false);
    settings.setAllowFileAccess(false);
    settings.setAllowContentAccess(false);
    settings.setBlockNetworkLoads(true);
    settings.setSupportMultipleWindows(false);
    settings.setJavaScriptCanOpenWindowsAutomatically(false);
    settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
    // Pages and tables have a scale of their own, a plain text is enlarged like a book.
    settings.setBuiltInZoomControls("rtf".equals(format));
    settings.setDisplayZoomControls(false);
    web.setBackgroundColor(style.paper);
    web.setWebViewClient(
        new WebViewClient() {
          @Override
          public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
            return true;
          }

          @Override
          public boolean shouldOverrideUrlLoading(WebView view, String url) {
            return true;
          }

          @Override
          public WebResourceResponse shouldInterceptRequest(
              WebView view, WebResourceRequest request) {
            Uri url = request.getUrl();
            try {
              if (!"https".equals(url.getScheme()) || !"reader.invalid".equals(url.getHost()))
                return blocked();
              String path = url.getPath();
              if ("/office/config.json".equals(path)) {
                JSONObject config = new JSONObject();
                config.put("format", format);
                config.put("dark", style.dark());
                config.put("background", ReaderStyle.css(style.paper));
                config.put("foreground", ReaderStyle.css(style.ink));
                config.put("accent", ReaderStyle.css(style.accent));
                config.put("surface", ReaderStyle.css(style.bar));
                config.put("desk", ReaderStyle.css(style.desk));
                config.put(
                    "line",
                    ReaderStyle.css(ColorUtils.compositeColors(style.line(), style.bar)));
                config.put("top", top);
                config.put("bottom", bottom);
                config.put("cutout", cutout);
                config.put("bare", bare);
                try {
                  config.put("viewState", new JSONObject(viewState));
                } catch (Exception ignored) {
                  config.put("viewState", JSONObject.NULL);
                }
                return response(
                    "application/json",
                    new ByteArrayInputStream(config.toString().getBytes(StandardCharsets.UTF_8)));
              }
              if ("/office/document".equals(path))
                return response(
                    "application/octet-stream",
                    new FileInputStream(converted != null && fixed == null ? converted : local));
              if (path == null
                  || !path.startsWith("/office/")
                  || path.contains("..")
                  || path.contains("\\")) return blocked();
              String extension = path.substring(path.lastIndexOf('.') + 1);
              String mime =
                  "js".equals(extension)
                      ? "application/javascript"
                      : "json".equals(extension)
                          ? "application/json"
                          : "css".equals(extension)
                              ? "text/css"
                              : "html".equals(extension) ? "text/html" : "application/octet-stream";
              return response(mime, context.getAssets().open(path.substring(1)));
            } catch (Exception ignored) {
              return blocked();
            }
          }

          @Override
          public void onPageFinished(WebView view, String url) {
            // An outdated engine does not understand the scripts and would stay silent.
            view.evaluateJavascript(
                "!!(window.officeSearch && window.officeInitNavigation)",
                started -> {
                  if (!"true".equals(started) && generation == viewGeneration) fail();
                });
          }

          @Override
          public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
            if (generation == viewGeneration && listener() != null) listener().crashed();
            return true;
          }
        });
    web.setWebChromeClient(
        new WebChromeClient() {
          @Override
          public boolean onConsoleMessage(ConsoleMessage message) {
            if (generation != viewGeneration
                || !("https://reader.invalid/office/reader.js".equals(message.sourceId())
                    || "https://reader.invalid/office/office-ui.js".equals(message.sourceId())))
              return true;
            String value = message.message();
            // No JavaScript-to-Java object bridge is exposed to document content.
            if ("OFFICE_CHROME_HIDE".equals(value) && chromeHidden != null) chromeHidden.run();
            else if ("OFFICE_CHROME_SHOW".equals(value) && chromeShown != null) chromeShown.run();
            else if (value.startsWith("OFFICE_PANEL:") && panelListener != null)
              panelListener.changed(value.endsWith("true"));
            else if (value.startsWith("OFFICE_INFO:")) {
              try {
                JSONObject info = new JSONObject(value.substring(12));
                int position = info.getInt("position"), total = info.getInt("total");
                context
                    .getSharedPreferences("reading-progress", 0)
                    .edit()
                    .putString(
                        stateKey, position + " / " + total + " · " + info.getInt("percent") + "%")
                    .apply();
              } catch (Exception ignored) {
              }
            } else if (value.startsWith("OFFICE_STATE:")) {
              try {
                String state = value.substring(13);
                if (state.length() < 16384) {
                  new JSONObject(state);
                  viewState = state;
                  preferences.edit().putString(stateKey, state).apply();
                  if (onMove != null) onMove.run();
                }
              } catch (Exception ignored) {
              }
            } else if (value.startsWith("OFFICE_SEARCH:")) {
              try {
                JSONObject result = new JSONObject(value.substring(14));
                if (found != null)
                  found.onFindResultReceived(
                      result.getInt("index") - 1, result.getInt("total"), true);
              } catch (Exception ignored) {
              }
            } else if ("OFFICE_READY".equals(value)) {
              ready = true;
              if (onReady != null) onReady.run();
            } else if ("OFFICE_ERROR".equals(value)) web.post(OfficeDocumentRendererImpl.this::fail);
            return true;
          }
        });
    web.loadUrl("https://reader.invalid/office/index.html");
    return web;
  }

  private void fail() {
    if (failureListener != null)
      failureListener.failed(
          "Could not show the Office document. The file may be damaged, protected or contain"
              + " unsupported elements. Also check for an update of Android System"
              + " WebView.");
  }

  private static WebResourceResponse response(String mime, InputStream stream) {
    Map<String, String> headers = new HashMap<>();
    headers.put("Cache-Control", "no-store");
    headers.put("X-Content-Type-Options", "nosniff");
    return new WebResourceResponse(mime, "UTF-8", 200, "OK", headers, stream);
  }

  private static WebResourceResponse blocked() {
    return new WebResourceResponse(
        "text/plain",
        "UTF-8",
        404,
        "Not Found",
        Collections.emptyMap(),
        new ByteArrayInputStream(new byte[0]));
  }

  @Override
  public void search(String query, WebView.FindListener listener) {
    found = listener;
    if (web != null && ready)
      web.evaluateJavascript("window.officeSearch(" + JSONObject.quote(query) + ")", null);
  }

  @Override
  public void searchNext(boolean forward) {
    if (web != null && ready)
      web.evaluateJavascript("window.officeSearchStep(" + forward + ")", null);
  }

  @Override
  public void clearSearch() {
    search("", null);
  }

  public android.graphics.Bitmap thumbnail(int page) {
    return fixed == null ? null : fixed.thumbnail(page);
  }

  public void enablePageLayout(Context context) throws IOException {
    if (fixed != null) return;
    File next = LibreOfficeConverter.toPdf(context, local);
    if (converted != null) converted.delete();
    converted = next;
    PdfRendererImpl initialized = new PdfRendererImpl();
    try {
      initialized.open(context, Uri.fromFile(converted));
      fixed = initialized;
    } catch (Exception e) {
      initialized.close();
      throw new ReaderException("Could not open the pages of the document.", e);
    }
  }

  public boolean isFixedLayout() {
    return fixed != null;
  }

  public boolean isReady() {
    return fixed != null || ready;
  }

  public String stateSnapshot() {
    return viewState;
  }

  public void restoreState(String snapshot) {
    try {
      String validated = new JSONObject(snapshot).toString();
      viewState = validated;
      preferences.edit().putString(stateKey, validated).apply();
      if (web != null && ready)
        web.evaluateJavascript("window.officeRestoreState(" + validated + ")", null);
    } catch (Exception ignored) {
    }
  }

  @Override
  public void detach() {
    super.detach();
    viewGeneration++;
    failureListener = null;
    panelListener = null;
    chromeHidden = chromeShown = onReady = onMove = null;
    found = null;
  }

  @Override
  public void close() {
    if (fixed != null) {
      fixed.close();
      fixed = null;
    }
    if (converted != null) {
      converted.delete();
      converted = null;
    }
    if (local != null) {
      local.delete();
      local = null;
    }
  }
}
