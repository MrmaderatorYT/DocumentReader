// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader.reader;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.zip.*;

/** Complete the missing default colour scheme in LibreOffice's BIFF-to-OOXML export. */
final class ConvertedSpreadsheet {
  static File prepare(File input) throws IOException {
    File output = File.createTempFile("office-sheet-", ".xlsx", input.getParentFile());
    boolean completed = false;
    try (ZipInputStream in = new ZipInputStream(new FileInputStream(input));
        ZipOutputStream out = new ZipOutputStream(new FileOutputStream(output))) {
      ZipEntry entry;
      long total = 0;
      byte[] buffer = new byte[8192];
      while ((entry = in.getNextEntry()) != null) {
        out.putNextEntry(new ZipEntry(entry.getName()));
        if (entry.getName().matches("xl/theme/theme[0-9]+\\.xml")) {
          byte[] bytes = SafeFiles.read(in, 256 * 1024);
          String theme = new String(bytes, StandardCharsets.UTF_8);
          if (!theme.contains("<a:clrScheme") && theme.contains("<a:themeElements>")) {
            String[] names = {
              "dk1",
              "lt1",
              "dk2",
              "lt2",
              "accent1",
              "accent2",
              "accent3",
              "accent4",
              "accent5",
              "accent6",
              "hlink",
              "folHlink"
            };
            String[] colours = {
              "000000", "FFFFFF", "1F497D", "EEECE1", "4F81BD", "C0504D", "9BBB59", "8064A2",
              "4BACC6", "F79646", "0000FF", "800080"
            };
            StringBuilder scheme = new StringBuilder("<a:clrScheme name=\"Office\">");
            for (int i = 0; i < names.length; i++)
              scheme
                  .append("<a:")
                  .append(names[i])
                  .append("><a:srgbClr val=\"")
                  .append(colours[i])
                  .append("\"/></a:")
                  .append(names[i])
                  .append(">");
            scheme.append("</a:clrScheme>");
            theme = theme.replace("<a:themeElements>", "<a:themeElements>" + scheme);
          }
          byte[] bytesOut = theme.getBytes(StandardCharsets.UTF_8);
          out.write(bytesOut);
          total += bytesOut.length;
        } else {
          int n;
          while ((n = in.read(buffer)) != -1) {
            total += n;
            if (total > SafeFiles.MAX)
              throw new ReaderException("The converted spreadsheet is over the memory limit.");
            out.write(buffer, 0, n);
          }
        }
        out.closeEntry();
      }
      completed = true;
    } finally {
      if (!completed) output.delete();
    }
    input.delete();
    return output;
  }
}
