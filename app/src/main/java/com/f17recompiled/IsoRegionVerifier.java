package com.f17recompiled;
import android.content.Context;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import java.io.File;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.util.HashSet;
import java.util.Set;

/** Read-only XDVDFS/XEX region check for raw XISO and common Xbox 360 layouts. */
public final class IsoRegionVerifier {
    public enum Region { USA, OTHER, UNKNOWN }
    private static final int SECTOR = 2048;
    private static final long[] PARTITIONS = {0x02080000L, 0x0FD90000L, 0x18300000L, 0x02090000L, 0L};
    private static final byte[] MAGIC = "MICROSOFT*XBOX*MEDIA".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
    private static final int MAX_DIR = 16 * 1024 * 1024;
    private IsoRegionVerifier() {}

    public static Region inspect(Context context, Uri uri) {
        if (context == null || uri == null) return Region.UNKNOWN;
        try (ParcelFileDescriptor pfd = context.getContentResolver().openFileDescriptor(uri, "r")) {
            if (pfd == null) return Region.UNKNOWN;
            try (RandomAccessFile f = new RandomAccessFile(new File("/proc/self/fd/" + pfd.getFd()), "r")) {
                return inspect(f.getChannel(), f.length());
            }
        } catch (Exception ignored) { return Region.UNKNOWN; }
    }

    static Region inspect(FileChannel ch, long length) {
        for (long partition : PARTITIONS) {
            long desc = partition + 32L * SECTOR;
            if (!valid(desc, SECTOR, length)) continue;
            try {
                byte[] v = read(ch, desc, SECTOR);
                if (!matches(v, 0, MAGIC) || !matches(v, 0x7EC, MAGIC)) continue;
                long rootSector = u32le(v, 0x14), rootSize = u32le(v, 0x18);
                long root = partition + rootSector * SECTOR;
                if (rootSize <= 0 || rootSize > MAX_DIR || !valid(root, rootSize, length)) continue;
                Integer region = walk(ch, partition, length, root, rootSize, 0, new HashSet<>(), new int[]{50000});
                if (region != null) return region == 0xFF ? Region.USA : Region.OTHER;
            } catch (Exception ignored) {}
        }
        return Region.UNKNOWN;
    }

    private static Integer walk(FileChannel ch, long part, long total, long off, long size,
            int depth, Set<String> seenDirs, int[] budget) throws Exception {
        if (depth > 12 || size <= 0 || size > MAX_DIR || !valid(off, size, total)
                || !seenDirs.add(off + ":" + size)) return null;
        byte[] table = read(ch, off, (int) size);
        return visit(ch, part, total, table, 0, depth, seenDirs, new HashSet<>(), budget);
    }

    private static Integer visit(FileChannel ch, long part, long total, byte[] table, int node,
            int depth, Set<String> seenDirs, Set<Integer> seenNodes, int[] budget) throws Exception {
        if (node < 0 || node > table.length - 14 || !seenNodes.add(node) || --budget[0] < 0) return null;
        int left = u16le(table, node), right = u16le(table, node + 2);
        long sector = u32le(table, node + 4), size = u32le(table, node + 8);
        int attrs = table[node + 12] & 255, nameLen = table[node + 13] & 255;
        if (nameLen == 0 || node + 14 + nameLen > table.length) return null;
        String name = new String(table, node + 14, nameLen, java.nio.charset.StandardCharsets.US_ASCII);
        if ((attrs & 0x10) == 0 && "default.xex".equalsIgnoreCase(name)) {
            Integer region = readXex(ch, part + sector * SECTOR, size, total);
            if (region != null) return region;
        }
        if ((attrs & 0x10) != 0 && size > 0) {
            Integer child = walk(ch, part, total, part + sector * SECTOR, size,
                    depth + 1, seenDirs, budget);
            if (child != null) return child;
        }
        if (left != 0) {
            Integer child = visit(ch, part, total, table, left * 4, depth, seenDirs, seenNodes, budget);
            if (child != null) return child;
        }
        return right == 0 ? null : visit(ch, part, total, table, right * 4,
                depth, seenDirs, seenNodes, budget);
    }

    private static Integer readXex(FileChannel ch, long off, long size, long total) throws Exception {
        if (size < 0x18 || !valid(off, size, total)) return null;
        byte[] h = read(ch, off, 0x18);
        if (h[0] != 'X' || h[1] != 'E' || h[2] != 'X' || h[3] != '2') return null;
        long security = u32be(h, 0x10);
        if (security > size || security + 0x17C > size) return null;
        return (int) u32be(read(ch, off + security + 0x178, 4), 0);
    }

    private static byte[] read(FileChannel ch, long off, int count) throws Exception {
        if (count < 0 || count > MAX_DIR) throw new IllegalArgumentException("Bad read size");
        ByteBuffer b = ByteBuffer.allocate(count);
        long at = off;
        while (b.hasRemaining()) {
            int n = ch.read(b, at);
            if (n <= 0) throw new java.io.IOException("Unexpected end of ISO");
            at += n;
        }
        return b.array();
    }
    private static boolean valid(long off, long size, long total) {
        return off >= 0 && size >= 0 && off <= total && size <= total - off;
    }
    private static boolean matches(byte[] b, int off, byte[] expected) {
        if (off < 0 || off + expected.length > b.length) return false;
        for (int i = 0; i < expected.length; i++) if (b[off+i] != expected[i]) return false;
        return true;
    }
    private static int u16le(byte[] b, int p) { return (b[p] & 255) | ((b[p+1] & 255) << 8); }
    private static long u32le(byte[] b, int p) {
        return (b[p] & 255L) | ((b[p+1] & 255L) << 8) | ((b[p+2] & 255L) << 16) | ((b[p+3] & 255L) << 24);
    }
    private static long u32be(byte[] b, int p) {
        return ((b[p] & 255L) << 24) | ((b[p+1] & 255L) << 16) | ((b[p+2] & 255L) << 8) | (b[p+3] & 255L);
    }
}
