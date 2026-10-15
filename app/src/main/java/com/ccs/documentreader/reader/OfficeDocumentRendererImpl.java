// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader.reader;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.view.View;
import android.webkit.*;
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
  private int viewGeneration;
  private boolean requiresPageLayout;

  public interface FailureListener {
    void failed(String message);
  }

  private FailureListener failureListener;
  private Runnable chromeHidden, chromeShown, onReady;

  public void setReadyListener(Runnable listener) {
    onReady = listener;
  }

  public void setChromeCallbacks(Runnable hidden, Runnable shown) {
    chromeHidden = hidden;
    chromeShown = shown;
  }

  public void setFailureListener(FailureListener listener) {
    failureListener = listener;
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
        if (input == null) throw new IOException("Немає доступу до файла.");
        byte[] buffer = new byte[8192];
        long total = 0;
        int n;
        while ((n = input.read(buffer)) != -1) {
          total += n;
          if (total > INPUT_LIMIT) throw new IOException("Office-файл перевищує ліміт 256 МБ.");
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
      if ("ppt".equals(format) || "doc".equals(format) || requiresPageLayout) {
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
          if ("ppt".equals(format) || "doc".equals(format)) throw nativeError;
          requiresPageLayout = false;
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
      if (in.read(header) < 5) throw new IOException("Office-файл порожній або пошкоджений.");
    }
    if (header[0] == 'P' && header[1] == 'K') {
      String detected = null;
      long total = 0;
      int count = 0;
      byte[] buffer = new byte[8192];
      try (ZipInputStream zip = new ZipInputStream(new FileInputStream(local))) {
        ZipEntry entry;
        while ((entry = zip.getNextEntry()) != null) {
          if (++count > 4000) throw new IOException("Забагато частин у документі.");
          String path = entry.getName().replace('\\', '/');
          if (path.startsWith("/") || Arrays.asList(path.split("/")).contains(".."))
            throw new IOException("Небезпечний шлях у документі.");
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
              throw new IOException("Неоднозначна структура Office-документа.");
            detected = candidate;
          }
          int n;
          while ((n = zip.read(buffer)) != -1) {
            total += n;
            if (total > UNPACKED_LIMIT)
              throw new IOException("Розпакований документ перевищує 256 МБ.");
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
    throw new IOException(
        "Вміст не відповідає підтримуваному Office-формату або файл зашифрований.");
  }

  @Override
  public int pageCount() {
    return fixed == null ? 1 : fixed.pageCount();
  }

  @Override
  public void prepare(int page) {
    if (fixed != null) fixed.prepare(page);
  }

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
    web.setBackgroundColor(android.graphics.Color.parseColor(style.background()));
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
                config.put("dark", style.theme >= 2);
                config.put("background", style.background());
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
                }
              } catch (Exception ignored) {
              }
            } else if ("OFFICE_READY".equals(value)) {
              ready = true;
              if (onReady != null) onReady.run();
            } else if ("OFFICE_ERROR".equals(value) && failureListener != null)
              web.post(
                  () ->
                      failureListener.failed(
                          "Не вдалося відтворити Office-документ. Файл може бути пошкодженим,"
                              + " захищеним або містити непідтримувані елементи. Перевірте також"
                              + " оновлення Android System WebView."));
            return true;
          }
        });
    web.loadUrl("https://reader.invalid/office/index.html");
    return web;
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
  public void search(String query) {
    if (web != null && ready)
      web.evaluateJavascript("window.officeSearch(" + JSONObject.quote(query) + ")", null);
  }

  @Override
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
      throw new IOException("Не вдалося відкрити сторінки документа.", e);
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

  public void captureState() {
    if (web != null && ready) web.evaluateJavascript("window.officeCaptureState()", null);
  }

  @Override
  public int scroll() {
    captureState();
    return 0;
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
