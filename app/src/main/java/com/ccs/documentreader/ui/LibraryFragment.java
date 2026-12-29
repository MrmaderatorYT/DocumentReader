// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader.ui;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Rect;
import android.net.Uri;
import android.os.Bundle;
import android.os.Looper;
import android.os.MessageQueue;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.widget.PopupMenu;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.*;
import com.ccs.documentreader.R;
import com.ccs.documentreader.ReaderActivity;
import com.ccs.documentreader.domain.Document;
import com.google.android.material.appbar.AppBarLayout;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton;
import com.google.android.material.navigation.NavigationBarView;
import com.google.android.material.snackbar.Snackbar;
import java.util.*;

/** The shelf: every document of the library, or only the favourite ones. */
public final class LibraryFragment extends Fragment implements Section, DocumentAdapter.Actions {
  private static final String FAVORITES = "favorites", SELECTED = "selected";
  private static final int RECENT = 8;

  /** Filter chips and section titles in the order of the categories in {@link Document}. */
  private static final int[] FILTERS = {
    R.id.filter_all, R.id.filter_books, R.id.filter_documents, R.id.filter_data, R.id.filter_comics
  };

  private static final int[] SECTIONS = {
    R.string.section_all,
    R.string.category_books,
    R.string.category_documents,
    R.string.category_data,
    R.string.category_comics
  };
  private static final int[] SORTS = {
    R.string.sort_name, R.string.sort_new, R.string.sort_large, R.string.sort_format,
    R.string.sort_recent
  };

  private final ActivityResultLauncher<String[]> files =
      registerForActivityResult(
          new ActivityResultContracts.OpenMultipleDocuments(),
          uris -> {
            if (!uris.isEmpty()) model().importFiles(uris);
          });
  private final ActivityResultLauncher<Uri> folder =
      registerForActivityResult(
          new ActivityResultContracts.OpenDocumentTree(),
          uri -> {
            if (uri != null) model().scan(uri);
          });

  private final Set<Long> selected = new HashSet<>();
  private final OnBackPressedCallback back =
      new OnBackPressedCallback(false) {
        @Override
        public void handleOnBackPressed() {
          if (selected.isEmpty()) search.setText("");
          else clearSelection();
        }
      };

  private SharedPreferences preferences;
  private List<Document> all;
  private String query = "";
  private int category, sort, prepared;
  private boolean favorites, grid, rail, busy;

  private RecyclerView list;
  private DocumentAdapter documents, recent;
  private SingleViewAdapter header, empty;
  private AppBarLayout appBar;
  private View heading, pinned, searchBox, searchClear, selection, progress, headerView, emptyView;
  private EditText search;
  private TextView subtitle, selectionCount, sectionTitle;
  private ChipGroup filters;
  private MaterialButton arrangement, addInline;
  private ExtendedFloatingActionButton add;

  public static LibraryFragment create(boolean favorites) {
    LibraryFragment fragment = new LibraryFragment();
    Bundle arguments = new Bundle();
    arguments.putBoolean(FAVORITES, favorites);
    fragment.setArguments(arguments);
    return fragment;
  }

  private LibraryViewModel model() {
    return new ViewModelProvider(requireActivity()).get(LibraryViewModel.class);
  }

  @Override
  public void onCreate(Bundle state) {
    super.onCreate(state);
    favorites = requireArguments().getBoolean(FAVORITES);
    preferences = requireContext().getSharedPreferences("settings", Context.MODE_PRIVATE);
    grid = preferences.getBoolean("grid", true);
    sort = preferences.getInt("sort", 0);
    if (state != null && state.getLongArray(SELECTED) != null)
      for (long id : state.getLongArray(SELECTED)) selected.add(id);
  }

  @Override
  public void onSaveInstanceState(@NonNull Bundle state) {
    super.onSaveInstanceState(state);
    long[] ids = new long[selected.size()];
    int i = 0;
    for (long id : selected) ids[i++] = id;
    state.putLongArray(SELECTED, ids);
  }

  @Override
  public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup parent, Bundle state) {
    return inflater.inflate(R.layout.fragment_library, parent, false);
  }

  /** Lint takes the short list of the header for the main one, which fills the screen. */
  @SuppressLint("InvalidSetHasFixedSize")
  @Override
  public void onViewCreated(@NonNull View root, Bundle state) {
    rail = getResources().getBoolean(R.bool.navigation_rail);
    list = root.findViewById(R.id.documents);
    list.setHasFixedSize(true);
    appBar = root.findViewById(R.id.app_bar);
    heading = root.findViewById(R.id.heading);
    pinned = root.findViewById(R.id.pinned);
    subtitle = root.findViewById(R.id.subtitle);
    progress = root.findViewById(R.id.busy);
    ((TextView) root.findViewById(R.id.title))
        .setText(favorites ? R.string.favorites_title : R.string.library_title);
    setUpAdding(root);
    setUpSearch(root);
    setUpSelection(root);
    setUpList(root);
    setUpInsets(root);
    requireActivity().getOnBackPressedDispatcher().addCallback(getViewLifecycleOwner(), back);

    LibraryViewModel model = model();
    model
        .documents()
        .observe(
            getViewLifecycleOwner(),
            value -> {
              all = value;
              render(false);
            });
    model
        .busy()
        .observe(
            getViewLifecycleOwner(),
            value -> {
              busy = value;
              render(false);
            });
    model
        .message()
        .observe(
            getViewLifecycleOwner(),
            message -> {
              if (message == null || isHidden()) return;
              Snackbar note = Snackbar.make(root, message, Snackbar.LENGTH_LONG);
              if (add.getVisibility() == View.VISIBLE) note.setAnchorView(add);
              note.show();
              model.messageShown();
            });
  }

  private void setUpAdding(View root) {
    add = root.findViewById(R.id.add);
    addInline = root.findViewById(R.id.add_inline);
    add.setOnClickListener(v -> files.launch(new String[] {"*/*"}));
    addInline.setOnClickListener(v -> files.launch(new String[] {"*/*"}));
  }

  private void setUpSearch(View root) {
    searchBox = root.findViewById(R.id.search_box);
    search = root.findViewById(R.id.search);
    searchClear = root.findViewById(R.id.search_clear);
    searchClear.setOnClickListener(v -> search.setText(""));
    searchBox.setOnClickListener(
        v -> {
          search.requestFocus();
          keyboard().showSoftInput(search, 0);
        });
    search.setOnFocusChangeListener((v, focused) -> showAdding());
    search.setOnEditorActionListener(
        (v, action, event) -> {
          if (action != EditorInfo.IME_ACTION_SEARCH) return false;
          closeKeyboard();
          return true;
        });
    search.addTextChangedListener(
        new TextWatcher() {
          @Override
          public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

          @Override
          public void onTextChanged(CharSequence s, int start, int before, int count) {}

          @Override
          public void afterTextChanged(Editable text) {
            if (query.contentEquals(text)) return;
            query = text.toString();
            render(true);
          }
        });
  }

  private InputMethodManager keyboard() {
    return (InputMethodManager) requireContext().getSystemService(Context.INPUT_METHOD_SERVICE);
  }

  private void closeKeyboard() {
    keyboard().hideSoftInputFromWindow(search.getWindowToken(), 0);
    search.clearFocus();
  }

  private void setUpSelection(View root) {
    selection = root.findViewById(R.id.selection);
    selectionCount = root.findViewById(R.id.selection_count);
    root.findViewById(R.id.selection_close).setOnClickListener(v -> clearSelection());
    root.findViewById(R.id.selection_all)
        .setOnClickListener(
            v -> {
              for (Document d : documents.getCurrentList()) selected.add(d.id);
              selectionChanged();
            });
    root.findViewById(R.id.selection_remove)
        .setOnClickListener(
            v ->
                new MaterialAlertDialogBuilder(requireContext())
                    .setTitle(R.string.remove_many_title)
                    .setMessage(R.string.remove_many_message)
                    .setPositiveButton(
                        R.string.remove,
                        (dialog, which) -> {
                          model().remove(selected);
                          clearSelection();
                        })
                    .setNegativeButton(R.string.cancel, null)
                    .show());
  }

  private void setUpList(View root) {
    // The rows below need it to be inflated with the right size.
    GridLayoutManager layout = new GridLayoutManager(requireContext(), 2);
    list.setLayoutManager(layout);
    LayoutInflater inflater = getLayoutInflater();
    headerView = inflater.inflate(R.layout.library_header, list, false);
    emptyView = inflater.inflate(R.layout.item_empty, list, false);
    header = new SingleViewAdapter(headerView);
    empty = new SingleViewAdapter(emptyView);
    documents = new DocumentAdapter(cardLayout(), selected, this);
    list.setAdapter(new ConcatAdapter(header, documents, empty));
    // Enough cards for a whole screen after a filter change. The list numbers its types itself.
    for (int type = 0; type < 5; type++) list.getRecycledViewPool().setMaxRecycledViews(type, 24);
    ((SimpleItemAnimator) list.getItemAnimator()).setSupportsChangeAnimations(false);

    layout.setSpanSizeLookup(
        new GridLayoutManager.SpanSizeLookup() {
          @Override
          public int getSpanSize(int position) {
            return isDocument(position) ? 1 : layout.getSpanCount();
          }

          @Override
          public int getSpanIndex(int position, int spans) {
            return isDocument(position) ? (position - header.getItemCount()) % spans : 0;
          }

          private boolean isDocument(int position) {
            int index = position - header.getItemCount();
            return index >= 0 && index < documents.getItemCount();
          }
        });
    list.addItemDecoration(new Spacing());
    list.addOnLayoutChangeListener(
        (v, l, t, r, b, oldL, oldT, oldR, oldB) -> {
          if (r - l != oldR - oldL) v.post(this::fitColumns);
        });
    list.addOnScrollListener(
        new RecyclerView.OnScrollListener() {
          @Override
          public void onScrolled(@NonNull RecyclerView v, int dx, int dy) {
            if (dy > 0) add.shrink();
            else if (dy < 0) add.extend();
          }

          @Override
          public void onScrollStateChanged(@NonNull RecyclerView v, int state) {
            if (state == RecyclerView.SCROLL_STATE_DRAGGING && search.hasFocus()) closeKeyboard();
          }
        });

    RecyclerView strip = headerView.findViewById(R.id.recent);
    recent = new DocumentAdapter(R.layout.item_recent, Collections.emptySet(), this);
    strip.setAdapter(recent);
    strip.setLayoutManager(
        new LinearLayoutManager(requireContext(), LinearLayoutManager.HORIZONTAL, false));
    int gap = Views.dp(requireContext(), 12);
    strip.addItemDecoration(
        new RecyclerView.ItemDecoration() {
          @Override
          public void getItemOffsets(
              @NonNull Rect out,
              @NonNull View v,
              @NonNull RecyclerView parent,
              @NonNull RecyclerView.State state) {
            if (parent.getChildAdapterPosition(v) < state.getItemCount() - 1) out.right = gap;
          }
        });
    sectionTitle = headerView.findViewById(R.id.section_title);
    filters = headerView.findViewById(R.id.filters);
    filters.setOnCheckedStateChangeListener(
        (group, ids) -> {
          for (int i = 0; i < FILTERS.length; i++) if (ids.contains(FILTERS[i])) category = i;
          render(true);
        });
    headerView.findViewById(R.id.add_folder).setOnClickListener(v -> folder.launch(null));
    headerView.findViewById(R.id.sort).setOnClickListener(this::chooseSort);
    arrangement = headerView.findViewById(R.id.arrangement);
    arrangement.setOnClickListener(
        v -> {
          grid = !grid;
          preferences.edit().putBoolean("grid", grid).apply();
          documents.setLayout(cardLayout());
          fitColumns();
          render(false);
        });
  }

  private int cardLayout() {
    return grid ? R.layout.item_document_grid : R.layout.item_document_list;
  }

  private void chooseSort(View anchor) {
    PopupMenu menu = new PopupMenu(requireContext(), anchor);
    for (int i = 0; i < SORTS.length; i++)
      menu.getMenu().add(0, i, i, SORTS[i]).setCheckable(true).setChecked(i == sort);
    menu.getMenu().setGroupCheckable(0, true, true);
    menu.setOnMenuItemClickListener(
        item -> {
          sort = item.getItemId();
          preferences.edit().putInt("sort", sort).apply();
          render(true);
          return true;
        });
    menu.show();
  }

  private void setUpInsets(View root) {
    int margin = getResources().getDimensionPixelSize(R.dimen.screen_margin);
    View filtersScroll = headerView.findViewById(R.id.filters_scroll);
    for (View v :
        new View[] {
          heading,
          pinned,
          filtersScroll,
          headerView.findViewById(R.id.recent_title),
          headerView.findViewById(R.id.recent),
          headerView.findViewById(R.id.tools)
        }) v.setPadding(margin, v.getPaddingTop(), margin, v.getPaddingBottom());
    int below = Views.dp(requireContext(), rail ? 24 : 96);
    ViewCompat.setOnApplyWindowInsetsListener(
        root,
        (v, insets) -> {
          Insets bars =
              insets.getInsets(
                  WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
          appBar.setPadding(0, bars.top, 0, 0);
          list.setPadding(
              list.getPaddingLeft(), 0, list.getPaddingRight(), below + (rail ? bars.bottom : 0));
          return insets;
        });
    appBar.addOnOffsetChangedListener(
        (bar, offset) ->
            // The heading leaves under the status bar, so it fades before it gets there.
            heading.setAlpha(1 - Math.min(1, -offset / (heading.getHeight() * .6f + 1))));
  }

  /** As many columns as fit, with centred content on very wide windows. */
  private void fitColumns() {
    if (list == null || list.getWidth() == 0) return;
    int side =
        Math.max(
            0,
            (list.getWidth() - getResources().getDimensionPixelSize(R.dimen.content_max_width)) / 2);
    if (list.getPaddingLeft() != side) {
      list.setPadding(side, list.getPaddingTop(), side, list.getPaddingBottom());
      int margin = getResources().getDimensionPixelSize(R.dimen.screen_margin);
      for (View v : new View[] {heading, pinned})
        v.setPadding(side + margin, v.getPaddingTop(), side + margin, v.getPaddingBottom());
    }
    int gap = getResources().getDimensionPixelSize(R.dimen.grid_gap),
        room =
            list.getWidth()
                - 2 * side
                - 2 * getResources().getDimensionPixelSize(R.dimen.screen_margin);
    float text = Math.max(1, Math.min(1.6f, getResources().getConfiguration().fontScale));
    int spans =
        grid
            ? Math.max(
                1,
                (room + gap)
                    / Math.round(
                        getResources().getDimensionPixelSize(R.dimen.cover_min_width) * text + gap))
            : Math.max(1, room / Math.round(Views.dp(requireContext(), 420) * text));
    GridLayoutManager layout = (GridLayoutManager) list.getLayoutManager();
    if (layout.getSpanCount() != spans) layout.setSpanCount(spans);
    list.invalidateItemDecorations();
  }

  /** Equal gaps between cards and screen margins at the sides; the header spans the full width. */
  private final class Spacing extends RecyclerView.ItemDecoration {
    private final int margin = getResources().getDimensionPixelSize(R.dimen.screen_margin),
        gap = getResources().getDimensionPixelSize(R.dimen.grid_gap),
        below = Views.dp(requireContext(), 8);

    @Override
    public void getItemOffsets(
        @NonNull Rect out,
        @NonNull View v,
        @NonNull RecyclerView parent,
        @NonNull RecyclerView.State state) {
      if (!(parent.getChildViewHolder(v) instanceof DocumentAdapter.Holder)) return;
      int spans = ((GridLayoutManager) parent.getLayoutManager()).getSpanCount();
      int column = ((GridLayoutManager.LayoutParams) v.getLayoutParams()).getSpanIndex();
      // Each cell gives up the same total width, only its split between the sides differs.
      int start = margin + column * (gap - 2 * margin) / spans;
      int end = (2 * margin + (spans - 1) * gap) / spans - start;
      boolean rtl = parent.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
      out.set(rtl ? end : start, 0, rtl ? start : end, grid ? below : 0);
    }
  }

  @Override
  public void onHiddenChanged(boolean hidden) {
    if (hidden) back.setEnabled(false);
    else render(false);
  }

  @Override
  public void onResume() {
    super.onResume();
    model().refresh();
  }

  @Override
  public void onDestroyView() {
    super.onDestroyView();
    list.setAdapter(null);
    list = null;
  }

  @Override
  public void scrollToTop() {
    if (list == null) return;
    appBar.setExpanded(true, true);
    // A long list is brought near first, otherwise the animation would run for seconds.
    GridLayoutManager layout = (GridLayoutManager) list.getLayoutManager();
    int near = layout.getSpanCount() * 6;
    if (layout.findFirstVisibleItemPosition() > near) list.scrollToPosition(near);
    list.smoothScrollToPosition(0);
  }

  private void render(boolean fromStart) {
    if (list == null || all == null || isHidden()) return;
    String text = query.trim().toLowerCase(Locale.ROOT);
    int[] counts = new int[FILTERS.length];
    int total = 0;
    List<Document> shown = new ArrayList<>(), reading = new ArrayList<>();
    Set<Long> available = new HashSet<>();
    for (Document d : all) {
      available.add(d.id);
      if (favorites && !d.favorite) continue;
      total++;
      int group = Document.category(d.format);
      counts[group]++;
      if ((category == 0 || group == category) && (text.isEmpty() || d.matches(text))) shown.add(d);
      if (d.opened > 0 && d.progress < 100) reading.add(d);
    }
    if (category != 0 && counts[category] == 0 && total > 0) {
      filters.check(R.id.filter_all);
      return;
    }
    selected.retainAll(available);
    sort(shown);

    boolean browsing = text.isEmpty() && category == 0;
    subtitle.setText(
        total > 0
            ? documentCount(total)
            : getString(favorites ? R.string.favorites_subtitle : R.string.library_subtitle));
    Views.show(pinned, total > 0 || busy);
    Views.show(searchClear, !query.isEmpty());
    Views.show(progress, busy);
    sectionTitle.setText(
        text.isEmpty() ? getString(SECTIONS[category]) : getString(R.string.section_found, shown.size()));
    arrangement.setIconResource(grid ? R.drawable.ic_list : R.drawable.ic_grid);
    arrangement.setContentDescription(getString(grid ? R.string.show_list : R.string.show_grid));
    int groups = 0;
    for (int i = 1; i < FILTERS.length; i++) {
      Views.show(headerView.findViewById(FILTERS[i]), counts[i] > 0);
      if (counts[i] > 0) groups++;
    }
    Views.show(headerView.findViewById(R.id.filters_scroll), groups > 1);
    Views.show(headerView.findViewById(R.id.add_folder), !favorites);
    Views.show(
        headerView.findViewById(R.id.recent_block),
        browsing && !favorites && selected.isEmpty() && !reading.isEmpty());
    Collections.sort(reading, (a, b) -> Long.compare(b.opened, a.opened));
    recent.submitList(new ArrayList<>(reading.subList(0, Math.min(RECENT, reading.size()))));

    showSelection();
    showAdding();
    if (shown.isEmpty()) showEmpty(total == 0);
    header.setVisible(total > 0);
    empty.setVisible(shown.isEmpty());
    documents.submitList(
        shown,
        () -> {
          if (list == null) return;
          // A card that has moved to another column would keep the gaps of its old one.
          list.invalidateItemDecorations();
          if (fromStart) list.scrollToPosition(0);
          if (prepared == cardLayout() || documents.getItemCount() == 0) return;
          prepared = cardLayout();
          list.postDelayed(this::prepareCards, 400);
        });
  }

  /**
   * Makes the cards of the next rows while nothing else happens, one at a time. Otherwise the first
   * swipe would have to wait for all of them.
   */
  private void prepareCards() {
    if (list == null) return;
    int rows = 3, cards = Math.min(24, rows * ((GridLayoutManager) list.getLayoutManager()).getSpanCount());
    Looper.myQueue()
        .addIdleHandler(
            new MessageQueue.IdleHandler() {
              private int left = cards;

              @Override
              public boolean queueIdle() {
                if (list == null
                    || documents.getItemCount() == 0
                    || list.getScrollState() != RecyclerView.SCROLL_STATE_IDLE) return false;
                RecyclerView.Adapter<?> adapter = list.getAdapter();
                list.getRecycledViewPool()
                    .putRecycledView(
                        adapter.createViewHolder(
                            list, adapter.getItemViewType(header.getItemCount())));
                // Without a message in the queue it would not become idle again.
                list.post(() -> {});
                return --left > 0;
              }
            });
  }

  /** The list arrives in alphabetical order, which stays inside equal groups. */
  private void sort(List<Document> shown) {
    if (sort == 0) return;
    Collections.sort(
        shown,
        (a, b) ->
            sort == 1
                ? Long.compare(b.added, a.added)
                : sort == 2
                    ? Long.compare(b.size, a.size)
                    : sort == 3
                        ? a.format.compareTo(b.format)
                        : Long.compare(b.opened, a.opened));
  }

  private static String documentCount(int count) {
    return count + (count == 1 ? " document" : " documents");
  }

  private void showSelection() {
    boolean selecting = !selected.isEmpty();
    Views.show(selection, selecting);
    searchBox.setVisibility(selecting ? View.INVISIBLE : View.VISIBLE);
    selectionCount.setText(getString(R.string.selected_count, selected.size()));
    back.setEnabled(selecting || !query.isEmpty());
  }

  private void showAdding() {
    if (all == null) return;
    boolean filled = false;
    for (Document d : all) if (!favorites || d.favorite) filled = true;
    boolean possible = filled && !favorites;
    Views.show(addInline, possible && rail);
    addInline.setEnabled(!busy);
    add.setEnabled(!busy);
    if (rail) return;
    if (possible && selected.isEmpty() && query.isEmpty() && !search.hasFocus()) add.show();
    else if (add.getVisibility() == View.VISIBLE) add.hide();
  }

  private void showEmpty(boolean nothingYet) {
    ImageView art = emptyView.findViewById(R.id.empty_art);
    art.setImageResource(nothingYet ? R.drawable.illustration_books : R.drawable.ic_search);
    art.setImageTintList(
        nothingYet
            ? null
            : android.content.res.ColorStateList.valueOf(
                Views.color(requireContext(), androidx.appcompat.R.attr.colorPrimary)));
    ViewGroup.LayoutParams size = art.getLayoutParams();
    size.width = Views.dp(requireContext(), nothingYet ? 184 : 56);
    size.height = Views.dp(requireContext(), nothingYet ? 144 : 56);
    art.setLayoutParams(size);
    ((TextView) emptyView.findViewById(R.id.empty_title))
        .setText(
            !nothingYet
                ? R.string.empty_search_title
                : favorites ? R.string.empty_favorites_title : R.string.empty_library_title);
    ((TextView) emptyView.findViewById(R.id.empty_text))
        .setText(
            !nothingYet
                ? R.string.empty_search_text
                : favorites ? R.string.empty_favorites_text : R.string.empty_library_text);
    MaterialButton action = emptyView.findViewById(R.id.empty_action),
        folders = emptyView.findViewById(R.id.empty_folder);
    action.setText(
        !nothingYet
            ? R.string.empty_search_action
            : favorites ? R.string.empty_favorites_action : R.string.empty_library_action);
    action.setIconResource(nothingYet && !favorites ? R.drawable.ic_add : 0);
    action.setEnabled(!busy);
    action.setOnClickListener(
        v -> {
          if (!nothingYet) {
            filters.check(R.id.filter_all);
            search.setText("");
          } else if (favorites)
            ((NavigationBarView) requireActivity().findViewById(R.id.navigation))
                .setSelectedItemId(R.id.library);
          else files.launch(new String[] {"*/*"});
        });
    Views.show(folders, nothingYet && !favorites);
    folders.setEnabled(!busy);
    folders.setOnClickListener(v -> folder.launch(null));
  }

  private void selectionChanged() {
    documents.selectionChanged();
    render(false);
  }

  private void clearSelection() {
    selected.clear();
    selectionChanged();
  }

  @Override
  public void open(Document d) {
    closeKeyboard();
    startActivity(
        new Intent(requireContext(), ReaderActivity.class).putExtra("document_id", d.id));
  }

  @Override
  public void select(Document d) {
    if (!selected.remove(d.id)) selected.add(d.id);
    selectionChanged();
  }

  @Override
  public void menu(View anchor, Document d) {
    PopupMenu menu = new PopupMenu(requireContext(), anchor);
    menu.getMenu()
        .add(0, 1, 0, d.favorite ? R.string.favorite_remove : R.string.favorite_add);
    menu.getMenu().add(0, 2, 1, R.string.tags_edit);
    menu.getMenu().add(0, 3, 2, R.string.remove_from_library);
    menu.setOnMenuItemClickListener(
        item -> {
          if (item.getItemId() == 1) annotate(d, !d.favorite, d.tags);
          else if (item.getItemId() == 2)
            Views.prompt(
                requireContext(),
                R.string.tags_title,
                getString(R.string.tags_hint),
                d.tags,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES,
                1,
                R.string.save,
                tags -> annotate(d, d.favorite, tags.trim()));
          else
            new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.remove_one_title)
                .setMessage(R.string.remove_one_message)
                .setPositiveButton(
                    R.string.remove,
                    (dialog, which) -> model().remove(Collections.singletonList(d.id)))
                .setNegativeButton(R.string.cancel, null)
                .show();
          return true;
        });
    menu.show();
  }

  /** The list on screen keeps its own objects, so changes go through a copy. */
  private void annotate(Document d, boolean favorite, String tags) {
    Document changed = new Document();
    changed.id = d.id;
    changed.note = d.note;
    changed.favorite = favorite;
    changed.tags = tags;
    model().annotate(changed);
  }
}
