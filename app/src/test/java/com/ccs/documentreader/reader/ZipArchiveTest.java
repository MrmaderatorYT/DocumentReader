// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader.reader;

import static org.junit.Assert.*;

import java.io.*;
import java.nio.channels.FileChannel;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import java.util.zip.*;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class ZipArchiveTest {
  @Rule public final TemporaryFolder folder = new TemporaryFolder();

  private static byte[] bytes(int length, int seed) {
    byte[] data = new byte[length];
    new Random(seed).nextBytes(data);
    // Half noise, half zeros: something to compress and something to read in several parts.
    Arrays.fill(data, length / 2, length, (byte) 0);
    return data;
  }

  private static byte[] zip(Charset names, Object... files) throws IOException {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    try (ZipOutputStream zip = new ZipOutputStream(out, names)) {
      for (int i = 0; i < files.length; i += 2) {
        byte[] data = (byte[]) files[i + 1];
        ZipEntry entry = new ZipEntry((String) files[i]);
        if (entry.getName().startsWith("stored")) {
          CRC32 crc = new CRC32();
          crc.update(data);
          entry.setMethod(ZipEntry.STORED);
          entry.setSize(data.length);
          entry.setCrc(crc.getValue());
        }
        zip.putNextEntry(entry);
        zip.write(data);
        zip.closeEntry();
      }
    }
    return out.toByteArray();
  }

  private ZipArchive open(byte[] archive) throws IOException {
    File file = folder.newFile();
    Files.write(file.toPath(), archive);
    FileChannel channel = new FileInputStream(file).getChannel();
    return new ZipArchive(channel, channel);
  }

  private static void assertFails(byte[] archive, ZipArchiveTest test, String name)
      throws IOException {
    try (ZipArchive zip = test.open(archive)) {
      zip.read(name, 1 << 20);
      fail("A damaged archive must be refused");
    } catch (IOException expected) {
      // The reader shows its own message.
    }
  }

  @Test
  public void readsPackedAndStoredFiles() throws Exception {
    byte[] packed = bytes(300_000, 1), stored = bytes(70_000, 2), empty = {};
    byte[] data =
        zip(StandardCharsets.UTF_8, "Розділ 1.xhtml", packed, "stored.png", stored, "a/", empty, "a/b", empty);
    try (ZipArchive zip = open(data)) {
      assertEquals(
          Arrays.asList("Розділ 1.xhtml", "stored.png", "a/b"), new ArrayList<>(zip.names()));
      assertArrayEquals(packed, zip.read("Розділ 1.xhtml", 1 << 20));
      assertArrayEquals(stored, zip.read("stored.png", 1 << 20));
      assertArrayEquals(empty, zip.read("a/b", 1 << 20));
      assertNull(zip.read("missing", 1 << 20));
      assertTrue(zip.contains("a/b"));
      assertFalse(zip.contains("a/"));
    }
  }

  @Test
  public void readsSeveralFilesAtTheSameTime() throws Exception {
    byte[] one = bytes(90_000, 3), two = bytes(90_000, 4);
    try (ZipArchive zip = open(zip(StandardCharsets.UTF_8, "one", one, "two", two));
        InputStream a = zip.open("one");
        InputStream b = zip.open("two")) {
      for (int i = 0; i < one.length; i++) {
        assertEquals(one[i] & 255, a.read());
        assertEquals(two[i] & 255, b.read());
      }
      assertEquals(-1, a.read());
      assertEquals(-1, b.read());
    }
  }

  @Test
  public void acceptsSomethingInFrontOfTheArchive() throws Exception {
    byte[] file = bytes(5_000, 5), archive = zip(StandardCharsets.UTF_8, "page", file);
    byte[] glued = new byte[archive.length + 777];
    System.arraycopy(archive, 0, glued, 777, archive.length);
    try (ZipArchive zip = open(glued)) {
      assertArrayEquals(file, zip.read("page", 1 << 20));
    }
  }

  @Test
  public void keepsNamesInOldAlphabetsApart() throws Exception {
    byte[] one = bytes(100, 6), two = bytes(100, 7);
    try (ZipArchive zip = open(zip(Charset.forName("IBM866"), "а.png", one, "б.png", two))) {
      Iterator<String> names = zip.names().iterator();
      assertArrayEquals(one, zip.read(names.next(), 1000));
      assertArrayEquals(two, zip.read(names.next(), 1000));
    }
  }

  @Test
  public void limitsTheUnpackedSize() throws Exception {
    byte[] bomb = new byte[2_000_000];
    try (ZipArchive zip = open(zip(StandardCharsets.UTF_8, "bomb", bomb))) {
      zip.read("bomb", 1 << 20);
      fail();
    } catch (IOException expected) {
      assertTrue(expected.getMessage().contains("too large"));
    }
  }

  @Test
  public void refusesUnsafeNames() throws Exception {
    for (String name : new String[] {"../secret", "a/../../secret", "/etc/passwd", "..\\secret"})
      assertFails(zip(StandardCharsets.UTF_8, name, bytes(10, 8)), this, name);
  }

  @Test
  public void refusesPasswordProtectedFiles() throws Exception {
    byte[] archive = zip(StandardCharsets.UTF_8, "page", bytes(1000, 9));
    for (int i = 0; i < archive.length - 10; i++)
      if (archive[i] == 'P' && archive[i + 1] == 'K' && archive[i + 2] == 1 && archive[i + 3] == 2)
        archive[i + 8] |= 1;
    assertFails(archive, this, "page");
  }

  @Test
  public void refusesDamagedArchives() throws Exception {
    byte[] archive = zip(StandardCharsets.UTF_8, "page", bytes(50_000, 10), "last", bytes(9, 11));
    assertFails(Arrays.copyOf(archive, archive.length / 2), this, "page");
    assertFails(new byte[0], this, "page");
    assertFails("not an archive at all".getBytes(StandardCharsets.UTF_8), this, "page");
    byte[] header = archive.clone();
    header[0] = 0;
    assertFails(header, this, "page");
  }
}
