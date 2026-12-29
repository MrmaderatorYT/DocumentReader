// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader.reader;

import android.content.Context;
import android.net.Uri;
import java.util.*;
import java.util.regex.*;
import org.json.*;

public final class CodeViewerRendererImpl extends HtmlRenderer {
  private final String format;
  private int treeNodes;
  private final Set<Object> ancestors = Collections.newSetFromMap(new IdentityHashMap<>());

  public CodeViewerRendererImpl(String format) {
    this.format = format;
  }

  @Override
  protected boolean wide() {
    return format.equals("csv");
  }

  @Override
  public void open(Context c, Uri uri) throws Exception {
    String text = SafeFiles.text(c, uri);
    String html;
    if (format.equals("json")) {
      validateJsonDepth(text);
      JSONTokener tokener = new JSONTokener(text);
      Object obj = tokener.nextValue();
      if (tokener.nextClean() != 0) throw new ReaderException("There is extra data after the JSON.");
      String pretty =
          obj instanceof JSONObject
              ? ((JSONObject) obj).toString(2)
              : obj instanceof JSONArray ? ((JSONArray) obj).toString(2) : String.valueOf(obj);
      html =
          "<h2>JSON structure</h2>"
              + tree(obj, 0)
              + "<h2>Contents</h2><pre>"
              + highlight(pretty)
              + "</pre>";
    } else if (format.equals("yaml") || format.equals("yml")) {
      org.yaml.snakeyaml.LoaderOptions options = new org.yaml.snakeyaml.LoaderOptions();
      options.setMaxAliasesForCollections(30);
      options.setNestingDepthLimit(32);
      options.setCodePointLimit(2 * 1024 * 1024);
      options.setAllowDuplicateKeys(false);
      Object obj =
          new org.yaml.snakeyaml.Yaml(new org.yaml.snakeyaml.constructor.SafeConstructor(options))
              .load(text);
      html =
          "<h2>YAML structure</h2>"
              + yamlTree(obj, 0)
              + "<h2>Contents</h2><pre>"
              + highlight(text)
              + "</pre>";
    } else if (format.equals("csv")) html = csv(text);
    else html = "<pre>" + highlight(text) + "</pre>";
    pages.add(html);
    paths.add("data.html");
  }

  private String tree(Object obj, int depth) throws JSONException {
    if (depth > 32 || ++treeNodes > 10000) return "<p>The tree is limited to 10000 nodes</p>";
    if (obj instanceof JSONObject) {
      StringBuilder out = new StringBuilder("<ul>");
      JSONObject j = (JSONObject) obj;
      Iterator<String> keys = j.keys();
      while (keys.hasNext()) {
        String k = keys.next();
        out.append("<li><b>")
            .append(SafeFiles.escape(k))
            .append("</b>: ")
            .append(tree(j.get(k), depth + 1))
            .append("</li>");
      }
      return out.append("</ul>").toString();
    }
    if (obj instanceof JSONArray) {
      StringBuilder out = new StringBuilder("<ol>");
      JSONArray a = (JSONArray) obj;
      for (int i = 0; i < a.length(); i++)
        out.append("<li>").append(tree(a.get(i), depth + 1)).append("</li>");
      return out.append("</ol>").toString();
    }
    return SafeFiles.escape(String.valueOf(obj));
  }

  private String yamlTree(Object obj, int depth) {
    if (depth > 32 || ++treeNodes > 10000) return "…";
    if ((obj instanceof Map || obj instanceof List) && !ancestors.add(obj))
      return "[circular reference]";
    if (obj instanceof Map) {
      StringBuilder b = new StringBuilder("<ul>");
      for (Object key : ((Map<?, ?>) obj).keySet())
        b.append("<li><b>")
            .append(SafeFiles.escape(String.valueOf(key)))
            .append("</b>: ")
            .append(yamlTree(((Map<?, ?>) obj).get(key), depth + 1))
            .append("</li>");
      ancestors.remove(obj);
      return b.append("</ul>").toString();
    }
    if (obj instanceof List) {
      StringBuilder b = new StringBuilder("<ol>");
      for (Object v : (List<?>) obj)
        b.append("<li>").append(yamlTree(v, depth + 1)).append("</li>");
      ancestors.remove(obj);
      return b.append("</ol>").toString();
    }
    return SafeFiles.escape(String.valueOf(obj));
  }

  private void validateJsonDepth(String text) throws ReaderException {
    int depth = 0;
    boolean quoted = false, escaped = false;
    for (int i = 0; i < text.length(); i++) {
      char ch = text.charAt(i);
      if (quoted) {
        if (escaped) escaped = false;
        else if (ch == '\\') escaped = true;
        else if (ch == '"') quoted = false;
      } else if (ch == '"') quoted = true;
      else if (ch == '[' || ch == '{') {
        if (++depth > 32) throw new ReaderException("The JSON has more than 32 levels.");
      } else if (ch == ']' || ch == '}') depth--;
    }
  }

  private String highlight(String s) {
    Matcher m =
        Pattern.compile("\"(?:[^\"\\\\]|\\\\.)*\"|\\b(?:true|false|null|-?[0-9]+(?:\\.[0-9]+)?)\\b")
            .matcher(s);
    StringBuilder b = new StringBuilder();
    int end = 0;
    while (m.find()) {
      b.append(SafeFiles.escape(s.substring(end, m.start())))
          .append("<span class='")
          .append(m.group().startsWith("\"") ? "key" : "number")
          .append("'>")
          .append(SafeFiles.escape(m.group()))
          .append("</span>");
      end = m.end();
    }
    return b.append(SafeFiles.escape(s.substring(end))).toString();
  }

  private String csv(String text) {
    StringBuilder out = new StringBuilder("<table><tr>"), cell = new StringBuilder();
    boolean quote = false;
    int cells = 0;
    char separator = text.indexOf(';') >= 0 && text.indexOf(',') < 0 ? ';' : ',';
    for (int i = 0; i < text.length(); i++) {
      char ch = text.charAt(i);
      if (ch == '\"') {
        if (quote && i + 1 < text.length() && text.charAt(i + 1) == '\"') {
          cell.append(ch);
          i++;
        } else quote = !quote;
      } else if (!quote && (ch == separator || ch == '\n')) {
        out.append("<td>").append(SafeFiles.escape(cell.toString())).append("</td>");
        cell.setLength(0);
        if (ch == '\n') out.append("</tr><tr>");
        if (++cells > 100000)
          return out.append("</tr></table><p>The first 100000 cells are shown.</p>").toString();
      } else if (ch != '\r') cell.append(ch);
    }
    return out.append("<td>")
        .append(SafeFiles.escape(cell.toString()))
        .append("</td></tr></table>")
        .toString();
  }
}
