// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;
import com.ccs.documentreader.R;
import com.ccs.documentreader.reader.ReaderStyle;
import com.google.android.material.R.attr;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.slider.Slider;

/** Paper and text settings. Every change is visible in the document at once. */
public final class AppearanceSheet {
  public enum Kind {
    TEXT,
    PAGES,
    OFFICE
  }

  public enum Change {
    PAPER,
    SIZE,
    LAYOUT
  }

  public interface Listener {
    void changed(Change change);
  }

  private static final int[] CHOICES = {
    ReaderStyle.AUTO, ReaderStyle.LIGHT, ReaderStyle.SEPIA, ReaderStyle.DARK, ReaderStyle.BLACK
  };
  private static final int[] NAMES = {
    R.string.appearance_auto,
    R.string.appearance_light,
    R.string.appearance_sepia,
    R.string.appearance_dark,
    R.string.appearance_black
  };
  private static final int[] FONTS = {
    R.id.font_document, R.id.font_sans, R.id.font_serif, R.id.font_mono
  };
  private static final String[] FONT_FAMILIES = {
    ReaderStyle.DOCUMENT_FONT, "sans-serif", "serif", "monospace"
  };
  private static final int[] SPACINGS = {
    R.id.spacing_tight, R.id.spacing_normal, R.id.spacing_loose
  };
  private static final float[] SPACING_VALUES = {1.3f, 1.6f, 2f};

  private final Context activity;
  private final ReaderStyle style;
  private final Kind kind;
  private final Listener listener;
  private final FrameLayout holder;

  private AppearanceSheet(Context activity, ReaderStyle style, Kind kind, Listener listener) {
    this.activity = activity;
    this.style = style;
    this.kind = kind;
    this.listener = listener;
    holder = new FrameLayout(activity);
  }

  public static void show(Context activity, ReaderStyle style, Kind kind, Listener listener) {
    AppearanceSheet content = new AppearanceSheet(activity, style, kind, listener);
    BottomSheetDialog sheet = Views.sheet(style.wrap(activity), content.holder);
    // The document should stay bright enough to judge the change.
    sheet.getWindow().setDimAmount(.12f);
    content.fill();
    sheet.show();
  }

  /** Builds the content again in the colours of the chosen paper. */
  private void fill() {
    Context c = style.wrap(activity);
    View body = LayoutInflater.from(c).inflate(R.layout.sheet_appearance, holder, false);
    addSamples(c, body.findViewById(R.id.samples));
    setUpPages(body);
    Views.show(body.findViewById(R.id.text_settings), kind == Kind.TEXT);
    if (kind == Kind.TEXT) setUpText(body);
    holder.removeAllViews();
    holder.addView(body);
    if (holder.getParent() instanceof View)
      ((View) holder.getParent())
          .setBackgroundTintList(ColorStateList.valueOf(Views.color(c, attr.colorSurfaceContainerLow)));
  }

  private void addSamples(Context c, ViewGroup samples) {
    for (int i = 0; i < CHOICES.length; i++) {
      int choice = CHOICES[i];
      boolean chosen = choice == style.choice;
      ReaderStyle look = new ReaderStyle();
      look.choose(activity, choice);
      View item = LayoutInflater.from(c).inflate(R.layout.item_sample, samples, false);
      TextView circle = item.findViewById(R.id.sample_paper), name = item.findViewById(R.id.sample_name);
      GradientDrawable paper = new GradientDrawable();
      paper.setShape(GradientDrawable.OVAL);
      paper.setColor(look.paper);
      paper.setStroke(
          Views.dp(c, chosen ? 3 : 1),
          Views.color(c, chosen ? androidx.appcompat.R.attr.colorPrimary : attr.colorOutline));
      circle.setBackground(paper);
      circle.setTextColor(look.ink);
      name.setText(NAMES[i]);
      if (chosen) name.setTextColor(Views.color(c, androidx.appcompat.R.attr.colorPrimary));
      item.setSelected(chosen);
      item.setContentDescription(
          c.getString(
              choice == ReaderStyle.AUTO ? R.string.appearance_auto_description : NAMES[i]));
      item.setOnClickListener(
          v -> {
            if (choice == style.choice) return;
            style.choose(activity, choice);
            changed(Change.PAPER);
            fill();
          });
      samples.addView(item);
    }
  }

  private void setUpPages(View body) {
    MaterialSwitch pages = body.findViewById(R.id.dark_pages);
    TextView note = body.findViewById(R.id.appearance_note);
    boolean offered = kind == Kind.PAGES && style.dark();
    Views.show(pages, offered);
    pages.setChecked(style.darkPages);
    pages.setOnCheckedChangeListener(
        (button, checked) -> {
          style.darkPages = checked;
          changed(Change.PAPER);
        });
    Views.show(note, offered || kind == Kind.OFFICE);
    note.setText(offered ? R.string.appearance_dark_pages_text : R.string.appearance_office_text);
  }

  private void setUpText(View body) {
    Slider size = body.findViewById(R.id.size);
    size.setValue(style.size);
    size.setLabelFormatter(value -> String.valueOf(Math.round(value)));
    size.addOnChangeListener(
        (slider, value, fromUser) -> {
          style.size = Math.round(value);
          changed(Change.SIZE);
        });
    body.findViewById(R.id.smaller)
        .setOnClickListener(
            v -> size.setValue(Math.max(ReaderStyle.SMALLEST, size.getValue() - 1)));
    body.findViewById(R.id.larger)
        .setOnClickListener(v -> size.setValue(Math.min(ReaderStyle.LARGEST, size.getValue() + 1)));

    ChipGroup fonts = body.findViewById(R.id.fonts);
    for (int i = 0; i < FONTS.length; i++)
      if (FONT_FAMILIES[i].equals(style.font)) fonts.check(FONTS[i]);
    fonts.setOnCheckedStateChangeListener(
        (group, checked) -> {
          for (int i = 0; i < FONTS.length; i++)
            if (checked.contains(FONTS[i])) style.font = FONT_FAMILIES[i];
          changed(Change.LAYOUT);
        });

    MaterialButtonToggleGroup spacing = body.findViewById(R.id.spacing);
    spacing.check(SPACINGS[style.spacing < 1.45f ? 0 : style.spacing > 1.8f ? 2 : 1]);
    spacing.addOnButtonCheckedListener(
        (group, id, checked) -> {
          if (!checked) return;
          for (int i = 0; i < SPACINGS.length; i++)
            if (id == SPACINGS[i]) style.spacing = SPACING_VALUES[i];
          changed(Change.LAYOUT);
        });

    MaterialButtonToggleGroup align = body.findViewById(R.id.align);
    align.check(style.justify ? R.id.align_justify : R.id.align_left);
    align.addOnButtonCheckedListener(
        (group, id, checked) -> {
          if (!checked) return;
          style.justify = id == R.id.align_justify;
          changed(Change.LAYOUT);
        });
  }

  private void changed(Change change) {
    style.save(activity);
    listener.changed(change);
  }
}
