// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader.ui;

import android.os.Bundle;
import android.view.*;
import android.widget.*;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.fragment.app.Fragment;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

public final class SettingsFragment extends Fragment {
  public View onCreateView(LayoutInflater i, ViewGroup parent, Bundle state) {
    android.content.Context c = requireContext();
    ScrollView scroll = new ScrollView(c);
    scroll.setFillViewport(true);
    ContentFrame frame = new ContentFrame(c, 720);
    frame.setPadding(Views.dp(c, 20), Views.dp(c, 16), Views.dp(c, 20), Views.dp(c, 32));
    LinearLayout body = new LinearLayout(c);
    body.setOrientation(LinearLayout.VERTICAL);
    frame.addView(body, new android.widget.FrameLayout.LayoutParams(-1, -2));
    scroll.addView(frame);
    body.addView(Views.label(c, "Налаштування", 30, true));
    Views.gap(body, 8);
    body.addView(Views.secondary(c, "Зробіть Читальню зручною для себе", 15));
    Views.gap(body, 28);
    LinearLayout appearance = section(body, "Тема застосунку", "Комфортне читання вдень і вночі");
    MaterialButtonToggleGroup group = new MaterialButtonToggleGroup(c);
    group.setSingleSelection(true);
    group.setSelectionRequired(true);
    int mode = c.getSharedPreferences("settings", 0).getInt("theme", -1);
    int[] modes = {-1, 1, 2};
    String[] names = {"Авто", "Світла", "Темна"};
    for (int n = 0; n < 3; n++) {
      MaterialButton button =
          new MaterialButton(
              c, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
      button.setId(View.generateViewId());
      button.setText(names[n]);
      button.setAllCaps(false);
      group.addView(button, new LinearLayout.LayoutParams(0, Views.dp(c, 52), 1));
      if (mode == modes[n]) group.check(button.getId());
      final int selected = modes[n];
      button.setOnClickListener(
          v -> {
            c.getSharedPreferences("settings", 0).edit().putInt("theme", selected).apply();
            AppCompatDelegate.setDefaultNightMode(selected);
          });
    }
    appearance.addView(group);
    Views.gap(body, 16);
    LinearLayout privacy =
        section(
            body,
            "Ваші файли — лише ваші",
            "Документи зберігаються на пристрої. Без реклами, аналітики та доступу до мережі.");
    MaterialButton access = Views.textButton(c, "Як працює доступ до файлів");
    privacy.addView(access);
    access.setOnClickListener(
        v ->
            dialog(
                "Доступ до документів",
                "Додавайте файли або виберіть папку через системний провідник. Доступ можна"
                    + " відкликати в налаштуваннях Android. Вилучення з бібліотеки не видаляє"
                    + " оригінал."));
    Views.gap(body, 16);
    LinearLayout about = section(body, "Про Читальню", "Затишне місце для книг і документів");
    MaterialButton formats = Views.textButton(c, "Підтримувані формати");
    about.addView(formats);
    formats.setOnClickListener(
        v ->
            dialog(
                "Підтримувані формати",
                "PDF, EPUB, FB2, FB2.ZIP, CBZ, TXT, HTML, JSON, YAML та CSV. DOC/DOCX/RTF, XLS/XLSX"
                    + " і PPT/PPTX відображаються локально через WebView та LibreOffice. Сумісність"
                    + " складних елементів залежить від формату.\n\n"
                    + "DRM та ACSM потребують ліцензованого Adobe SDK. MOBI/AZW, CBR,"
                    + " CHM і DJVU наразі не відтворюються."));
    MaterialButton licenses = Views.textButton(c, "Ліцензії відкритих бібліотек");
    about.addView(licenses);
    licenses.setOnClickListener(v -> licenses());
    Views.gap(body, 24);
    TextView version = Views.secondary(c, "Читальня  •  Версія 1.0", 13);
    version.setGravity(Gravity.CENTER);
    body.addView(version);
    return scroll;
  }

  private LinearLayout section(LinearLayout parent, String title, String description) {
    android.content.Context c = requireContext();
    com.google.android.material.card.MaterialCardView card = Views.card(c);
    LinearLayout inner = Views.column(c);
    inner.setPadding(Views.dp(c, 20), Views.dp(c, 20), Views.dp(c, 20), Views.dp(c, 16));
    inner.addView(Views.label(c, title, 18, true));
    Views.gap(inner, 8);
    TextView subtitle = Views.secondary(c, description, 14);
    subtitle.setLineSpacing(Views.dp(c, 3), 1);
    inner.addView(subtitle);
    Views.gap(inner, 16);
    card.addView(inner);
    parent.addView(card, new LinearLayout.LayoutParams(-1, -2));
    return inner;
  }

  private void dialog(String title, String message) {
    new MaterialAlertDialogBuilder(requireContext())
        .setTitle(title)
        .setMessage(message)
        .setPositiveButton("Зрозуміло", null)
        .show();
  }

  private void licenses() {
    try {
      StringBuilder notice = new StringBuilder();
      for (String name :
          new String[] {
            "PROJECT_LICENSE.txt",
            "LICENSE-GPL-3.0.txt",
            "THIRD_PARTY_NOTICES.txt",
            "office/THIRD_PARTY_NOTICES.txt",
            "LICENSE-APACHE-2.0.txt",
            "libreoffice-licenses/NOTICES.txt",
            "libreoffice-licenses/COPYING.LGPL",
            "libreoffice-licenses/COPYING.MPL"
          }) {
        try (java.io.InputStream input = requireContext().getAssets().open(name)) {
          notice
              .append(
                  new String(
                      com.ccs.documentreader.reader.SafeFiles.read(input, 1024 * 1024),
                      java.nio.charset.StandardCharsets.UTF_8))
              .append("\n\n");
        }
      }
      ScrollView body = new ScrollView(requireContext());
      TextView text = Views.text(requireContext(), notice.toString(), 14);
      text.setPadding(Views.dp(requireContext(), 24), 0, Views.dp(requireContext(), 24), 0);
      text.setTextIsSelectable(true);
      body.addView(text);
      new MaterialAlertDialogBuilder(requireContext())
          .setTitle("Відкриті бібліотеки")
          .setView(body)
          .setPositiveButton("Закрити", null)
          .show();
    } catch (java.io.IOException error) {
      Toast.makeText(requireContext(), "Не вдалося прочитати ліцензії.", Toast.LENGTH_SHORT).show();
    }
  }
}
