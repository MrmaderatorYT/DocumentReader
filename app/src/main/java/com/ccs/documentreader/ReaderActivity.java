// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader;

import android.content.Intent;
import android.graphics.Rect;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.ActionMode;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewStub;
import android.view.ViewTreeObserver;
import android.view.accessibility.AccessibilityManager;
import android.webkit.WebView;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.lifecycle.ViewModelProvider;
import com.ccs.documentreader.data.Bookmarks;
import com.ccs.documentreader.data.CoverCache;
import com.ccs.documentreader.data.OfficeBookmarks;
import com.ccs.documentreader.domain.Document;
import com.ccs.documentreader.reader.*;
import com.ccs.documentreader.ui.*;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.progressindicator.CircularProgressIndicator;
import com.google.android.material.slider.Slider;
import com.google.android.material.snackbar.Snackbar;
import java.util.ArrayList;
import java.util.List;

/** The reading screen. The document uses the whole window and the bars lie over it. */
public final class ReaderActivity extends AppCompatActivity
    implements HtmlRenderer.Listener, PagesView.Listener {
  /** Reading this far down (in dp) hides the bars. */
  private static final int HIDE_AFTER = 72;

  private static final int MOVE = 200;

  /** The loading indicator appears after this time, in milliseconds; quick documents need none. */
  private static final int PATIENCE = 500;

  private final OnBackPressedCallback back =
      new OnBackPressedCallback(false) {
        @Override
        public void handleOnBackPressed() {
          if (finding) closeFinder();
          else if (panel) office().closePanels();
          else returnFromLink();
        }
      };
  private final Runnable save = this::save;
  private final Runnable showProgress =
      () ->
          ((CircularProgressIndicator) part(R.id.reader_loading, R.id.reader_loading_stub)).show();

  private ReaderViewModel model;
  private ReaderStyle style;
  private Document document;
  private DocumentRenderer renderer;
  private Bookmarks bookmarks;
  private OfficeBookmarks officeBookmarks;

  /** The view on the screen, and a chapter that is being prepared behind it. */
  private View current, arriving;

  private boolean loading = true, finding, panel, sliding, moving, systemHidden, marked;

  /** Whether the window with its bars has been drawn. */
  private boolean drawn;

  private int scrolledDown;
  private long selectionEnded, lastCrash;

  private Insets safe;
  private int keyboard, cutout;

  private FrameLayout root, content, bars;
  private View topBar;
  private MaterialToolbar toolbar;

  /** The bar at the bottom, or null while it has not been needed. */
  private View bottomBar;

  private View previousButton, nextButton;
  private TextView position;
  private Slider slider;

  /** The search field over the toolbar, or null while it has not been needed. */
  private View finder;

  private EditText findText;
  private TextView findCount;

  @Override
  protected void onCreate(Bundle state) {
    super.onCreate(state);
    // The document is opened in the background while the screen is being built.
    model = new ViewModelProvider(this).get(ReaderViewModel.class);
    model.open(getIntent());
    Views.edgeToEdge(this);
    setContentView(R.layout.activity_reader);
    root = findViewById(R.id.reader_root);
    content = findViewById(R.id.reader_content);
    bars = findViewById(R.id.reader_bars);
    style = ReaderStyle.load(this);
    dressBars();
    setLoading(true);
    ViewCompat.setOnApplyWindowInsetsListener(
        root,
        (v, insets) -> {
          applyInsets(insets);
          return insets;
        });
    getOnBackPressedDispatcher().addCallback(this, back);
    model.state().observe(this, this::opened);
  }

  // ---- Bars ----

  /** Builds the bars in the colours of the paper. */
  private void dressBars() {
    bars.removeAllViews();
    LayoutInflater.from(style.wrap(this)).inflate(R.layout.reader_bars, bars);
    topBar = bars.findViewById(R.id.reader_top);
    toolbar = bars.findViewById(R.id.reader_toolbar);
    bottomBar = finder = null;

    root.setBackgroundColor(style.paper);
    topBar.setBackgroundColor(style.bar);
    bars.findViewById(R.id.reader_top_line).setBackgroundColor(style.line());
    WindowInsetsControllerCompat system = WindowCompat.getInsetsController(getWindow(), root);
    system.setAppearanceLightStatusBars(!style.dark());
    system.setAppearanceLightNavigationBars(!style.dark());
    system.setSystemBarsBehavior(WindowInsetsControllerCompat.BEHAVIOR_DEFAULT);

    toolbar.setNavigationOnClickListener(v -> finish());
    toolbar.setOnMenuItemClickListener(this::chosen);
    marked = false;
    updateMenu();
    placeBars();
  }

  /** A part of the bars that is created when it is needed for the first time. */
  private View part(int id, int stub) {
    View part = bars.findViewById(id);
    return part != null ? part : ((ViewStub) bars.findViewById(stub)).inflate();
  }

  private void createBottomBar() {
    if (bottomBar != null || renderer == null || isDestroyed()) return;
    bottomBar = part(R.id.reader_bottom, R.id.reader_bottom_stub);
    slider = bottomBar.findViewById(R.id.reader_slider);
    position = bottomBar.findViewById(R.id.reader_position);
    previousButton = bottomBar.findViewById(R.id.reader_previous);
    nextButton = bottomBar.findViewById(R.id.reader_next);
    bottomBar.setBackgroundColor(style.bar);
    bottomBar.findViewById(R.id.reader_bottom_line).setBackgroundColor(style.line());
    previousButton.setOnClickListener(v -> turn(false));
    nextButton.setOnClickListener(v -> turn(true));
    position.setOnClickListener(v -> askPosition());
    setUpSlider();
    updateRange();
    placeBottomBar();
  }

  private void applyInsets(WindowInsetsCompat insets) {
    Insets area =
        insets.getInsetsIgnoringVisibility(
            WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
    boolean first = safe == null, moved = !area.equals(safe);
    safe = area;
    cutout = insets.getInsets(WindowInsetsCompat.Type.displayCutout()).top;
    keyboard = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom;
    if (moved) placeBars();
    placeContent();
    if (first) waitForWindow();
    else if (moved && isText() && !loading) {
      model.place = text().place();
      show();
    } else if (moved && isOffice()) placeOffice();
    boolean hidden = !insets.isVisible(WindowInsetsCompat.Type.statusBars());
    // A swipe from the edge has brought the system bars back; ours come with them.
    if (systemHidden && !hidden && model.fullscreen) setFullscreen(false);
    systemHidden = hidden;
  }

  /**
   * A document is shown once the window with its bars has been drawn: starting the web engine or
   * loading a large page takes a while, and the reader would still be looking at the library.
   */
  private void waitForWindow() {
    ViewTreeObserver observer = root.getViewTreeObserver();
    observer.addOnDrawListener(
        new ViewTreeObserver.OnDrawListener() {
          @Override
          public void onDraw() {
            // A listener must not be removed while it is being called.
            root.post(
                () -> {
                  if (drawn) return;
                  drawn = true;
                  if (observer.isAlive()) observer.removeOnDrawListener(this);
                  show();
                });
          }
        });
  }

  private void placeBars() {
    if (safe == null) return;
    topBar.setPadding(safe.left, safe.top, safe.right, 0);
    if (model.fullscreen) {
      topBar.setVisibility(View.INVISIBLE);
      topBar.setTranslationY(-topHeight());
    }
    placeBottomBar();
  }

  private void placeBottomBar() {
    if (safe == null || bottomBar == null) return;
    bottomBar.setPadding(safe.left, 0, safe.right, safe.bottom);
    if (model.fullscreen) bottomBar.setTranslationY(bottomHeight());
  }

  private int topHeight() {
    return safe.top + ((View) toolbar.getParent()).getLayoutParams().height + 1;
  }

  private int bottomHeight() {
    return safe.bottom + getResources().getDimensionPixelSize(R.dimen.reader_bottom_bar) + 1;
  }

  private void placeContent() {
    if (safe == null) return;
    content.setPadding(safe.left, 0, safe.right, keyboard);
    if (current instanceof PagesView) coverPages((PagesView) current, true);
  }

  private void placeOffice() {
    float density = getResources().getDisplayMetrics().density;
    office()
        .setMargins(
            Math.round(topHeight() / density),
            Math.round(safe.bottom / density),
            Math.round(cutout / density));
  }

  private void coverPages(PagesView pages, boolean animate) {
    if (model.fullscreen) pages.setCovered(cutout, 0, animate);
    else
      pages.setCovered(
          topHeight(), renderer.pageCount() > 1 ? bottomHeight() : safe.bottom, animate);
  }

  /** Leaves only the document on the screen. */
  private void setFullscreen(boolean value) {
    if (model.fullscreen == value) return;
    model.fullscreen = value;
    scrolledDown = 0;
    WindowInsetsControllerCompat system = WindowCompat.getInsetsController(getWindow(), root);
    if (value) system.hide(WindowInsetsCompat.Type.systemBars());
    else system.show(WindowInsetsCompat.Type.systemBars());
    slide(topBar, value, -topHeight());
    if (bottomBar != null && bottomBar.getVisibility() != View.GONE)
      slide(bottomBar, value, bottomHeight());
    if (isOffice()) office().showControls(!value);
    placeContent();
  }

  private static void slide(View bar, boolean away, int distance) {
    bar.animate().cancel();
    bar.setVisibility(View.VISIBLE);
    bar.animate()
        .translationY(away ? distance : 0)
        .setDuration(MOVE)
        .withEndAction(() -> bar.setVisibility(away ? View.INVISIBLE : View.VISIBLE))
        .start();
  }

  @Override
  public void tapped() {
    if (finding || SystemClock.uptimeMillis() - selectionEnded < 600) return;
    setFullscreen(!model.fullscreen);
  }

  @Override
  public void onActionModeFinished(ActionMode mode) {
    super.onActionModeFinished(mode);
    // The tap that ends a text selection should do nothing else.
    selectionEnded = SystemClock.uptimeMillis();
  }

  private boolean usesTouchExploration() {
    return ((AccessibilityManager) getSystemService(ACCESSIBILITY_SERVICE))
        .isTouchExplorationEnabled();
  }

  // ---- Document ----

  private boolean isOffice() {
    return renderer instanceof OfficeDocumentRendererImpl && renderer.pages() == null;
  }

  private boolean isText() {
    return renderer instanceof HtmlRenderer && !(renderer instanceof OfficeDocumentRendererImpl);
  }

  private HtmlRenderer text() {
    return (HtmlRenderer) renderer;
  }

  private OfficeDocumentRendererImpl office() {
    return (OfficeDocumentRendererImpl) renderer;
  }

  private void opened(ReaderViewModel.State state) {
    if (state.error != null) {
      showError(state.error);
      return;
    }
    document = state.document;
    renderer = state.renderer;
    if (state.notice != null) {
      Snackbar.make(content, state.notice, Snackbar.LENGTH_LONG).show();
      state.notice = null;
      setLoading(false);
      if (current != null) return;
    }
    bookmarks = new Bookmarks(this, document.id);
    officeBookmarks = new OfficeBookmarks(this, document.id);
    setTitle(document.title());
    updateMenu();
    show();
  }

  /** Shows the document at the place kept in the model. */
  private void show() {
    // The size of the bars and the document become known independently of each other.
    if (safe == null || renderer == null || isDestroyed() || !drawn) return;
    placeContent();
    if (renderer.pages() != null) showPages();
    else if (isOffice()) showOffice();
    else showChapter(model.page, model.place, null);
    updateBack();
  }

  private void showPages() {
    renderer.prepare(model.page);
    PagesView pages = (PagesView) renderer.createView(this, style);
    pages.setFitWidth(model.fitWidth);
    coverPages(pages, false);
    pages.setListener(this);
    replace(pages);
    root.setBackgroundColor(style.desk);
  }

  private void showOffice() {
    OfficeDocumentRendererImpl office = office();
    boolean firstTime = "null".equals(office.stateSnapshot());
    // Another document may be on its way when the cover is made.
    long id = document.id;
    boolean sheet = document.format.startsWith("xls");
    office.setListener(this);
    office.setFailureListener(
        message -> {
          setLoading(true);
          model.convertToPages(message);
        });
    office.setChromeCallbacks(() -> setFullscreen(true), () -> setFullscreen(false));
    office.setPanelListener(
        open -> {
          panel = open;
          updateBack();
        });
    panel = false;
    office.setMoveListener(this::updateBookmark);
    office.setReadyListener(
        () -> {
          setLoading(false);
          updateBookmark();
          View page = current;
          if (firstTime && Build.VERSION.SDK_INT >= 26)
            page.postDelayed(
                () -> {
                  if (page == current && page.isAttachedToWindow())
                    CoverCache.capture(
                        getWindow(), firstPage(page, sheet), id, () -> CoverLoader.forget(id));
                },
                1200);
        });
    placeOffice();
    office.showControls(!model.fullscreen);
    replace(office.createView(this, style));
    setLoading(true);
    root.setBackgroundColor(style.desk);
  }

  /** The beginning of an Office document between the bars; of a wide table only its left part. */
  private Rect firstPage(View page, boolean sheet) {
    int[] at = new int[2];
    page.getLocationInWindow(at);
    // The names of the sheets and the buttons take up to 120 dp at the bottom.
    int top = topHeight(), room = page.getHeight() - top - safe.bottom - Views.dp(this, 120);
    int width = sheet ? Math.min(page.getWidth(), room * 3 / 4) : page.getWidth();
    Rect part = new Rect(0, top, width, top + Math.min(room, width * 4 / 3));
    part.offset(at[0], at[1]);
    return part;
  }

  private void replace(View view) {
    discard(current);
    content.addView(view, new FrameLayout.LayoutParams(-1, -1));
    current = view;
    setLoading(false);
    updateMenu();
    updatePosition();
    saveSoon();
  }

  /** Prepares a chapter behind the current one, so that no empty screen is shown between them. */
  private void showChapter(int chapter, float place, String fragment) {
    discard(arriving);
    model.page = chapter;
    model.place = place;
    HtmlRenderer text = text();
    float density = getResources().getDisplayMetrics().density;
    text.setListener(this);
    text.setMargins(
        Math.round(topHeight() / density), Math.round(bottomHeight() / density));
    text.prepare(chapter);
    if (model.oldPlace >= 0) text.openAtPixels(model.oldPlace);
    else text.openAt(place, fragment);
    model.oldPlace = -1;
    arriving = text.createView(this, style);
    arriving.setAlpha(0);
    content.addView(arriving, new FrameLayout.LayoutParams(-1, -1));
    setLoading(true);
    // While the web engine prepares the text, there is time to create the bar at the bottom.
    if (bottomBar == null) root.post(this::createBottomBar);
  }

  @Override
  public void ready() {
    View before = current;
    current = arriving;
    arriving = null;
    setLoading(false);
    if (before == null) current.setAlpha(1);
    else current.animate().alpha(1).setDuration(160).withEndAction(() -> discard(before)).start();
    updateMenu();
    updatePosition();
    if (finding) search();
    saveSoon();
  }

  private void setLoading(boolean value) {
    loading = value;
    root.removeCallbacks(showProgress);
    CircularProgressIndicator progress = bars.findViewById(R.id.reader_loading);
    if (value) root.postDelayed(showProgress, PATIENCE);
    else if (progress != null) progress.hide();
  }

  private void discard(View view) {
    if (view == null || view.getParent() != content) return;
    content.removeView(view);
    if (view instanceof WebView) {
      ((WebView) view).stopLoading();
      ((WebView) view).destroy();
    } else if (view instanceof PagesView) ((PagesView) view).release();
  }

  private void discardAll() {
    while (content.getChildCount() > 0) discard(content.getChildAt(0));
    current = arriving = null;
  }

  @Override
  public void crashed() {
    boolean again = SystemClock.elapsedRealtime() - lastCrash < 15000;
    lastCrash = SystemClock.elapsedRealtime();
    discardAll();
    if (again) showError(getString(R.string.error_memory));
    else show();
  }

  private void showError(String message) {
    discardAll();
    if (renderer != null) renderer.detach();
    renderer = null;
    document = null;
    if (model.fullscreen) setFullscreen(false);
    if (finding) closeFinder();
    setLoading(false);
    root.setBackgroundColor(style.paper);
    toolbar.setTitle(R.string.reader_unavailable);
    toolbar.setSubtitle(null);
    toolbar.getMenu().clear();
    if (bottomBar != null) bottomBar.setVisibility(View.GONE);
    View error = part(R.id.reader_error, R.id.reader_error_stub);
    ((TextView) error.findViewById(R.id.reader_error_text)).setText(message);
    error.findViewById(R.id.reader_error_action).setOnClickListener(v -> finish());
    setTitle(R.string.reader_unavailable);
  }

  // ---- Moving through the document ----

  private void go(int page) {
    if (renderer == null || page < 0 || page >= renderer.pageCount()) return;
    model.history.clear();
    updateBack();
    if (current instanceof PagesView) ((PagesView) current).show(page);
    else if (isText()) showChapter(page, 0, null);
  }

  private void turn(boolean forward) {
    if (renderer == null) return;
    if (renderer.pageCount() > 1) go(model.page + (forward ? 1 : -1));
    else if (isText()) text().turn(forward);
  }

  private void goTo(Bookmarks.Mark mark) {
    if (isText() && mark.page == model.page && !loading) moveInside(mark.place);
    else if (isText()) showChapter(mark.page, mark.place, null);
    else go(mark.page);
  }

  private void moveInside(float place) {
    moving = true;
    text().moveTo(place);
    moving = false;
  }

  @Override
  public void pageShown(int page) {
    if (model.page == page) return;
    model.page = page;
    updatePosition();
    saveSoon();
  }

  @Override
  public void scrolled(int distance) {
    if (loading) return;
    updatePosition();
    scrolledDown = distance > 0 && !moving ? scrolledDown + distance : 0;
    if (!model.fullscreen
        && !finding
        && !sliding
        && scrolledDown > Views.dp(this, HIDE_AFTER)
        && !usesTouchExploration()) setFullscreen(true);
  }

  @Override
  public void next() {
    go(model.page + 1);
  }

  @Override
  public void open(int chapter, String fragment) {
    jumped(text().place());
    showChapter(chapter, 0, fragment);
  }

  @Override
  public void jumped(float from) {
    model.history.push(new ReaderViewModel.Place(model.page, from));
    updateBack();
  }

  private void returnFromLink() {
    ReaderViewModel.Place from = model.history.poll();
    updateBack();
    if (from != null) goTo(new Bookmarks.Mark(from.page, from.inside));
  }

  private void updateBack() {
    back.setEnabled(finding || panel || !model.history.isEmpty());
  }

  private void updatePosition() {
    if (renderer == null) return;
    int count = renderer.pageCount();
    boolean several = count > 1, text = isText();
    boolean shown = several || text && current != null && text().screen() < 1;
    if (shown) createBottomBar();
    int percent = text ? text().percent() : 0;
    String title =
        text && several ? getString(R.string.reader_chapter_of, model.page + 1, count, percent) : null;
    if (!android.text.TextUtils.equals(toolbar.getSubtitle(), title)) toolbar.setSubtitle(title);
    updateBookmark();
    if (bottomBar == null) return;
    if (!shown) bottomBar.setVisibility(View.GONE);
    else if (bottomBar.getVisibility() == View.GONE)
      bottomBar.setVisibility(model.fullscreen ? View.INVISIBLE : View.VISIBLE);
    if (!sliding) {
      int value = several ? model.page + 1 : percent;
      describePosition(value);
      if (slider.getValue() != value) slider.setValue(value);
    }
    previousButton.setEnabled(several ? model.page > 0 : percent > 0);
    nextButton.setEnabled(several ? model.page + 1 < count : percent < 100);
  }

  /** What the bar at the bottom moves through: pages, chapters or one long text. */
  private void updateRange() {
    if (bottomBar == null) return;
    int count = renderer.pageCount();
    boolean several = count > 1;
    int from = several ? 1 : 0, to = several ? count : 100;
    if (slider.getValueFrom() != from || slider.getValueTo() != to) {
      slider.setValueFrom(from);
      slider.setValueTo(to);
      slider.setStepSize(1);
      slider.setValue(from);
    }
    position.setClickable(several);
    boolean chapters = several && renderer.pages() == null;
    previousButton.setContentDescription(
        getString(chapters ? R.string.reader_previous_chapter : R.string.reader_previous));
    nextButton.setContentDescription(
        getString(chapters ? R.string.reader_next_chapter : R.string.reader_next));
  }

  private void describePosition(int value) {
    int count = renderer.pageCount();
    String label =
        count > 1 ? value + " / " + count : getString(R.string.reader_percent, value);
    if (label.contentEquals(position.getText())) return;
    position.setText(label);
    if (count > 1)
      position.setContentDescription(
          isText()
              ? getString(R.string.reader_chapter, value)
              : getString(R.string.reader_page_of, value, count));
  }

  private void setUpSlider() {
    slider.setLabelFormatter(
        value ->
            renderer != null && renderer.pageCount() > 1
                ? String.valueOf(Math.round(value))
                : getString(R.string.reader_percent, Math.round(value)));
    slider.addOnChangeListener(
        (s, value, fromUser) -> {
          if (!fromUser || renderer == null) return;
          if (renderer.pageCount() == 1) moveInside(value / 100);
          else if (!sliding) go(Math.round(value) - 1);
          describePosition(Math.round(value));
        });
    slider.addOnSliderTouchListener(
        new Slider.OnSliderTouchListener() {
          @Override
          public void onStartTrackingTouch(@NonNull Slider s) {
            sliding = true;
          }

          @Override
          public void onStopTrackingTouch(@NonNull Slider s) {
            sliding = false;
            if (renderer != null && renderer.pageCount() > 1) go(Math.round(s.getValue()) - 1);
          }
        });
  }

  private void askPosition() {
    if (renderer == null || renderer.pageCount() == 1) return;
    int count = renderer.pageCount();
    Views.prompt(
        style.wrap(this),
        isText() ? R.string.reader_jump_chapter : R.string.reader_jump_page,
        getString(R.string.reader_jump_range, count),
        String.valueOf(model.page + 1),
        InputType.TYPE_CLASS_NUMBER,
        1,
        R.string.reader_jump,
        typed -> {
          try {
            go(Math.max(1, Math.min(count, Integer.parseInt(typed.trim()))) - 1);
          } catch (NumberFormatException nothingTyped) {
            // The reader stays where it is.
          }
        });
  }

  // ---- Menu ----

  private void updateMenu() {
    Menu menu = toolbar.getMenu();
    for (int i = 0; i < menu.size(); i++) menu.getItem(i).setVisible(document != null);
    if (document == null) return;
    toolbar.setTitle(document.title());
    int count = renderer.pageCount();
    boolean pages = renderer.pages() != null;
    menu.findItem(R.id.reader_search).setVisible(!pages);
    menu.findItem(R.id.reader_thumbnails).setVisible(pages && count > 1);
    menu.findItem(R.id.reader_fit)
        .setVisible(pages)
        .setTitle(model.fitWidth ? R.string.reader_fit_page : R.string.reader_fit_width);
    menu.findItem(R.id.reader_as_pages)
        .setVisible(isOffice() && LibreOfficeConverter.isAvailable(this));
    menu.findItem(R.id.reader_favorite)
        .setTitle(document.favorite ? R.string.favorite_remove : R.string.favorite_add);
    updateRange();
  }

  private boolean chosen(MenuItem item) {
    if (renderer == null || current == null) return true;
    int id = item.getItemId();
    if (id == R.id.reader_search) openFinder();
    else if (id == R.id.reader_appearance) showAppearance();
    else if (id == R.id.reader_bookmark) toggleBookmark();
    else if (id == R.id.reader_bookmarks) showBookmarks();
    else if (id == R.id.reader_thumbnails)
      ThumbnailsSheet.show(style.wrap(this), (PagesView) current, style.pageColors());
    else if (id == R.id.reader_fit) {
      model.fitWidth = !model.fitWidth;
      ((PagesView) current).setFitWidth(model.fitWidth);
      updateMenu();
    } else if (id == R.id.reader_as_pages) {
      setLoading(true);
      model.convertToPages(null);
    } else if (id == R.id.reader_notes) editNotes();
    else if (id == R.id.reader_favorite) {
      document.favorite = !document.favorite;
      model.annotate();
      updateMenu();
      say(document.favorite ? R.string.reader_favorite_added : R.string.reader_favorite_removed);
    } else if (id == R.id.reader_fullscreen) {
      if (!isOffice()) say(R.string.reader_fullscreen_hint);
      setFullscreen(true);
    }
    return true;
  }

  private void say(int text) {
    Toast.makeText(this, text, Toast.LENGTH_SHORT).show();
  }

  private void editNotes() {
    Views.prompt(
        style.wrap(this),
        R.string.reader_notes,
        getString(R.string.reader_notes_hint),
        document.note,
        InputType.TYPE_CLASS_TEXT
            | InputType.TYPE_TEXT_FLAG_MULTI_LINE
            | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES,
        5,
        R.string.save,
        note -> {
          if (document == null) return;
          document.note = note;
          model.annotate();
        });
  }

  private void showAppearance() {
    AppearanceSheet.Kind kind =
        renderer.pages() != null
            ? AppearanceSheet.Kind.PAGES
            : isOffice() ? AppearanceSheet.Kind.OFFICE : AppearanceSheet.Kind.TEXT;
    AppearanceSheet.show(this, style, kind, this::restyle);
  }

  private void restyle(AppearanceSheet.Change change) {
    if (renderer == null || isDestroyed()) return;
    if (change == AppearanceSheet.Change.SIZE) {
      text().resize(style);
      return;
    }
    if (change == AppearanceSheet.Change.PAPER) {
      dressBars();
      updatePosition();
    }
    if (current instanceof PagesView) {
      ((PagesView) current).setStyle(style);
      root.setBackgroundColor(style.desk);
    } else {
      if (isText() && !loading) model.place = text().place();
      show();
    }
  }

  // ---- Bookmarks ----

  private Bookmarks.Mark markHere() {
    if (!isText()) return bookmarks.find(model.page, 0, 1);
    float place = text().place(), screen = text().screen();
    return bookmarks.find(model.page, place - screen * .1f, place + screen * .9f);
  }

  private void updateBookmark() {
    if (document == null) return;
    boolean now =
        isOffice()
            ? officeBookmarks.find(office().stateSnapshot()) != null
            : markHere() != null;
    if (now == marked) return;
    marked = now;
    toolbar
        .getMenu()
        .findItem(R.id.reader_bookmark)
        .setIcon(marked ? R.drawable.ic_bookmark_filled : R.drawable.ic_bookmark)
        .setTitle(marked ? R.string.reader_bookmark_remove : R.string.reader_bookmark_add);
  }

  private void toggleBookmark() {
    if (loading) return;
    boolean remove = marked;
    if (isOffice()) {
      String state = office().stateSnapshot();
      if (remove) officeBookmarks.remove(officeBookmarks.find(state));
      else officeBookmarks.add(getString(R.string.reader_bookmark), state);
    } else if (remove) bookmarks.remove(markHere());
    else bookmarks.add(new Bookmarks.Mark(model.page, isText() ? text().place() : 0));
    updateBookmark();
    say(remove ? R.string.reader_bookmark_removed : R.string.reader_bookmark_added);
  }

  private void showBookmarks() {
    boolean office = isOffice();
    BookmarksSheet.show(
        style.wrap(this),
        new BookmarksSheet.Marks() {
          @Override
          public List<String> names() {
            List<String> names = new ArrayList<>();
            if (office) for (OfficeBookmarks.Mark mark : officeBookmarks.all()) names.add(mark.name);
            else for (Bookmarks.Mark mark : bookmarks.all()) names.add(name(mark));
            return names;
          }

          @Override
          public void open(int index) {
            if (renderer == null) return;
            if (office) office().restoreState(officeBookmarks.all().get(index).state);
            else goTo(bookmarks.all().get(index));
          }

          @Override
          public void remove(int index) {
            if (office) officeBookmarks.remove(officeBookmarks.all().get(index));
            else bookmarks.remove(bookmarks.all().get(index));
            updateBookmark();
          }
        });
  }

  private String name(Bookmarks.Mark mark) {
    int percent = Math.round(mark.place * 100);
    if (!isText()) return getString(R.string.reader_page, mark.page + 1);
    if (renderer.pageCount() == 1) return getString(R.string.reader_percent, percent);
    return percent == 0
        ? getString(R.string.reader_chapter, mark.page + 1)
        : getString(R.string.reader_chapter_place, mark.page + 1, percent);
  }

  // ---- Search ----

  private void createFinder() {
    finder = part(R.id.reader_finder, R.id.reader_finder_stub);
    findText = finder.findViewById(R.id.find_text);
    findCount = finder.findViewById(R.id.find_count);
    Runnable later = this::search;
    findText.addTextChangedListener(
        new TextWatcher() {
          @Override
          public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

          @Override
          public void onTextChanged(CharSequence s, int start, int before, int count) {}

          @Override
          public void afterTextChanged(Editable s) {
            findText.removeCallbacks(later);
            if (finding) findText.postDelayed(later, 250);
          }
        });
    findText.setOnEditorActionListener(
        (v, action, event) -> {
          text().searchNext(true);
          keyboard(false);
          return true;
        });
    finder.findViewById(R.id.find_close).setOnClickListener(v -> closeFinder());
    finder.findViewById(R.id.find_previous).setOnClickListener(v -> text().searchNext(false));
    finder.findViewById(R.id.find_next).setOnClickListener(v -> text().searchNext(true));
  }

  private void openFinder() {
    if (finder == null) createFinder();
    finding = true;
    updateBack();
    findText.setHint(
        isText() && renderer.pageCount() > 1 ? R.string.find_chapter : R.string.find_document);
    toolbar.setVisibility(View.INVISIBLE);
    finder.setVisibility(View.VISIBLE);
    findText.requestFocus();
    keyboard(true);
  }

  private void search() {
    if (!finding || !(renderer instanceof HtmlRenderer)) return;
    String wanted = findText.getText().toString();
    text()
        .search(
            wanted,
            (index, count, done) -> {
              if (!finding || !done) return;
              findCount.setText(
                  wanted.isEmpty()
                      ? ""
                      : count == 0
                          ? getString(R.string.find_nothing)
                          : getString(R.string.find_count, index + 1, count));
            });
    if (wanted.isEmpty()) findCount.setText("");
  }

  private void closeFinder() {
    finding = false;
    updateBack();
    keyboard(false);
    findText.setText("");
    findCount.setText("");
    if (renderer instanceof HtmlRenderer) text().clearSearch();
    finder.setVisibility(View.GONE);
    toolbar.setVisibility(View.VISIBLE);
  }

  private void keyboard(boolean visible) {
    WindowInsetsControllerCompat system = WindowCompat.getInsetsController(getWindow(), findText);
    if (visible) system.show(WindowInsetsCompat.Type.ime());
    else system.hide(WindowInsetsCompat.Type.ime());
  }

  // ---- Saving and life cycle ----

  /** Another app sends a document while one is still on the screen. */
  @Override
  protected void onNewIntent(@NonNull Intent intent) {
    super.onNewIntent(intent);
    if (intent.filterEquals(getIntent())
        && intent.getLongExtra("document_id", -1) == getIntent().getLongExtra("document_id", -1))
      return;
    setIntent(intent);
    save();
    document = null;
    getViewModelStore().clear();
    recreate();
  }

  private void saveSoon() {
    root.removeCallbacks(save);
    root.postDelayed(save, 1000);
  }

  private void save() {
    root.removeCallbacks(save);
    if (document == null || current == null || loading) return;
    if (isText()) model.place = text().place();
    model.save(
        isOffice()
            ? -1
            : isText()
                ? text().percent()
                : Math.round((model.page + 1) * 100f / renderer.pageCount()));
  }

  @Override
  protected void onResume() {
    super.onResume();
    if (current instanceof WebView) ((WebView) current).onResume();
  }

  @Override
  protected void onPause() {
    save();
    if (current instanceof WebView) ((WebView) current).onPause();
    super.onPause();
  }

  @Override
  protected void onDestroy() {
    root.removeCallbacks(save);
    root.removeCallbacks(showProgress);
    if (renderer != null) renderer.detach();
    discardAll();
    super.onDestroy();
  }
}
