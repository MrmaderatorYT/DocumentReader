// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader;

import android.content.*;
import android.net.Uri;
import android.os.Bundle;
import android.view.*;
import android.webkit.WebView;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.*;
import com.ccs.documentreader.data.LibraryRepository;
import com.ccs.documentreader.domain.Document;
import com.ccs.documentreader.reader.*;
import com.ccs.documentreader.ui.Views;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.util.*;
import java.util.concurrent.*;

public final class ReaderActivity extends AppCompatActivity {
  private final ExecutorService worker = Executors.newSingleThreadExecutor();
  private DocumentRenderer renderer;
  private Document document;
  private FrameLayout content;
  private TextView label;
  private MaterialToolbar toolbar;
  private LinearLayout controls;
  private com.google.android.material.button.MaterialButton previous, next;
  private int page;
  private volatile boolean destroyed;
  private boolean loading;
  private ReaderStyle style;
  private View current;
  private SharedPreferences preferences;
  private long id = -1;
  private boolean immersive;

  public void onCreate(Bundle state) {
    super.onCreate(state);
    preferences = getSharedPreferences("reader", 0);
    style = new ReaderStyle();
    style.size = preferences.getInt("size", 18);
    style.theme =
        preferences.getInt(
            "theme",
            (getResources().getConfiguration().uiMode
                        & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                    == android.content.res.Configuration.UI_MODE_NIGHT_YES
                ? 2
                : 0);
    style.spacing = preferences.getFloat("spacing", 1.6f);
    style.font = preferences.getString("font", "sans-serif");
    style.align = preferences.getString("align", "left");
    LinearLayout root = new LinearLayout(this);
    root.setOrientation(LinearLayout.VERTICAL);
    Views.insets(root);
    toolbar = new MaterialToolbar(this);
    toolbar.setTitle("Відкриваємо документ…");
    toolbar.setNavigationIcon(R.drawable.ic_back);
    toolbar.setNavigationIconTint(
        Views.color(this, com.google.android.material.R.attr.colorOnSurface));
    toolbar.setTitleTextAppearance(this, R.style.TextAppearance_Chytalnia_ReaderTitle);
    toolbar.setBackgroundColor(
        Views.color(this, com.google.android.material.R.attr.colorSurfaceContainerLow));
    toolbar.setNavigationContentDescription("Назад");
    toolbar.setNavigationOnClickListener(v -> finish());
    toolbar
        .getMenu()
        .add("Пошук")
        .setOnMenuItemClickListener(
            item -> {
              search();
              return true;
            });
    toolbar
        .getMenu()
        .add("Вигляд")
        .setOnMenuItemClickListener(
            item -> {
              appearance();
              return true;
            });
    toolbar
        .getMenu()
        .add("Обране")
        .setOnMenuItemClickListener(
            item -> {
              if (document != null) {
                document.favorite = !document.favorite;
                annotate();
                Toast.makeText(
                        this,
                        document.favorite ? "Додано до обраного" : "Вилучено з обраного",
                        Toast.LENGTH_SHORT)
                    .show();
              }
              return true;
            });
    toolbar
        .getMenu()
        .add("Закладки")
        .setOnMenuItemClickListener(
            item -> {
              bookmarks();
              return true;
            });
    toolbar
        .getMenu()
        .add("Нотатки")
        .setOnMenuItemClickListener(
            item -> {
              notes();
              return true;
            });
    toolbar
        .getMenu()
        .add("Повний екран")
        .setOnMenuItemClickListener(
            item -> {
              immersive = !immersive;
              WindowInsetsControllerCompat controller =
                  WindowCompat.getInsetsController(getWindow(), root);
              controller.setSystemBarsBehavior(
                  WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
              if (immersive) controller.hide(WindowInsetsCompat.Type.systemBars());
              else controller.show(WindowInsetsCompat.Type.systemBars());
              return true;
            });
    toolbar
        .getMenu()
        .add("За шириною")
        .setOnMenuItemClickListener(
            item -> {
              if (current instanceof ZoomImageView) ((ZoomImageView) current).fitWidth();
              return true;
            });
    toolbar
        .getMenu()
        .add("Ціла сторінка")
        .setOnMenuItemClickListener(
            item -> {
              if (current instanceof ZoomImageView) ((ZoomImageView) current).fitPage();
              return true;
            });
    toolbar
        .getMenu()
        .add("Відтворити як сторінки")
        .setOnMenuItemClickListener(
            item -> {
              if (renderer instanceof OfficeDocumentRendererImpl
                  && !loading
                  && !((OfficeDocumentRendererImpl) renderer).isFixedLayout()) {
                persist();
                releaseWeb();
                progress();
                worker.execute(
                    () -> {
                      try {
                        ((OfficeDocumentRendererImpl) renderer).enablePageLayout(this);
                        page = 0;
                        renderer.prepare(0);
                        preferences.edit().putBoolean("office_fixed_" + id, true).apply();
                        runOnUiThread(() -> show(0));
                      } catch (Exception e) {
                        runOnUiThread(() -> error(e.getMessage()));
                      }
                    });
              } else
                Toast.makeText(this, "Документ уже відображається як сторінки.", Toast.LENGTH_SHORT)
                    .show();
              return true;
            });
    toolbar
        .getMenu()
        .add("Сторінки / слайди")
        .setOnMenuItemClickListener(
            item -> {
              thumbnails();
              return true;
            });
    root.addView(toolbar);
    content = new FrameLayout(this);
    root.addView(content, new LinearLayout.LayoutParams(-1, 0, 1));
    controls = new LinearLayout(this);
    controls.setGravity(Gravity.CENTER);
    controls.setPadding(0, Views.dp(this, 8), 0, Views.dp(this, 8));
    controls.setBackgroundColor(
        Views.color(this, com.google.android.material.R.attr.colorSurfaceContainerLow));
    previous = Views.iconButton(this, R.drawable.ic_back, "Попередня сторінка");
    next = Views.iconButton(this, R.drawable.ic_arrow, "Наступна сторінка");
    label = Views.label(this, "", 14, true);
    label.setGravity(Gravity.CENTER);
    label.setContentDescription("Перейти до сторінки");
    controls.addView(
        previous, new LinearLayout.LayoutParams(Views.dp(this, 48), Views.dp(this, 48)));
    controls.addView(label, new LinearLayout.LayoutParams(Views.dp(this, 140), Views.dp(this, 48)));
    controls.addView(next, new LinearLayout.LayoutParams(Views.dp(this, 48), Views.dp(this, 48)));
    root.addView(controls);
    previous.setOnClickListener(v -> navigate(page - 1));
    next.setOnClickListener(v -> navigate(page + 1));
    label.setOnClickListener(v -> jump());
    setContentView(root);
    progress();
    id = getIntent().getLongExtra("document_id", -1);
    Uri incoming = getIntent().getData();
    if (id < 0 && (incoming == null || !"content".equals(incoming.getScheme()))) {
      error("Відкривайте документ через системний вибір файлів або content URI.");
      return;
    }
    worker.execute(
        () -> {
          try {
            LibraryRepository repo = LibraryRepository.get(this);
            if (id < 0) {
              try {
                getContentResolver()
                    .takePersistableUriPermission(incoming, Intent.FLAG_GRANT_READ_URI_PERMISSION);
              } catch (SecurityException ignored) {
              }
              id = repo.add(incoming);
            }
            document = repo.find(id);
            if (document == null)
              throw new java.io.IOException("Формат файла не розпізнано або документ вилучено.");
            renderer = RendererFactory.create(document.format);
            renderer.open(this, Uri.parse(document.uri));
            if (renderer instanceof OfficeDocumentRendererImpl
                && preferences.getBoolean("office_fixed_" + id, false))
              ((OfficeDocumentRendererImpl) renderer).enablePageLayout(this);
            page =
                Math.max(
                    0,
                    Math.min(
                        state == null ? document.position : state.getInt("page", document.position),
                        renderer.pageCount() - 1));
            renderer.prepare(page);
            runOnUiThread(
                () -> {
                  if (destroyed) return;
                  toolbar.setTitle(document.name);
                  show(
                      state == null
                          ? preferences.getInt("scroll_" + id, 0)
                          : state.getInt("scroll", 0));
                });
          } catch (Exception e) {
            runOnUiThread(() -> error(e.getMessage()));
          }
        });
  }

  private void progress() {
    content.removeAllViews();
    ProgressBar p = new ProgressBar(this);
    FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER);
    content.addView(p, lp);
    loading = true;
    previous.setEnabled(false);
    next.setEnabled(false);
  }

  private void show(int scroll) {
    if (destroyed) return;
    releaseWeb();
    content.removeAllViews();
    renderer.restoreScroll(scroll);
    if (renderer instanceof HtmlRenderer)
      ((HtmlRenderer) renderer).setChapterRequested(this::navigate);
    if (renderer instanceof OfficeDocumentRendererImpl) {
      ((OfficeDocumentRendererImpl) renderer).setFailureListener(this::officeFallback);
      boolean firstView = "null".equals(((OfficeDocumentRendererImpl) renderer).stateSnapshot());
      ((OfficeDocumentRendererImpl) renderer)
          .setReadyListener(
              () -> {
                if (firstView && current != null) {
                  View expected = current;
                  expected.postDelayed(
                      () -> {
                        if (!destroyed && current == expected)
                          com.ccs.documentreader.data.CoverCache.capture(expected, id);
                      },
                      1200);
                }
              });
      ((OfficeDocumentRendererImpl) renderer)
          .setChromeCallbacks(
              () -> toolbar.setVisibility(View.GONE), () -> toolbar.setVisibility(View.VISIBLE));
    }
    current = renderer.createView(this, style);
    controls.setVisibility(
        renderer instanceof OfficeDocumentRendererImpl
                && !((OfficeDocumentRendererImpl) renderer).isFixedLayout()
            ? View.GONE
            : View.VISIBLE);
    content.addView(current, new FrameLayout.LayoutParams(-1, -1));
    if (current instanceof ZoomImageView) {
      ZoomImageView image = (ZoomImageView) current;
      image.setPageSwipe(direction -> navigate(page + direction));
      image.setOnClickListener(
          v -> {
            boolean hidden = toolbar.getVisibility() == View.VISIBLE;
            toolbar.setVisibility(hidden ? View.GONE : View.VISIBLE);
            controls.setVisibility(hidden ? View.GONE : View.VISIBLE);
          });
    }
    current.setAlpha(0);
    current.setTranslationX(Views.dp(this, 16));
    current.animate().alpha(1).translationX(0).setDuration(220).start();
    View coverView = current;
    if (page == 0
        && (!(renderer instanceof OfficeDocumentRendererImpl)
            || ((OfficeDocumentRendererImpl) renderer).isFixedLayout()))
      coverView.postDelayed(
          () -> {
            if (!destroyed && current == coverView)
              com.ccs.documentreader.data.CoverCache.capture(coverView, id);
          },
          2500);
    label.setText((page + 1) + " / " + renderer.pageCount());
    loading = false;
    previous.setEnabled(page > 0);
    next.setEnabled(page + 1 < renderer.pageCount());
    persist();
  }

  private void officeFallback(String message) {
    if (destroyed || renderer == null) return;
    if (!(renderer instanceof OfficeDocumentRendererImpl)
        || ((OfficeDocumentRendererImpl) renderer).isFixedLayout()) {
      error(message);
      return;
    }
    releaseWeb();
    progress();
    worker.execute(
        () -> {
          try {
            ((OfficeDocumentRendererImpl) renderer).enablePageLayout(this);
            page = 0;
            renderer.prepare(0);
            preferences.edit().putBoolean("office_fixed_" + id, true).apply();
            runOnUiThread(() -> show(0));
          } catch (Exception e) {
            runOnUiThread(() -> error(message));
          }
        });
  }

  private void thumbnails() {
    if (renderer == null || loading) return;
    if (renderer instanceof OfficeDocumentRendererImpl
        && !((OfficeDocumentRendererImpl) renderer).isFixedLayout()) {
      Toast.makeText(
              this,
              "Використайте кнопку «Слайди» або номер сторінки внизу документа.",
              Toast.LENGTH_SHORT)
          .show();
      return;
    }
    DocumentRenderer source = renderer;
    java.util.concurrent.atomic.AtomicBoolean active =
        new java.util.concurrent.atomic.AtomicBoolean(true);
    androidx.recyclerview.widget.RecyclerView grid =
        new androidx.recyclerview.widget.RecyclerView(this);
    grid.setLayoutManager(new androidx.recyclerview.widget.GridLayoutManager(this, 3));
    grid.setPadding(Views.dp(this, 12), Views.dp(this, 12), Views.dp(this, 12), Views.dp(this, 12));
    java.util.Map<Integer, android.graphics.Bitmap> cache = new java.util.HashMap<>();
    androidx.appcompat.app.AlertDialog dialog =
        new MaterialAlertDialogBuilder(this)
            .setTitle("Сторінки / слайди")
            .setView(grid)
            .setNegativeButton("Закрити", null)
            .create();
    grid.setAdapter(
        new androidx.recyclerview.widget.RecyclerView.Adapter<
            androidx.recyclerview.widget.RecyclerView.ViewHolder>() {
          public int getItemCount() {
            return source.pageCount();
          }

          public androidx.recyclerview.widget.RecyclerView.ViewHolder onCreateViewHolder(
              ViewGroup parent, int type) {
            LinearLayout cell = new LinearLayout(ReaderActivity.this);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setPadding(8, 8, 8, 8);
            ImageView image = new ImageView(ReaderActivity.this);
            image.setScaleType(ImageView.ScaleType.FIT_CENTER);
            cell.addView(
                image, new LinearLayout.LayoutParams(-1, Views.dp(ReaderActivity.this, 110)));
            TextView text = Views.label(ReaderActivity.this, "", 14, false);
            text.setGravity(Gravity.CENTER);
            cell.addView(text);
            return new androidx.recyclerview.widget.RecyclerView.ViewHolder(cell) {};
          }

          public void onBindViewHolder(
              androidx.recyclerview.widget.RecyclerView.ViewHolder holder, int position) {
            LinearLayout cell = (LinearLayout) holder.itemView;
            ImageView image = (ImageView) cell.getChildAt(0);
            ((TextView) cell.getChildAt(1)).setText(String.valueOf(position + 1));
            image.setImageBitmap(cache.get(position));
            image.setTag(position);
            cell.setOnClickListener(
                v -> {
                  dialog.dismiss();
                  navigate(position);
                });
            cell.setContentDescription("Сторінка " + (position + 1));
            if (!cache.containsKey(position))
              worker.execute(
                  () -> {
                    if (!active.get() || destroyed) return;
                    android.graphics.Bitmap bitmap = source.thumbnail(position);
                    runOnUiThread(
                        () -> {
                          if (!active.get() || destroyed) return;
                          cache.put(position, bitmap);
                          if (Integer.valueOf(position).equals(image.getTag()))
                            image.setImageBitmap(bitmap);
                        });
                  });
          }
        });
    dialog.setOnDismissListener(d -> active.set(false));
    dialog.show();
  }

  private void navigate(int target) {
    if (loading || renderer == null || target < 0 || target >= renderer.pageCount()) return;
    persist();
    page = target;
    releaseWeb();
    progress();
    worker.execute(
        () -> {
          try {
            renderer.prepare(page);
            runOnUiThread(() -> show(0));
          } catch (Exception e) {
            runOnUiThread(() -> error(e.getMessage()));
          }
        });
  }

  private void persist() {
    if (renderer == null || document == null || loading) return;
    int scroll = renderer.scroll();
    int position = page;
    long docId = id;
    if (!(renderer instanceof OfficeDocumentRendererImpl)
        || ((OfficeDocumentRendererImpl) renderer).isFixedLayout())
      getSharedPreferences("reading-progress", 0)
          .edit()
          .putString(
              document.uri,
              (page + 1)
                  + " / "
                  + renderer.pageCount()
                  + " · "
                  + Math.round((page + 1) * 100f / renderer.pageCount())
                  + "%")
          .apply();
    preferences.edit().putInt("scroll_" + id, scroll).apply();
    worker.execute(() -> LibraryRepository.get(this).progress(docId, position));
  }

  private void annotate() {
    Document snapshot = new Document();
    snapshot.id = document.id;
    snapshot.favorite = document.favorite;
    snapshot.note = document.note;
    snapshot.tags = document.tags;
    worker.execute(() -> LibraryRepository.get(this).annotate(snapshot));
  }

  private void error(String message) {
    if (destroyed) return;
    loading = false;
    releaseWeb();
    DocumentRenderer failed = renderer;
    renderer = null;
    current = null;
    if (failed != null) worker.execute(failed::close);
    toolbar.setTitle("Документ недоступний");
    toolbar.getMenu().clear();
    content.removeAllViews();
    LinearLayout panel = Views.column(this);
    panel.addView(Views.text(this, "Не вдалося відкрити документ", 24));
    panel.addView(
        Views.text(this, message == null ? "Файл пошкоджено або доступ відкликано." : message, 16));
    android.view.View back = Views.button(this, "До бібліотеки");
    panel.addView(back);
    back.setOnClickListener(v -> finish());
    content.addView(panel);
    controls.setVisibility(View.GONE);
  }

  private void search() {
    if (renderer == null || loading) return;
    if (!(renderer instanceof HtmlRenderer)
        || renderer instanceof OfficeDocumentRendererImpl
            && ((OfficeDocumentRendererImpl) renderer).isFixedLayout()) {
      new MaterialAlertDialogBuilder(this)
          .setTitle("Пошук")
          .setMessage(
              "Пошук доступний у текстових документах, EPUB та інтерактивному Office-режимі. У"
                  + " сторінковому режимі пошук тексту ще недоступний.")
          .setPositiveButton("Зрозуміло", null)
          .show();
      return;
    }
    EditText input = new EditText(this);
    input.setHint("Текст у поточному розділі");
    new MaterialAlertDialogBuilder(this)
        .setTitle("Пошук у розділі")
        .setView(input)
        .setPositiveButton("Знайти", (d, n) -> renderer.search(input.getText().toString()))
        .setNegativeButton("Скасувати", null)
        .show();
  }

  private void jump() {
    if (renderer == null || loading) return;
    EditText input = new EditText(this);
    input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
    input.setHint("1 — " + renderer.pageCount());
    new MaterialAlertDialogBuilder(this)
        .setTitle("Перейти до сторінки / розділу")
        .setView(input)
        .setPositiveButton(
            "Перейти",
            (d, n) -> {
              try {
                int p = Integer.parseInt(input.getText().toString()) - 1;
                if (p < 0 || p >= renderer.pageCount()) throw new NumberFormatException();
                navigate(p);
              } catch (NumberFormatException e) {
                Toast.makeText(this, "Некоректний номер сторінки", Toast.LENGTH_SHORT).show();
              }
            })
        .setNegativeButton("Скасувати", null)
        .show();
  }

  private void notes() {
    if (document == null) return;
    EditText input = new EditText(this);
    input.setGravity(Gravity.TOP);
    input.setMinLines(5);
    input.setText(document.note);
    input.setHint("Нотатки до документа. Виділений текст можна скопіювати та вставити сюди.");
    new MaterialAlertDialogBuilder(this)
        .setTitle("Нотатки")
        .setView(input)
        .setPositiveButton(
            "Зберегти",
            (d, n) -> {
              document.note = input.getText().toString();
              annotate();
            })
        .setNegativeButton("Скасувати", null)
        .show();
  }

  private void bookmarks() {
    if (renderer == null || loading) return;
    if (renderer instanceof OfficeDocumentRendererImpl
        && !((OfficeDocumentRendererImpl) renderer).isFixedLayout()) {
      officeBookmarks((OfficeDocumentRendererImpl) renderer);
      return;
    }
    String key = "bookmarks_" + id;
    Set<String> set = new HashSet<>(preferences.getStringSet(key, new HashSet<>()));
    List<Integer> sorted = new ArrayList<>();
    for (String v : set)
      try {
        sorted.add(Integer.parseInt(v));
      } catch (NumberFormatException ignored) {
      }
    Collections.sort(sorted);
    String[] names = new String[sorted.size()];
    for (int i = 0; i < names.length; i++) names[i] = "Сторінка / розділ " + (sorted.get(i) + 1);
    new MaterialAlertDialogBuilder(this)
        .setTitle("Закладки")
        .setItems(names, (d, n) -> navigate(sorted.get(n)))
        .setPositiveButton(
            set.contains("" + page) ? "Вилучити поточну" : "Додати поточну",
            (d, n) -> {
              if (!set.remove("" + page)) set.add("" + page);
              preferences.edit().putStringSet(key, set).apply();
            })
        .setNegativeButton("Закрити", null)
        .show();
  }

  private void appearance() {
    if (loading || renderer == null) return;
    LinearLayout panel = Views.column(this);
    panel.addView(Views.text(this, "Розмір шрифту", 16));
    SeekBar size = new SeekBar(this);
    size.setMax(24);
    size.setProgress(style.size - 12);
    panel.addView(size);
    Spinner theme =
        spinner(panel, new String[] {"Світла", "Сепія", "Темна", "OLED Black"}, style.theme);
    Spinner font =
        spinner(
            panel,
            new String[] {"Без засічок", "Із засічками", "Моноширинний"},
            Arrays.asList("sans-serif", "serif", "monospace").indexOf(style.font));
    Spinner spacing =
        spinner(
            panel,
            new String[] {"Інтервал 1.2", "Інтервал 1.6", "Інтервал 2.0"},
            style.spacing < 1.4 ? 0 : style.spacing > 1.8 ? 2 : 1);
    Spinner align =
        spinner(
            panel, new String[] {"Ліворуч", "За шириною"}, "justify".equals(style.align) ? 1 : 0);
    if (renderer instanceof OfficeDocumentRendererImpl) {
      for (int i = 0; i < panel.getChildCount(); i++)
        if (panel.getChildAt(i) != theme) panel.getChildAt(i).setVisibility(View.GONE);
      panel.addView(
          Views.text(
              this,
              "Оформлення документа збережено. Використовуйте масштаб для зміни розміру сторінки.",
              16));
    }
    new MaterialAlertDialogBuilder(this)
        .setTitle("Вигляд читання")
        .setView(panel)
        .setPositiveButton(
            "Застосувати",
            (d, n) -> {
              int scroll = renderer.scroll();
              style.size = size.getProgress() + 12;
              style.theme = theme.getSelectedItemPosition();
              style.font =
                  new String[] {"sans-serif", "serif", "monospace"}[font.getSelectedItemPosition()];
              style.spacing = new float[] {1.2f, 1.6f, 2f}[spacing.getSelectedItemPosition()];
              style.align = align.getSelectedItemPosition() == 1 ? "justify" : "left";
              preferences
                  .edit()
                  .putInt("size", style.size)
                  .putInt("theme", style.theme)
                  .putString("font", style.font)
                  .putFloat("spacing", style.spacing)
                  .putString("align", style.align)
                  .apply();
              show(scroll);
            })
        .setNegativeButton("Скасувати", null)
        .show();
  }

  private Spinner spinner(LinearLayout panel, String[] names, int selection) {
    Spinner s = new Spinner(this);
    ArrayAdapter<String> adapter =
        new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, names);
    s.setAdapter(adapter);
    s.setSelection(Math.max(0, selection));
    panel.addView(s);
    return s;
  }

  private void officeBookmarks(OfficeDocumentRendererImpl office) {
    if (!office.isReady()) return;
    String key = "office_bookmarks_" + id;
    org.json.JSONArray entries;
    try {
      entries = new org.json.JSONArray(preferences.getString(key, "[]"));
    } catch (org.json.JSONException ignored) {
      entries = new org.json.JSONArray();
    }
    final org.json.JSONArray bookmarks = entries;
    String[] names = new String[bookmarks.length()];
    for (int i = 0; i < names.length; i++)
      names[i] = bookmarks.optJSONObject(i).optString("name", "Закладка " + (i + 1));
    new MaterialAlertDialogBuilder(this)
        .setTitle("Закладки")
        .setItems(
            names,
            (dialog, index) ->
                office.restoreState(
                    bookmarks.optJSONObject(index).optJSONObject("state").toString()))
        .setPositiveButton(
            "Додати поточну",
            (dialog, which) -> {
              try {
                org.json.JSONObject item = new org.json.JSONObject();
                item.put("name", "Закладка " + (bookmarks.length() + 1));
                item.put("state", new org.json.JSONObject(office.stateSnapshot()));
                bookmarks.put(item);
                preferences.edit().putString(key, bookmarks.toString()).apply();
              } catch (org.json.JSONException ignored) {
              }
            })
        .setNeutralButton("Очистити", (dialog, which) -> preferences.edit().remove(key).apply())
        .setNegativeButton("Закрити", null)
        .show();
  }

  private void releaseWeb() {
    if (current instanceof WebView) {
      WebView web = (WebView) current;
      content.removeView(web);
      web.stopLoading();
      web.destroy();
      current = null;
    }
  }

  protected void onSaveInstanceState(Bundle out) {
    super.onSaveInstanceState(out);
    out.putInt("page", page);
    out.putInt("scroll", renderer == null || loading ? 0 : renderer.scroll());
  }

  protected void onPause() {
    persist();
    super.onPause();
  }

  protected void onDestroy() {
    destroyed = true;
    releaseWeb();
    worker.execute(
        () -> {
          if (renderer != null) renderer.close();
        });
    worker.shutdown();
    super.onDestroy();
  }
}
