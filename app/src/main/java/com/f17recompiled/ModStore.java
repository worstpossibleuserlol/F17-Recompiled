package com.f17recompiled;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Locale;

/** Private-storage library for user-selected Xbox 360 mod files. */
public final class ModStore {
    private static final String PREFS = "f17_mod_library";
    private static final String ENABLED = "selected:";
    private static final long MAX_BYTES = 2L * 1024L * 1024L * 1024L;
    private ModStore() {}

    public static File directory(Context c) {
        if (c == null) throw new IllegalArgumentException("Context is required");
        File d = new File(c.getFilesDir(), "mods");
        if (!d.isDirectory() && !d.mkdirs() && !d.isDirectory()) {
            throw new IllegalStateException("Cannot create mod folder");
        }
        return d;
    }

    public static File[] list(Context c) {
        File[] files = directory(c).listFiles(file ->
                file.isFile() && !file.getName().startsWith(".f17-import-")
                        && !file.getName().endsWith(".part"));
        if (files == null) return new File[0];
        Arrays.sort(files, Comparator.comparingLong(File::lastModified).reversed());
        return files;
    }

    /**
     * Copies into a temporary file first, then renames it into the library.
     * An interrupted/failed import therefore never appears as a completed mod.
     */
    public static String importFile(Context c, Uri uri) throws IOException {
        if (c == null || uri == null) throw new IllegalArgumentException("Context and URI are required");
        File dir = directory(c);
        String name = safeName(displayName(c, uri));
        File temporary = File.createTempFile(".f17-import-", ".part", dir);
        boolean committed = false;
        try {
            long total = 0;
            try (InputStream in = c.getContentResolver().openInputStream(uri)) {
                if (in == null) throw new IOException("Cannot open selected file");
                try (FileOutputStream out = new FileOutputStream(temporary, false)) {
                    byte[] buffer = new byte[32768];
                    int n;
                    while ((n = in.read(buffer)) != -1) {
                        total += n;
                        if (total > MAX_BYTES) throw new IOException("File exceeds 2 GiB import limit");
                        out.write(buffer, 0, n);
                    }
                    if (total == 0) throw new IOException("Selected file is empty");
                    out.flush();
                    out.getFD().sync();
                }
            }

            File target = uniqueFile(dir, name);
            if (!temporary.renameTo(target)) {
                throw new IOException("Cannot commit imported mod into the library");
            }
            committed = true;
            return target.getName();
        } finally {
            if (!committed && temporary.exists() && !temporary.delete()) {
                // Best-effort cleanup; list() deliberately hides leftover .part files.
            }
        }
    }

    public static boolean isSelected(Context c, File f) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(ENABLED + f.getName(), false);
    }
    public static void setSelected(Context c, File f, boolean v) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(ENABLED + f.getName(), v).apply();
    }
    public static boolean delete(Context c, File f) {
        boolean ok = f.delete();
        if (ok) c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(ENABLED + f.getName()).apply();
        return ok;
    }
    private static String displayName(Context c, Uri u) {
        try (Cursor q = c.getContentResolver().query(u, null, null, null, null)) {
            if (q != null && q.moveToFirst()) {
                int i = q.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (i >= 0) return q.getString(i);
            }
        } catch (Exception ignored) {}
        String p = u.getLastPathSegment();
        return p == null ? "imported-mod.bin" : p;
    }
    static String safeName(String raw) {
        if (raw == null) raw = "imported-mod.bin";
        String s = raw.replaceAll("[^A-Za-z0-9._() -]", "_").replace("..", "_").trim();
        if (s.length() > 120) s = s.substring(s.length() - 120);
        // Truncation can expose a dot at the new beginning; strip again.
        while (s.startsWith(".")) s = s.substring(1);
        if (s.isEmpty()) s = "imported-mod.bin";
        return s;
    }
    static File uniqueFile(File dir, String name) {
        File f = new File(dir, name);
        if (!f.exists()) return f;
        int dot = name.lastIndexOf('.');
        String stem = dot > 0 ? name.substring(0, dot) : name;
        String ext = dot > 0 ? name.substring(dot) : "";
        for (int n = 2; n < 10000; n++) {
            f = new File(dir, stem + " (" + n + ")" + ext);
            if (!f.exists()) return f;
        }
        throw new IllegalStateException("Too many duplicate mod filenames");
    }
    public static String formatSize(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1048576) return String.format(Locale.US, "%.1f KB", bytes / 1024.0);
        if (bytes < 1073741824L) return String.format(Locale.US, "%.1f MB", bytes / 1048576.0);
        return String.format(Locale.US, "%.2f GB", bytes / 1073741824.0);
    }
}
