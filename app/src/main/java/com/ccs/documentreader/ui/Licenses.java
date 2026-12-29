// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader.ui;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.ccs.documentreader.R;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Licence texts of the app and its libraries. They are read and shown piece by piece. */
final class Licenses {
  private static final int LINES = 24;
  private static final String[] FILES = {
    "PROJECT_LICENSE.txt",
    "LICENSE-GPL-3.0.txt",
    "THIRD_PARTY_NOTICES.txt",
    "office/THIRD_PARTY_NOTICES.txt",
    "LICENSE-APACHE-2.0.txt",
    "libreoffice-licenses/NOTICES.txt",
    "libreoffice-licenses/COPYING.LGPL",
    "libreoffice-licenses/COPYING.MPL"
  };

  static void show(Context c) {
    View body = View.inflate(c, R.layout.dialog_licenses, null);
    RecyclerView list = body.findViewById(R.id.text);
    View loading = body.findViewById(R.id.loading);
    list.setLayoutManager(new LinearLayoutManager(c));
    AlertDialog dialog =
        new MaterialAlertDialogBuilder(c)
            .setTitle(R.string.licenses_title)
            .setView(body)
            .setPositiveButton(R.string.close, null)
            .show();
    Context app = c.getApplicationContext();
    new Thread(
            () -> {
              List<String> parts;
              try {
                parts = read(app);
              } catch (IOException damaged) {
                parts = Collections.singletonList(app.getString(R.string.licenses_failed));
              }
              List<String> ready = parts;
              body.post(
                  () -> {
                    if (!dialog.isShowing()) return;
                    loading.setVisibility(View.GONE);
                    list.setAdapter(new Parts(ready));
                  });
            },
            "licenses")
        .start();
  }

  private static List<String> read(Context c) throws IOException {
    List<String> parts = new ArrayList<>();
    for (String file : FILES)
      try (BufferedReader in =
          new BufferedReader(
              new InputStreamReader(c.getAssets().open(file), StandardCharsets.UTF_8))) {
        StringBuilder part = new StringBuilder();
        int lines = 0;
        for (String line = in.readLine(); line != null; line = in.readLine()) {
          part.append(line).append('\n');
          if (++lines % LINES == 0) {
            parts.add(part.toString());
            part.setLength(0);
          }
        }
        parts.add(part.append('\n').toString());
      }
    return parts;
  }

  private static final class Parts extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
    private final List<String> parts;

    Parts(List<String> parts) {
      this.parts = parts;
    }

    @Override
    public int getItemCount() {
      return parts.size();
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
      TextView text = new TextView(parent.getContext());
      text.setTextAppearance(R.style.TextAppearance_Chytalnia_Body);
      int side = Views.dp(parent.getContext(), 24);
      text.setPadding(side, 0, side, 0);
      text.setLayoutParams(new RecyclerView.LayoutParams(-1, -2));
      return new RecyclerView.ViewHolder(text) {};
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
      ((TextView) holder.itemView).setText(parts.get(position));
    }
  }
}
