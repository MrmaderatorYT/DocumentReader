// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader.reader;

import java.io.*;
import java.nio.*;
import java.util.*;

/** Reads CFB directory entries only; never treats arbitrary document text as a format signature. */
final class CompoundOfficeFormat {
  static String detect(File file) throws IOException {
    try (RandomAccessFile input = new RandomAccessFile(file, "r")) {
      byte[] header = new byte[512];
      input.readFully(header);
      ByteBuffer h = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN);
      int shift = h.getShort(30), sectorSize = 1 << shift;
      if ((shift != 9 && shift != 12) || h.getShort(28) != (short) 0xfffe)
        throw new ReaderException("The old Office file is damaged.");
      List<Integer> fat = new ArrayList<>();
      int fatCount = h.getInt(44);
      if (fatCount < 1 || fatCount > 8192)
        throw new ReaderException("The structure of the old Office file is damaged.");
      List<Integer> fatSectors = new ArrayList<>();
      for (int i = 0; i < Math.min(fatCount, 109); i++) fatSectors.add(h.getInt(76 + i * 4));
      int difat = h.getInt(68), difatSector = h.getInt(64);
      Set<Integer> seenDifat = new HashSet<>();
      if (difat < 0 || difat > 128)
        throw new ReaderException("The sector table of the Office file is damaged.");
      for (int n = 0; n < difat; n++) {
        if (!seenDifat.add(difatSector))
          throw new ReaderException("The sector table of the Office file loops.");
        ByteBuffer d =
            ByteBuffer.wrap(sector(input, difatSector, sectorSize)).order(ByteOrder.LITTLE_ENDIAN);
        for (int i = 0; i < sectorSize / 4 - 1 && fatSectors.size() < fatCount; i++)
          fatSectors.add(d.getInt(i * 4));
        difatSector = d.getInt(sectorSize - 4);
      }
      if (fatSectors.size() != fatCount)
        throw new ReaderException("The sector table of the Office file is incomplete.");
      for (int sector : fatSectors) {
        byte[] data = sector(input, sector, sectorSize);
        ByteBuffer b = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
        while (b.hasRemaining()) fat.add(b.getInt());
      }
      Set<Integer> visited = new HashSet<>();
      List<String> directoryNames = new ArrayList<>();
      List<int[]> directory = new ArrayList<>();
      int current = h.getInt(48);
      while (current >= 0) {
        if (!visited.add(current) || visited.size() > 4096 || current >= fat.size())
          throw new ReaderException("The directory of the Office file is damaged.");
        byte[] data = sector(input, current, sectorSize);
        ByteBuffer b = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
        for (int offset = 0; offset < data.length; offset += 128) {
          int length = b.getShort(offset + 64) & 0xffff;
          directoryNames.add(
              length >= 2 && length <= 64 && length % 2 == 0
                  ? new String(data, offset, length - 2, java.nio.charset.StandardCharsets.UTF_16LE)
                  : "");
          directory.add(
              new int[] {
                data[offset + 66],
                b.getInt(offset + 68),
                b.getInt(offset + 72),
                b.getInt(offset + 76)
              });
        }
        current = fat.get(current);
      }
      if (directory.isEmpty() || directory.get(0)[0] != 5)
        throw new ReaderException("The root directory of the Office file is damaged.");
      Set<String> names = new HashSet<>();
      Set<Integer> seenEntries = new HashSet<>();
      ArrayDeque<Integer> pending = new ArrayDeque<>();
      if (directory.get(0)[3] >= 0) pending.add(directory.get(0)[3]);
      while (!pending.isEmpty()) {
        int index = pending.remove();
        if (index >= directory.size() || !seenEntries.add(index))
          throw new ReaderException("The directory tree of the Office file is damaged.");
        int[] node = directory.get(index);
        if (node[0] == 2) names.add(directoryNames.get(index));
        if (node[1] >= 0) pending.add(node[1]);
        if (node[2] >= 0) pending.add(node[2]);
      }
      if (names.contains("EncryptedPackage") || names.contains("EncryptionInfo"))
        throw new ReaderException("The document is protected with a password. Ask its owner to unlock it.");
      List<String> formats = new ArrayList<>();
      if (names.contains("WordDocument")) formats.add("doc");
      if (names.contains("Workbook") || names.contains("Book")) formats.add("xls");
      if (names.contains("PowerPoint Document")) formats.add("ppt");
      if (formats.size() != 1) throw new ReaderException("The old Office format was not recognized.");
      return formats.get(0);
    }
  }

  private static byte[] sector(RandomAccessFile input, int index, int size) throws IOException {
    long offset = (index + 1L) * size;
    if (index < 0 || offset > input.length() - size)
      throw new ReaderException("A sector of the Office file is damaged.");
    byte[] bytes = new byte[size];
    input.seek(offset);
    input.readFully(bytes);
    return bytes;
  }
}
