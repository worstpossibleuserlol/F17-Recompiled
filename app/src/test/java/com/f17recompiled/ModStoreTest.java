package com.f17recompiled;

import org.junit.Test;

import java.io.File;
import java.io.IOException;

import static org.junit.Assert.*;

public class ModStoreTest {
    @Test public void formatSizeUsesBinaryUnits() {
        assertEquals("0 B", ModStore.formatSize(0));
        assertEquals("1 B", ModStore.formatSize(1));
        assertEquals("1.0 KB", ModStore.formatSize(1024));
        assertEquals("1.0 MB", ModStore.formatSize(1024L * 1024L));
        assertEquals("1.00 GB", ModStore.formatSize(1024L * 1024L * 1024L));
    }

    @Test public void safeNameRejectsPathSeparatorsAndTraversal() {
        String safe = ModStore.safeName("../../private/evil.bin");
        assertFalse(safe.contains("/"));
        assertFalse(safe.contains("\\"));
        assertFalse(safe.contains(".."));
        assertFalse(safe.startsWith("."));
    }

    @Test public void safeNameHandlesNullAndBlankValues() {
        assertEquals("imported-mod.bin", ModStore.safeName(null));
        assertEquals("imported-mod.bin", ModStore.safeName("   "));
    }

    @Test public void safeNameCapsLength() {
        String safe = ModStore.safeName(repeat("m", 300) + ".bin");
        assertTrue(safe.length() <= 120);
        assertTrue(safe.endsWith(".bin"));
    }

    @Test public void uniqueFilePreservesOriginalAndAddsSuffix() throws IOException {
        File dir = temporaryDirectory();
        try {
            File original = new File(dir, "patch.zip");
            assertTrue(original.createNewFile());
            File next = ModStore.uniqueFile(dir, "patch.zip");
            assertEquals("patch (2).zip", next.getName());
            assertFalse(next.exists());
        } finally {
            deleteTree(dir);
        }
    }

    @Test public void uniqueFileHandlesNamesWithoutExtensions() throws IOException {
        File dir = temporaryDirectory();
        try {
            assertTrue(new File(dir, "patch").createNewFile());
            assertEquals("patch (2)", ModStore.uniqueFile(dir, "patch").getName());
        } finally {
            deleteTree(dir);
        }
    }

    private static File temporaryDirectory() throws IOException {
        File dir = File.createTempFile("f17-mod-test-", "");
        if (!dir.delete() || !dir.mkdir()) throw new IOException("Cannot create test directory");
        return dir;
    }

    private static String repeat(String s, int count) {
        StringBuilder out = new StringBuilder(s.length() * count);
        for (int i = 0; i < count; i++) out.append(s);
        return out.toString();
    }

    private static void deleteTree(File file) {
        File[] children = file.listFiles();
        if (children != null) for (File child : children) deleteTree(child);
        //noinspection ResultOfMethodCallIgnored
        file.delete();
    }
}
