// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader.reader;

import android.content.Context;
import java.io.*;
import org.libreoffice.kit.LibreOfficeKit;
import org.libreoffice.kit.Office;

/** Serialized local conversion; the original file is never modified. */
final class LibreOfficeRuntime {
  private static Office office;
  private static java.nio.ByteBuffer nativeHandle;
  private static final Object LOCK = new Object();

  public static File toPdf(Context context, File input) throws IOException {
    return convert(context, input, "pdf", java.util.UUID.randomUUID().toString());
  }

  public static File convert(Context context, File input, String format, String job)
      throws IOException {
    if (!java.util.Arrays.asList("pdf", "doc", "ppt", "xls", "docx", "pptx", "xlsx")
        .contains(format)) throw new ReaderException("This format cannot be converted.");
    synchronized (LOCK) {
      try {
        if (office == null) {
          unpack(context, "unpack", context.getFilesDir().getParentFile());
          File profile = new File(context.getCacheDir(), "lo-profile");
          if (!profile.isDirectory() && !profile.mkdirs())
            throw new ReaderException("Could not prepare the Office profile.");
          try (FileWriter settings =
              new FileWriter(new File(profile, "registrymodifications.xcu"))) {
            settings.write(
                "<?xml version=\"1.0\"?><oor:items"
                    + " xmlns:oor=\"http://openoffice.org/2001/registry\"><item"
                    + " oor:path=\"/org.openoffice.Office.Common/Security/Scripting\"><prop"
                    + " oor:name=\"DisableMacrosExecution\""
                    + " oor:op=\"fuse\"><value>true</value></prop><prop"
                    + " oor:name=\"MacroSecurityLevel\""
                    + " oor:op=\"fuse\"><value>3</value></prop></item></oor:items>");
          }
          File bootstrap = new File(context.getFilesDir().getParentFile(), "program/sofficerc");
          try (FileWriter settings = new FileWriter(bootstrap)) {
            settings.write(
                "[Bootstrap]\n"
                    + "Logo=1\n"
                    + "NativeProgress=1\n"
                    + "URE_BOOTSTRAP=file:///assets/program/fundamentalrc\n"
                    + "UserInstallation="
                    + profile.toURI().toString()
                    + "\n");
          }
          LibreOfficeKit.init(context);
          java.nio.ByteBuffer handle = LibreOfficeKit.getLibreOfficeKitHandle();
          nativeHandle = handle;
          if (handle == null) throw new ReaderException("Could not start LibreOffice.");
          office = new Office(handle);
        }
        android.util.Log.d("OfficeConversion", "LOAD_BEGIN");
        org.libreoffice.kit.Document document =
            NativeOfficeOptions.load(nativeHandle, input.getAbsolutePath());
        android.util.Log.d("OfficeConversion", "LOAD_END");
        if (document == null)
          throw new ReaderException(
              "Could not open the document. It may be protected or damaged.");
        File output = new File(context.getCacheDir(), "office-render-" + job + "." + format);
        boolean completed = false;
        try {
          android.util.Log.d("OfficeConversion", "EXPORT_BEGIN");
          document.saveAs(output.getAbsolutePath(), format, "");
          android.util.Log.d("OfficeConversion", "EXPORT_END");
          if (output.length() < 8)
            throw new ReaderException("Could not show the pages of the document.");
          completed = true;
          return output;
        } finally {
          document.destroy();
          if (!completed) output.delete();
        }
      } catch (LinkageError e) {
        throw new ReaderException("The Office engine is not available for this device.", e);
      }
    }
  }

  private static void unpack(Context context, String asset, File directory) throws IOException {
    String[] children = context.getAssets().list(asset);
    if (children != null && children.length > 0) {
      for (String child : children) unpack(context, asset + "/" + child, directory);
    } else {
      File target = new File(directory, asset.substring("unpack/".length()));
      if (target.isFile()) return;
      File parent = target.getParentFile();
      if (!parent.isDirectory() && !parent.mkdirs())
        throw new ReaderException("Could not prepare the Office engine.");
      try (InputStream in = context.getAssets().open(asset);
          OutputStream out = new FileOutputStream(target)) {
        byte[] buffer = new byte[8192];
        int n;
        while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
      }
    }
  }
}
