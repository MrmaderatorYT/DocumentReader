// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader.reader;

import android.content.Context;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.Inflater;
import java.util.zip.InflaterInputStream;

/**
 * Reads single files of a ZIP archive without unpacking the rest. A book of any size opens at once
 * and needs memory only for the chapter or picture on the screen.
 */
public final class ZipArchive implements Closeable {
  private static final int MAX_ENTRIES = 4000;
  private static final int LOCAL = 0x04034b50, CENTRAL = 0x02014b50, END = 0x06054b50;
  private static final long UNKNOWN = 0xffffffffL;

  private static final class Entry {
    int method;
    long packed, size, header;
    boolean encrypted;

    /** Set when the archive had to be unpacked into memory. */
    byte[] data;
  }

  /** The table of contents is missing or uses the 64-bit format. */
  private static final class UnusualArchive extends IOException {}

  private final Map<String, Entry> entries = new LinkedHashMap<>();
  private final Closeable source;
  private final FileChannel channel;

  public static ZipArchive open(Context c, Uri uri) throws IOException {
    ParcelFileDescriptor file = SafeFiles.seekable(c, uri);
    try {
      return new ZipArchive(new FileInputStream(file.getFileDescriptor()).getChannel(), file);
    } catch (UnusualArchive readFromTheBeginning) {
      file.close();
      return new ZipArchive(SafeFiles.zip(c, uri));
    } catch (IOException | RuntimeException damaged) {
      file.close();
      throw damaged;
    }
  }

  private ZipArchive(Map<String, byte[]> unpacked) {
    channel = null;
    source = null;
    for (Map.Entry<String, byte[]> file : unpacked.entrySet()) {
      Entry entry = new Entry();
      entry.data = file.getValue();
      entry.size = entry.data.length;
      entries.put(file.getKey(), entry);
    }
  }

  /** Visible for tests. The source is closed together with the archive. */
  ZipArchive(FileChannel channel, Closeable source) throws IOException {
    this.channel = channel;
    this.source = source;
    long length = channel.size();
    ByteBuffer tail = read(Math.max(0, length - 65557), (int) Math.min(length, 65557));
    int end = tail.limit() - 22;
    while (end >= 0 && tail.getInt(end) != END) end--;
    if (end < 0) throw new UnusualArchive();
    int count = tail.getShort(end + 10) & 0xffff;
    long size = tail.getInt(end + 12) & UNKNOWN, start = tail.getInt(end + 16) & UNKNOWN;
    if (count == 0xffff || start == UNKNOWN || size > 64 * 1024 * 1024) throw new UnusualArchive();
    if (count > MAX_ENTRIES) throw new ReaderException("The archive has too many entries.");
    // Something may be glued in front of the archive; all positions move by the same distance.
    long shift = length - tail.limit() + end - size - start;
    if (shift < 0) throw new UnusualArchive();
    ByteBuffer table = read(start + shift, (int) size);
    int at = 0;
    for (int i = 0; i < count; i++) {
      if (at + 46 > table.limit() || table.getInt(at) != CENTRAL) throw new UnusualArchive();
      Entry entry = new Entry();
      entry.encrypted = (table.getShort(at + 8) & 1) != 0;
      entry.method = table.getShort(at + 10) & 0xffff;
      entry.packed = table.getInt(at + 20) & UNKNOWN;
      entry.size = table.getInt(at + 24) & UNKNOWN;
      int name = table.getShort(at + 28) & 0xffff,
          extra = table.getShort(at + 30) & 0xffff,
          comment = table.getShort(at + 32) & 0xffff;
      long header = table.getInt(at + 42) & UNKNOWN;
      if (entry.packed == UNKNOWN
          || entry.size == UNKNOWN
          || header == UNKNOWN
          || at + 46 + name > table.limit()) throw new UnusualArchive();
      entry.header = header + shift;
      String path = new String(table.array(), at + 46, name, StandardCharsets.UTF_8);
      // Old archivers used other alphabets. Such a name only has to stay different from the rest.
      if (path.indexOf('\uFFFD') >= 0)
        path = new String(table.array(), at + 46, name, StandardCharsets.ISO_8859_1);
      path = SafeFiles.checkedPath(path);
      if (!path.endsWith("/")) entries.put(path, entry);
      at += 46 + name + extra + comment;
    }
  }

  private ByteBuffer read(long position, int length) throws IOException {
    ByteBuffer buffer = ByteBuffer.allocate(length).order(ByteOrder.LITTLE_ENDIAN);
    while (buffer.hasRemaining()) {
      int n = channel.read(buffer, position + buffer.position());
      if (n < 0) throw new ReaderException("The archive is damaged.");
    }
    buffer.flip();
    return buffer;
  }

  public Set<String> names() {
    return entries.keySet();
  }

  public boolean contains(String name) {
    return entries.containsKey(name);
  }

  /** The whole file, or null when the archive has no such file. */
  public byte[] read(String name, int limit) throws IOException {
    if (!entries.containsKey(name)) return null;
    try (InputStream in = open(name)) {
      return SafeFiles.read(in, limit);
    }
  }

  public InputStream open(String name) throws IOException {
    Entry entry = entries.get(name);
    if (entry == null) throw new FileNotFoundException(name);
    if (entry.data != null) return new ByteArrayInputStream(entry.data);
    if (entry.encrypted) throw new ReaderException("The archive is protected with a password.");
    ByteBuffer header = read(entry.header, 30);
    if (header.getInt(0) != LOCAL) throw new ReaderException("The archive is damaged.");
    long start =
        entry.header + 30 + (header.getShort(26) & 0xffff) + (header.getShort(28) & 0xffff);
    if (entry.method == 0) return new Part(start, entry.size);
    if (entry.method != 8) throw new ReaderException("The archive uses an unsupported compression method.");
    return new Unpacking(new Part(start, entry.packed));
  }

  @Override
  public void close() {
    if (source != null)
      try {
        source.close();
      } catch (IOException ignored) {
        // Nothing was written.
      }
  }

  /** A slice of the file. Positional reads let several pictures load at the same time. */
  private final class Part extends InputStream {
    private long position;
    private final long end;

    Part(long start, long length) {
      position = start;
      end = start + length;
    }

    @Override
    public int read() throws IOException {
      byte[] one = new byte[1];
      return read(one, 0, 1) < 0 ? -1 : one[0] & 0xff;
    }

    @Override
    public int read(byte[] target, int offset, int length) throws IOException {
      if (length == 0) return 0;
      if (position >= end) return -1;
      int n =
          channel.read(
              ByteBuffer.wrap(target, offset, (int) Math.min(length, end - position)), position);
      if (n < 0) throw new ReaderException("The archive is damaged.");
      position += n;
      return n;
    }

    @Override
    public int available() {
      return (int) Math.min(Integer.MAX_VALUE, end - position);
    }
  }

  private static final class Unpacking extends InflaterInputStream {
    private boolean padded, closed;

    Unpacking(InputStream in) {
      super(in, new Inflater(true), 16 * 1024);
    }

    @Override
    protected void fill() throws IOException {
      if (padded) throw new ReaderException("The archive is damaged.");
      len = in.read(buf, 0, buf.length);
      if (len < 0) {
        // A raw stream needs one extra byte at its end.
        padded = true;
        buf[0] = 0;
        len = 1;
      }
      inf.setInput(buf, 0, len);
    }

    @Override
    public void close() throws IOException {
      if (closed) return;
      closed = true;
      super.close();
      inf.end();
    }
  }
}
