// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader.ui;

import android.content.*;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.Bundle;
import android.text.*;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import androidx.activity.result.*;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.*;
import com.ccs.documentreader.*;
import com.ccs.documentreader.data.CoverCache;
import com.ccs.documentreader.domain.Document;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.chip.*;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton;
import com.google.android.material.navigation.NavigationBarView;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.android.material.snackbar.Snackbar;
import java.util.*;

public final class LibraryFragment extends Fragment {
  private LibraryViewModel vm;
  private RecyclerView list;
  private DocumentAdapter adapter;
  private TextView subtitle, sectionTitle;
  private LinearLayout browsing, emptyBody;
  private FrameLayout empty;
  private MaterialButton viewButton;
  private ExtendedFloatingActionButton add;
  private LinearProgressIndicator progress;
  private EditText search;
  private ChipGroup chips;
  private int allChip;
  private String query = "";
  private int sort, category;
  private boolean grid, busy;
  private List<Document> all = Collections.emptyList();
  private SharedPreferences preferences;
  private LinearLayout recent, selectionTools;
  private TextView selectionCount;
  private final Set<Long> selected = new HashSet<>();
  private final ActivityResultLauncher<String[]> files =
      registerForActivityResult(
          new ActivityResultContracts.OpenMultipleDocuments(),
          uris -> {
            persist(uris);
            if (vm != null && !uris.isEmpty()) vm.importFiles(uris);
          });
  private final ActivityResultLauncher<Uri> folder =
      registerForActivityResult(
          new ActivityResultContracts.OpenDocumentTree(),
          uri -> {
            if (uri != null) {
              persist(Collections.singletonList(uri));
              vm.scan(uri);
            }
          });

  private boolean favorites() {
    return getArguments() != null && getArguments().getBoolean("favorites");
  }

  private void persist(List<Uri> uris) {
    for (Uri uri : uris)
      try {
        requireContext()
            .getContentResolver()
            .takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
      } catch (SecurityException ignored) {
      }
  }

  public View onCreateView(LayoutInflater inflater, ViewGroup parent, Bundle state) {
    Context c = requireContext();
    preferences = c.getSharedPreferences("settings", 0);
    grid = preferences.getBoolean("grid", true);
    sort = preferences.getInt("sort", 0);
    vm = new ViewModelProvider(requireActivity()).get(LibraryViewModel.class);
    FrameLayout root = new FrameLayout(c);
    root.setFocusableInTouchMode(true);
    ContentFrame bounded = new ContentFrame(c, 1040);
    int inset =
        Views.dp(c, getResources().getConfiguration().smallestScreenWidthDp >= 600 ? 28 : 16);
    bounded.setPadding(inset, 0, inset, 0);
    root.addView(bounded, new FrameLayout.LayoutParams(-1, -1));
    LinearLayout column = new LinearLayout(c);
    column.setOrientation(LinearLayout.VERTICAL);
    column.setPadding(0, Views.dp(c, 14), 0, 0);
    bounded.addView(column, new FrameLayout.LayoutParams(-1, -1));
    TextView title = Views.label(c, favorites() ? "Обрані документи" : "Бібліотека", 30, true);
    LinearLayout heading = new LinearLayout(c);
    heading.setGravity(Gravity.CENTER_VERTICAL);
    heading.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
    column.addView(heading);
    Views.gap(column, 6);
    subtitle = Views.secondary(c, "Ваш простір для книг і документів", 14);
    column.addView(subtitle);
    Views.gap(column, 22);
    progress = new LinearProgressIndicator(c);
    progress.setIndeterminate(true);
    progress.setVisibility(View.GONE);
    column.addView(progress, new LinearLayout.LayoutParams(-1, Views.dp(c, 3)));
    browsing = new LinearLayout(c);
    browsing.setOrientation(LinearLayout.VERTICAL);
    column.addView(browsing);
    MaterialCardView searchBox = Views.card(c);
    searchBox.setRadius(Views.dp(c, 16));
    searchBox.setStrokeWidth(0);
    searchBox.setCardBackgroundColor(
        Views.color(c, com.google.android.material.R.attr.colorSurfaceContainerHigh));
    LinearLayout searchRow = new LinearLayout(c);
    searchRow.setGravity(Gravity.CENTER_VERTICAL);
    searchRow.setPadding(Views.dp(c, 16), 0, Views.dp(c, 4), 0);
    searchBox.addView(searchRow);
    ImageView searchIcon = icon(c, R.drawable.ic_search);
    searchRow.addView(searchIcon, new LinearLayout.LayoutParams(Views.dp(c, 22), Views.dp(c, 22)));
    search = new EditText(c);
    search.setSingleLine(true);
    search.setTextSize(16);
    search.setBackground(null);
    search.setHint("Пошук у бібліотеці");
    search.setTextColor(Views.color(c, com.google.android.material.R.attr.colorOnSurface));
    search.setHintTextColor(
        Views.color(c, com.google.android.material.R.attr.colorOnSurfaceVariant));
    search.setPadding(Views.dp(c, 12), 0, Views.dp(c, 12), 0);
    search.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
    searchRow.addView(search, new LinearLayout.LayoutParams(0, Views.dp(c, 56), 1));
    search.setOnEditorActionListener(
        (v, action, event) -> {
          if (action == android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH) {
            ((InputMethodManager) c.getSystemService(Context.INPUT_METHOD_SERVICE))
                .hideSoftInputFromWindow(search.getWindowToken(), 0);
            search.clearFocus();
            return true;
          }
          return false;
        });
    browsing.addView(searchBox, new LinearLayout.LayoutParams(-1, Views.dp(c, 56)));
    Views.gap(browsing, 12);
    HorizontalScrollView scroll = new HorizontalScrollView(c);
    scroll.setHorizontalScrollBarEnabled(false);
    chips = new ChipGroup(c);
    chips.setSingleLine(true);
    chips.setSingleSelection(true);
    chips.setSelectionRequired(true);
    chips.setChipSpacingHorizontal(Views.dp(c, 8));
    String[] categories = {"Усі", "Книги", "Документи", "Дані", "Комікси"};
    for (int n = 0; n < categories.length; n++) {
      final int selected = n;
      Chip chip = new Chip(c);
      chip.setId(View.generateViewId());
      if (n == 0) allChip = chip.getId();
      chip.setText(categories[n]);
      chip.setCheckable(true);
      chip.setChecked(n == category);
      chip.setEnsureMinTouchTargetSize(true);
      chip.setCheckedIconVisible(false);
      chip.setChipCornerRadius(Views.dp(c, 12));
      chip.setOnCheckedChangeListener(
          (button, checked) -> {
            if (checked) {
              category = selected;
              render();
            }
          });
      chips.addView(chip);
    }
    scroll.addView(chips);
    browsing.addView(scroll);
    LinearLayout tools = new LinearLayout(c);
    tools.setGravity(Gravity.CENTER_VERTICAL);
    sectionTitle = Views.label(c, "Усі документи", 16, true);
    tools.addView(sectionTitle, new LinearLayout.LayoutParams(0, Views.dp(c, 48), 1));
    sectionTitle.setGravity(Gravity.CENTER_VERTICAL);
    MaterialButton folderButton = Views.iconButton(c, R.drawable.ic_folder, "Додати папку");
    tools.addView(folderButton, new LinearLayout.LayoutParams(Views.dp(c, 48), Views.dp(c, 48)));
    folderButton.setOnClickListener(v -> folder.launch(null));
    MaterialButton sortButton = Views.iconButton(c, R.drawable.ic_sort, "Сортування документів");
    tools.addView(sortButton, new LinearLayout.LayoutParams(Views.dp(c, 48), Views.dp(c, 48)));
    sortButton.setOnClickListener(
        v ->
            new MaterialAlertDialogBuilder(c)
                .setTitle("Сортування")
                .setSingleChoiceItems(
                    new String[] {
                      "За назвою",
                      "Спочатку нові",
                      "Спочатку великі",
                      "За форматом",
                      "Нещодавно відкриті"
                    },
                    sort,
                    (dialog, n) -> {
                      sort = n;
                      preferences.edit().putInt("sort", n).apply();
                      dialog.dismiss();
                      render();
                    })
                .setNegativeButton("Скасувати", null)
                .show());
    viewButton = Views.iconButton(c, R.drawable.ic_list, "Показати списком");
    tools.addView(viewButton, new LinearLayout.LayoutParams(Views.dp(c, 48), Views.dp(c, 48)));
    viewButton.setOnClickListener(
        v -> {
          grid = !grid;
          preferences.edit().putBoolean("grid", grid).apply();
          adapter.notifyDataSetChanged();
          layoutGrid();
          render();
        });
    browsing.addView(tools);
    selectionTools = new LinearLayout(c);
    selectionTools.setGravity(Gravity.CENTER_VERTICAL);
    selectionCount = Views.label(c, "", 16, true);
    selectionTools.addView(selectionCount, new LinearLayout.LayoutParams(0, -2, 1));
    MaterialButton selectAll = Views.textButton(c, "Усі");
    selectAll.setOnClickListener(
        v -> {
          for (Document d : adapter.getCurrentList()) selected.add(d.id);
          render();
          adapter.notifyDataSetChanged();
        });
    selectionTools.addView(selectAll);
    MaterialButton removeSelected = Views.textButton(c, "Вилучити");
    removeSelected.setOnClickListener(
        v ->
            new MaterialAlertDialogBuilder(c)
                .setTitle("Вилучити вибрані документи?")
                .setMessage("Оригінальні файли залишаться на пристрої.")
                .setPositiveButton(
                    "Вилучити",
                    (dialog, which) -> {
                      vm.removeMany(selected);
                      selected.clear();
                      render();
                    })
                .setNegativeButton("Скасувати", null)
                .show());
    selectionTools.addView(removeSelected);
    MaterialButton cancelSelection = Views.textButton(c, "Скасувати");
    cancelSelection.setOnClickListener(
        v -> {
          selected.clear();
          render();
          adapter.notifyDataSetChanged();
        });
    selectionTools.addView(cancelSelection);
    column.addView(selectionTools);
    recent = new LinearLayout(c);
    recent.setOrientation(LinearLayout.VERTICAL);
    column.addView(recent);
    FrameLayout results = new FrameLayout(c);
    column.addView(results, new LinearLayout.LayoutParams(-1, 0, 1));
    list = new RecyclerView(c);
    list.setClipToPadding(false);
    boolean tablet = getResources().getConfiguration().smallestScreenWidthDp >= 600;
    list.setPadding(0, Views.dp(c, 4), 0, Views.dp(c, tablet ? 24 : 96));
    adapter = new DocumentAdapter();
    adapter.setHasStableIds(true);
    list.setAdapter(adapter);
    list.setLayoutManager(new GridLayoutManager(c, 2));
    if (list.getItemAnimator() instanceof SimpleItemAnimator)
      ((SimpleItemAnimator) list.getItemAnimator()).setSupportsChangeAnimations(false);
    results.addView(list, new FrameLayout.LayoutParams(-1, -1));
    list.addOnLayoutChangeListener(
        (v, l, t, r, b, ol, ot, or, ob) -> {
          if (r - l != or - ol) layoutGrid();
        });
    empty = new FrameLayout(c);
    results.addView(empty, new FrameLayout.LayoutParams(-1, -1));
    add = new ExtendedFloatingActionButton(c);
    add.setText("Додати файли");
    add.setAllCaps(false);
    add.setIconResource(R.drawable.ic_add);
    add.setContentDescription("Додати документи до бібліотеки");
    add.setOnClickListener(v -> files.launch(new String[] {"*/*"}));
    FrameLayout.LayoutParams fab =
        new FrameLayout.LayoutParams(-2, Views.dp(c, 56), Gravity.BOTTOM | Gravity.END);
    fab.setMargins(0, 0, Views.dp(c, 24), Views.dp(c, 20));
    if (tablet) heading.addView(add, new LinearLayout.LayoutParams(-2, Views.dp(c, 48)));
    else root.addView(add, fab);
    search.addTextChangedListener(
        new TextWatcher() {
          public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

          public void onTextChanged(CharSequence s, int start, int before, int count) {
            query = s.toString();
            render();
          }

          public void afterTextChanged(Editable text) {}
        });
    search.setText(query);
    return root;
  }

  public void onViewCreated(View root, Bundle state) {
    vm.documents.observe(
        getViewLifecycleOwner(),
        documents -> {
          all = documents;
          render();
        });
    vm.busy.observe(
        getViewLifecycleOwner(),
        value -> {
          busy = Boolean.TRUE.equals(value);
          render();
        });
    vm.message.observe(
        getViewLifecycleOwner(),
        message -> {
          if (message != null) {
            Snackbar.make(root, message, Snackbar.LENGTH_LONG).show();
            vm.message.setValue(null);
          }
        });
  }

  public void onResume() {
    super.onResume();
    if (vm != null) vm.refresh();
  }

  public void onDestroyView() {
    if (list != null) list.setAdapter(null);
    list = null;
    adapter = null;
    empty = null;
    search = null;
    super.onDestroyView();
  }

  private void layoutGrid() {
    if (list == null) return;
    int spans =
        grid ? Math.max(2, Math.min(5, list.getWidth() / Views.dp(requireContext(), 200))) : 1;
    if (getResources().getConfiguration().fontScale > 1.4f
        && list.getWidth() < Views.dp(requireContext(), 450)) spans = 1;
    GridLayoutManager layout = (GridLayoutManager) list.getLayoutManager();
    if (layout.getSpanCount() != spans) layout.setSpanCount(spans);
  }

  private String documentCount(int count) {
    int last = count % 10, hundred = count % 100;
    String word =
        hundred >= 11 && hundred <= 14
            ? "документів"
            : last == 1 ? "документ" : last >= 2 && last <= 4 ? "документи" : "документів";
    return count + " " + word;
  }

  private int group(String f) {
    if (f.matches("epub|fb2(\\.zip)?|mobi|azw3?|prc")) return 1;
    if (f.matches("csv|json|ya?ml|xlsx?")) return 3;
    if (f.matches("cb[rz]")) return 4;
    return 2;
  }

  private void render() {
    if (list == null || adapter == null) return;
    List<Document> filtered = new ArrayList<>();
    int eligible = 0;
    for (Document d : all) {
      if (favorites() && !d.favorite) continue;
      eligible++;
      if ((category == 0 || group(d.format) == category)
          && (d.name + " " + d.tags)
              .toLowerCase(Locale.ROOT)
              .contains(query.toLowerCase(Locale.ROOT))) filtered.add(d);
    }
    Collections.sort(
        filtered,
        (a, b) ->
            sort == 1
                ? Long.compare(b.added, a.added)
                : sort == 2
                    ? Long.compare(b.size, a.size)
                    : sort == 3
                        ? a.format.compareTo(b.format)
                        : sort == 4
                            ? Long.compare(b.opened, a.opened)
                            : a.name.compareToIgnoreCase(b.name));
    subtitle.setText(
        eligible == 0
            ? (favorites() ? "Тримайте улюблене під рукою" : "Ваш простір для книг і документів")
            : documentCount(eligible) + " · місце читання зберігається");
    sectionTitle.setText(
        query.isEmpty()
            ? (category == 0 ? "Усі документи" : "Вибрана категорія")
            : "Результати пошуку");
    viewButton.setIconResource(grid ? R.drawable.ic_list : R.drawable.ic_grid);
    viewButton.setContentDescription(grid ? "Показати списком" : "Показати сіткою");
    progress.setVisibility(busy ? View.VISIBLE : View.GONE);
    add.setEnabled(!busy);
    add.setVisibility(eligible > 0 && !favorites() ? View.VISIBLE : View.GONE);
    browsing.setVisibility(eligible > 0 ? View.VISIBLE : View.GONE);
    Set<Long> available = new HashSet<>();
    for (Document d : all) available.add(d.id);
    selected.retainAll(available);
    selectionTools.setVisibility(selected.isEmpty() ? View.GONE : View.VISIBLE);
    selectionCount.setText("Вибрано: " + selected.size());
    showRecent();
    adapter.submitList(filtered);
    layoutGrid();
    list.setVisibility(filtered.isEmpty() ? View.GONE : View.VISIBLE);
    empty.setVisibility(filtered.isEmpty() ? View.VISIBLE : View.GONE);
    if (filtered.isEmpty()) emptyState(eligible == 0);
  }

  private void showRecent() {
    recent.removeAllViews();
    if (favorites() || !query.isEmpty() || category != 0 || !selected.isEmpty()) {
      recent.setVisibility(View.GONE);
      return;
    }
    List<Document> reading = new ArrayList<>();
    for (Document d : all) if (d.opened > 0) reading.add(d);
    Collections.sort(reading, (a, b) -> Long.compare(b.opened, a.opened));
    recent.setVisibility(reading.isEmpty() ? View.GONE : View.VISIBLE);
    if (reading.isEmpty()) return;
    Context c = requireContext();
    recent.addView(Views.label(c, "Продовжити читання", 16, true));
    HorizontalScrollView scroll = new HorizontalScrollView(c);
    scroll.setHorizontalScrollBarEnabled(false);
    LinearLayout row = new LinearLayout(c);
    for (Document d : reading.subList(0, Math.min(3, reading.size()))) {
      MaterialButton button = Views.button(c, title(d) + "\n" + readingProgress(d));
      button.setMaxLines(2);
      button.setEllipsize(TextUtils.TruncateAt.END);
      LinearLayout.LayoutParams params =
          new LinearLayout.LayoutParams(Views.dp(c, 230), Views.dp(c, 68));
      params.setMargins(0, Views.dp(c, 8), Views.dp(c, 8), Views.dp(c, 12));
      row.addView(button, params);
      button.setOnClickListener(v -> open(d));
    }
    scroll.addView(row);
    recent.addView(scroll);
  }

  private String readingProgress(Document d) {
    return requireContext()
        .getSharedPreferences("reading-progress", 0)
        .getString(d.uri, "Місце читання збережено");
  }

  private void toggleSelection(long id) {
    if (!selected.remove(id)) selected.add(id);
    render();
    adapter.notifyDataSetChanged();
  }

  private void emptyState(boolean initial) {
    Context c = requireContext();
    empty.removeAllViews();
    ScrollView scroll = new ScrollView(c);
    scroll.setFillViewport(true);
    scroll.setClipToPadding(false);
    LinearLayout center = new LinearLayout(c);
    center.setOrientation(LinearLayout.VERTICAL);
    center.setGravity(Gravity.CENTER);
    center.setPadding(0, Views.dp(c, 12), 0, Views.dp(c, 32));
    scroll.addView(center, new ScrollView.LayoutParams(-1, -1));
    empty.addView(scroll, new FrameLayout.LayoutParams(-1, -1));
    ContentFrame width = new ContentFrame(c, 440);
    center.addView(width, new LinearLayout.LayoutParams(-1, -2));
    LinearLayout body = new LinearLayout(c);
    body.setOrientation(LinearLayout.VERTICAL);
    body.setGravity(Gravity.CENTER);
    body.setPadding(Views.dp(c, 20), Views.dp(c, 24), Views.dp(c, 20), Views.dp(c, 24));
    width.addView(body, new FrameLayout.LayoutParams(-1, -2));
    ImageView art = new ImageView(c);
    art.setImageResource(initial ? R.drawable.illustration_books : R.drawable.ic_search);
    if (!initial)
      art.setImageTintList(
          ColorStateList.valueOf(Views.color(c, androidx.appcompat.R.attr.colorPrimary)));
    art.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    body.addView(
        art,
        new LinearLayout.LayoutParams(
            Views.dp(c, initial ? 184 : 56), Views.dp(c, initial ? 144 : 56)));
    Views.gap(body, 24);
    TextView title =
        Views.label(
            c,
            initial
                ? (favorites() ? "Історії, до яких хочеться повертатися" : "Додайте першу книгу")
                : "Нічого не знайшли",
            24,
            true);
    title.setGravity(Gravity.CENTER);
    body.addView(title);
    Views.gap(body, 10);
    TextView description =
        Views.secondary(
            c,
            initial
                ? (favorites()
                    ? "Позначайте документи зірочкою, і вони з’являться тут."
                    : "Виберіть книгу, документ або папку.\nВаше місце читання завжди буде поруч.")
                : "Спробуйте іншу назву або змініть фільтр.",
            15);
    description.setGravity(Gravity.CENTER);
    description.setLineSpacing(Views.dp(c, 4), 1);
    body.addView(description);
    Views.gap(body, 24);
    MaterialButton primary =
        Views.button(
            c, initial ? (favorites() ? "До бібліотеки" : "Відкрити файл") : "Скинути пошук");
    primary.setIconResource(initial && !favorites() ? R.drawable.ic_add : R.drawable.ic_arrow);
    primary.setEnabled(!busy);
    body.addView(primary, new LinearLayout.LayoutParams(-2, Views.dp(c, 52)));
    primary.setOnClickListener(
        v -> {
          if (!initial) {
            category = 0;
            chips.check(allChip);
            search.setText("");
            render();
          } else if (favorites())
            ((NavigationBarView) requireActivity().findViewById(R.id.navigation))
                .setSelectedItemId(R.id.library);
          else files.launch(new String[] {"*/*"});
        });
    if (initial && !favorites()) {
      Views.gap(body, 4);
      MaterialButton secondary = Views.textButton(c, "Додати папку");
      secondary.setIconResource(R.drawable.ic_folder);
      secondary.setEnabled(!busy);
      secondary.setOnClickListener(v -> folder.launch(null));
      body.addView(secondary, new LinearLayout.LayoutParams(-2, Views.dp(c, 52)));
    }
  }

  private ImageView icon(Context c, int resource) {
    ImageView icon = new ImageView(c);
    icon.setImageResource(resource);
    icon.setImageTintList(
        ColorStateList.valueOf(
            Views.color(c, com.google.android.material.R.attr.colorOnSurfaceVariant)));
    icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    return icon;
  }

  private void open(Document d) {
    Intent intent = new Intent(requireContext(), ReaderActivity.class);
    intent.putExtra("document_id", d.id);
    startActivity(intent);
  }

  private Document annotations(Document d) {
    Document copy = new Document();
    copy.id = d.id;
    copy.tags = d.tags;
    copy.note = d.note;
    copy.favorite = d.favorite;
    return copy;
  }

  private void documentMenu(View anchor, Document d) {
    androidx.appcompat.widget.PopupMenu menu =
        new androidx.appcompat.widget.PopupMenu(requireContext(), anchor);
    menu.getMenu().add(0, 1, 0, d.favorite ? "Вилучити з обраного" : "Додати до обраного");
    menu.getMenu().add(0, 2, 1, "Редагувати теги");
    menu.getMenu().add(0, 3, 2, "Вилучити з бібліотеки");
    menu.setOnMenuItemClickListener(
        item -> {
          Document copy = annotations(d);
          if (item.getItemId() == 1) {
            copy.favorite = !copy.favorite;
            vm.annotate(copy);
          } else if (item.getItemId() == 2) {
            EditText input = new EditText(requireContext());
            input.setText(d.tags);
            input.setHint("Наприклад: робота, улюблене");
            new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Теги документа")
                .setView(input)
                .setPositiveButton(
                    "Зберегти",
                    (dialog, n) -> {
                      copy.tags = input.getText().toString().trim();
                      vm.annotate(copy);
                    })
                .setNegativeButton("Скасувати", null)
                .show();
          } else
            new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Вилучити документ?")
                .setMessage("Оригінальний файл залишиться на вашому пристрої.")
                .setPositiveButton("Вилучити", (dialog, n) -> vm.remove(d.id))
                .setNegativeButton("Скасувати", null)
                .show();
          return true;
        });
    menu.show();
  }

  private String title(Document d) {
    int suffix = d.format.length() + 1;
    return d.name.length() > suffix && d.name.toLowerCase(Locale.ROOT).endsWith("." + d.format)
        ? d.name.substring(0, d.name.length() - suffix)
        : d.name;
  }

  private final class DocumentAdapter
      extends androidx.recyclerview.widget.ListAdapter<Document, Holder> {
    DocumentAdapter() {
      super(
          new DiffUtil.ItemCallback<Document>() {
            public boolean areItemsTheSame(Document a, Document b) {
              return a.id == b.id;
            }

            public boolean areContentsTheSame(Document a, Document b) {
              return a.name.equals(b.name)
                  && a.format.equals(b.format)
                  && a.size == b.size
                  && a.favorite == b.favorite
                  && a.opened == b.opened
                  && a.position == b.position
                  && a.tags.equals(b.tags)
                  && a.note.equals(b.note);
            }
          });
    }

    public long getItemId(int position) {
      return getItem(position).id;
    }

    public int getItemViewType(int position) {
      return grid ? 1 : 0;
    }

    public Holder onCreateViewHolder(ViewGroup parent, int type) {
      Context c = parent.getContext();
      MaterialCardView card = Views.card(c);
      card.setClickable(true);
      card.setFocusable(true);
      RecyclerView.LayoutParams params = new RecyclerView.LayoutParams(-1, -2);
      params.setMargins(Views.dp(c, 4), Views.dp(c, 6), Views.dp(c, 4), Views.dp(c, 6));
      card.setLayoutParams(params);
      LinearLayout body = new LinearLayout(c);
      body.setOrientation(type == 1 ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
      body.setGravity(Gravity.CENTER_VERTICAL);
      body.setPadding(Views.dp(c, 12), Views.dp(c, 12), Views.dp(c, 12), Views.dp(c, 12));
      card.addView(body);
      FrameLayout cover = new FrameLayout(c);
      cover.setBackground(
          Views.rounded(
              c, Views.color(c, com.google.android.material.R.attr.colorSurfaceContainerHigh), 12));
      cover.setClipToOutline(true);
      body.addView(
          cover,
          new LinearLayout.LayoutParams(
              type == 1 ? -1 : Views.dp(c, 64), Views.dp(c, type == 1 ? 152 : 84)));
      LinearLayout words = new LinearLayout(c);
      words.setOrientation(LinearLayout.VERTICAL);
      LinearLayout.LayoutParams wordParams =
          new LinearLayout.LayoutParams(type == 1 ? -1 : 0, -2, type == 1 ? 0 : 1);
      if (type == 1) wordParams.topMargin = Views.dp(c, 12);
      else wordParams.leftMargin = Views.dp(c, 16);
      body.addView(words, wordParams);
      TextView name = Views.label(c, "", 16, true);
      name.setMaxLines(2);
      if (type == 1) name.setMinLines(2);
      name.setEllipsize(TextUtils.TruncateAt.END);
      words.addView(name);
      Views.gap(words, 6);
      TextView meta = Views.secondary(c, "", 12);
      meta.setMaxLines(1);
      meta.setEllipsize(TextUtils.TruncateAt.END);
      words.addView(meta);
      TextView reading = Views.label(c, "", 12, false);
      reading.setTextColor(Views.color(c, androidx.appcompat.R.attr.colorPrimary));
      Views.gap(words, 6);
      words.addView(reading);
      MaterialButton more = Views.iconButton(c, R.drawable.ic_more, "Дії з документом");
      if (type == 1) {
        FrameLayout.LayoutParams moreParams =
            new FrameLayout.LayoutParams(
                Views.dp(c, 48), Views.dp(c, 48), Gravity.TOP | Gravity.END);
        moreParams.setMargins(0, Views.dp(c, 4), Views.dp(c, 4), 0);
        more.setBackgroundTintList(
            ColorStateList.valueOf(
                Views.color(c, com.google.android.material.R.attr.colorSurfaceContainerLow)));
        more.setCornerRadius(Views.dp(c, 24));
        cover.addView(more, moreParams);
      } else body.addView(more, new LinearLayout.LayoutParams(Views.dp(c, 48), Views.dp(c, 48)));
      return new Holder(card, cover, name, meta, reading, more, type == 1);
    }

    public void onBindViewHolder(Holder holder, int position) {
      Document d = getItem(position);
      Context c = holder.itemView.getContext();
      for (int n = holder.cover.getChildCount() - 1; n >= 0; n--)
        if (holder.cover.getChildAt(n) != holder.more) holder.cover.removeViewAt(n);
      View art;
      java.io.File coverFile = CoverCache.file(c, d.id);
      if (coverFile.exists()) {
        ImageView image = new ImageView(c);
        image.setImageURI(Uri.fromFile(coverFile));
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        art = image;
      } else art = new DocumentCoverView(c, d);
      holder.cover.addView(art, 0, new FrameLayout.LayoutParams(-1, -1));
      holder.title.setText(title(d) + (d.favorite ? "  ★" : ""));
      holder.meta.setText(
          d.format.toUpperCase(Locale.ROOT)
              + " · "
              + android.text.format.Formatter.formatFileSize(c, d.size));
      holder.reading.setText(
          selected.contains(d.id)
              ? "✓ Вибрано"
              : d.opened > 0 ? readingProgress(d) : "Відкрити документ");
      ((MaterialCardView) holder.itemView)
          .setStrokeWidth(Views.dp(c, selected.contains(d.id) ? 3 : 1));
      ((MaterialCardView) holder.itemView)
          .setStrokeColor(
              Views.color(
                  c,
                  selected.contains(d.id)
                      ? androidx.appcompat.R.attr.colorPrimary
                      : com.google.android.material.R.attr.colorOutlineVariant));
      holder.itemView.setContentDescription(d.name + (d.favorite ? ", обране" : ""));
      holder.itemView.setOnClickListener(
          v -> {
            if (selected.isEmpty()) open(d);
            else toggleSelection(d.id);
          });
      holder.itemView.setOnLongClickListener(
          v -> {
            toggleSelection(d.id);
            return true;
          });
      holder.more.setOnClickListener(v -> documentMenu(v, d));
    }
  }

  private static final class Holder extends RecyclerView.ViewHolder {
    final FrameLayout cover;
    final TextView title, meta, reading;
    final MaterialButton more;
    final boolean grid;

    Holder(
        View v,
        FrameLayout cover,
        TextView title,
        TextView meta,
        TextView reading,
        MaterialButton more,
        boolean grid) {
      super(v);
      this.cover = cover;
      this.title = title;
      this.meta = meta;
      this.reading = reading;
      this.more = more;
      this.grid = grid;
    }
  }
}
