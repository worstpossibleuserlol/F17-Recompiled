package com.f17recompiled;

import android.content.Context;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import java.io.File;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;

/**
 * Read-only XDVDFS/XEX check for FIFA 17 Xbox 360 across supported regions.
 *
 * It verifies the XEX execution-info title ID. Region flags are deliberately
 * not restricted, so NTSC-U, PAL/Europe, NTSC-J and region-free images pass.
 */
public final class IsoRegionVerifier {
    public enum Region { FIFA17, OTHER, UNKNOWN }

    private static final int SECTOR_SIZE = 2048;
    private static final long[] PARTITION_OFFSETS = {
            0x02080000L, 0x0FD90000L, 0x18300000L, 0x02090000L, 0L
    };
    private static final byte[] XDVDFS_MAGIC =
            "MICROSOFT*XBOX*MEDIA".getBytes(java.nio.charset.StandardCharsets.US_ASCII);

    private static final int MAX_DIRECTORY_BYTES = 16 * 1024 * 1024;
    private static final int MAX_VISITED_NODES = 50000;
    private static final int MAX_EXECUTION_HEADERS = 8192;

    // FIFA 17 Xbox 360 title ID (EA-2548).
    private static final long FIFA17_TITLE_ID = 0x454109F4L;
    private static final long XEX_HEADER_EXECUTION_INFO = 0x00040006L;

    private IsoRegionVerifier() {}

    /** Accept standard ISO and raw XISO filename extensions. */
    public static boolean isSupportedImageName(String name) {
        if (name == null) return false;
        String lower = name.toLowerCase(java.util.Locale.ROOT);
        return lower.endsWith(".iso") || lower.endsWith(".xiso");
    }

    public static Region inspect(Context context, Uri uri) {
        if (context == null || uri == null) return Region.UNKNOWN;
        try (ParcelFileDescriptor pfd =
                     context.getContentResolver().openFileDescriptor(uri, "r")) {
            if (pfd == null) return Region.UNKNOWN;
            try (RandomAccessFile file = new RandomAccessFile(
                    new File("/proc/self/fd/" + pfd.getFd()), "r")) {
                return inspect(file.getChannel(), file.length());
            }
        } catch (Exception ignored) {
            return Region.UNKNOWN;
        }
    }

    static Region inspect(FileChannel channel, long imageLength) {
        for (long partition : PARTITION_OFFSETS) {
            long descriptorOffset = partition + 32L * SECTOR_SIZE;
            if (!isRangeValid(descriptorOffset, SECTOR_SIZE, imageLength)) continue;

            try {
                byte[] volume = read(channel, descriptorOffset, SECTOR_SIZE);
                if (!matches(volume, 0, XDVDFS_MAGIC)
                        || !matches(volume, 0x7EC, XDVDFS_MAGIC)) {
                    continue;
                }

                long rootSector = u32le(volume, 0x14);
                long rootSize = u32le(volume, 0x18);
                long rootOffset = partition + rootSector * SECTOR_SIZE;
                if (rootSize <= 0 || rootSize > MAX_DIRECTORY_BYTES
                        || !isRangeValid(rootOffset, rootSize, imageLength)) {
                    continue;
                }

                Integer result = findDefaultXex(
                        channel, partition, imageLength, rootOffset, rootSize);
                if (result != null) {
                    return result == 1 ? Region.FIFA17 : Region.OTHER;
                }
            } catch (Exception ignored) {
                // Try the next common Xbox 360 partition position.
            }
        }
        return Region.UNKNOWN;
    }

    /**
     * Iterative directory traversal avoids unbounded recursion on malformed
     * images. Sibling offsets are DWORD-relative; directory entries contain
     * XDVDFS-relative sector positions.
     */
    private static Integer findDefaultXex(
            FileChannel channel, long partition, long imageLength,
            long rootOffset, long rootSize) throws Exception {
        ArrayDeque<DirectoryTask> pendingDirectories = new ArrayDeque<>();
        Set<String> visitedDirectories = new HashSet<>();
        int[] nodeBudget = {MAX_VISITED_NODES};
        pendingDirectories.push(new DirectoryTask(rootOffset, rootSize, 0));

        while (!pendingDirectories.isEmpty()) {
            DirectoryTask task = pendingDirectories.pop();
            if (task.depth > 12 || task.size <= 0
                    || task.size > MAX_DIRECTORY_BYTES
                    || !isRangeValid(task.offset, task.size, imageLength)) {
                continue;
            }
            String directoryKey = task.offset + ":" + task.size;
            if (!visitedDirectories.add(directoryKey)) continue;

            byte[] table = read(channel, task.offset, (int) task.size);
            ArrayDeque<Integer> pendingNodes = new ArrayDeque<>();
            Set<Integer> visitedNodes = new HashSet<>();
            pendingNodes.push(0);

            while (!pendingNodes.isEmpty()) {
                int nodeOffset = pendingNodes.pop();
                if (nodeOffset < 0 || nodeOffset > table.length - 14
                        || !visitedNodes.add(nodeOffset) || --nodeBudget[0] < 0) {
                    continue;
                }

                int left = u16le(table, nodeOffset);
                int right = u16le(table, nodeOffset + 2);
                long fileSector = u32le(table, nodeOffset + 4);
                long fileSize = u32le(table, nodeOffset + 8);
                int attributes = table[nodeOffset + 12] & 0xFF;
                int nameLength = table[nodeOffset + 13] & 0xFF;

                if (nameLength == 0 || nodeOffset + 14 + nameLength > table.length) {
                    continue;
                }

                String name = new String(table, nodeOffset + 14, nameLength,
                        java.nio.charset.StandardCharsets.US_ASCII);
                boolean isDirectory = (attributes & 0x10) != 0;

                if (!isDirectory && "default.xex".equalsIgnoreCase(name)) {
                    long xexOffset = partition + fileSector * SECTOR_SIZE;
                    Integer result = readFifa17XexRegion(
                            channel, xexOffset, fileSize, imageLength);
                    if (result != null) return result;
                }

                if (isDirectory && fileSize > 0) {
                    long childOffset = partition + fileSector * SECTOR_SIZE;
                    pendingDirectories.push(new DirectoryTask(
                            childOffset, fileSize, task.depth + 1));
                }
                // Stack order is not semantically significant; visited-node
                // and global budgets protect against cyclic/malicious links.
                if (right != 0) pendingNodes.push(right * 4);
                if (left != 0) pendingNodes.push(left * 4);
            }
        }
        return null;
    }

    private static Integer readFifa17XexRegion(
            FileChannel channel, long offset, long fileSize, long imageLength) throws Exception {
        if (fileSize < 0x18 || !isRangeValid(offset, fileSize, imageLength)) return null;

        byte[] header = read(channel, offset, 0x18);
        if (header[0] != 'X' || header[1] != 'E'
                || header[2] != 'X' || header[3] != '2') {
            return null;
        }

        long securityOffset = u32be(header, 0x10);
        if (securityOffset > fileSize || securityOffset + 0x17CL > fileSize) return null;

        long headerCount = u32be(header, 0x14);
        if (headerCount == 0 || headerCount > MAX_EXECUTION_HEADERS) return null;
        long headerTableSize = headerCount * 8L;
        if (!isRangeValid(0x18, headerTableSize, fileSize)) return null;

        Long executionInfoOffset = null;
        for (int index = 0; index < headerCount; index++) {
            long itemOffset = offset + 0x18L + index * 8L;
            byte[] item = read(channel, itemOffset, 8);
            long key = u32be(item, 0);
            if (key == XEX_HEADER_EXECUTION_INFO) {
                executionInfoOffset = u32be(item, 4);
                break;
            }
        }
        if (executionInfoOffset == null
                || !isRangeValid(executionInfoOffset, 0x18, fileSize)) {
            return null;
        }

        byte[] executionInfo = read(channel, offset + executionInfoOffset, 0x18);
        long titleId = u32be(executionInfo, 0x0C);
        // The title ID identifies FIFA 17; the XEX region mask is intentionally
        // not used as an allow-list. This accepts PAL/Europe and other regions.
        return titleId == FIFA17_TITLE_ID ? 1 : 0;
    }

    private static byte[] read(FileChannel channel, long offset, int count) throws Exception {
        if (count < 0 || count > MAX_DIRECTORY_BYTES) {
            throw new IllegalArgumentException("Invalid read length");
        }
        ByteBuffer buffer = ByteBuffer.allocate(count);
        long position = offset;
        while (buffer.hasRemaining()) {
            int bytesRead = channel.read(buffer, position);
            if (bytesRead <= 0) throw new java.io.IOException("Unexpected end of image");
            position += bytesRead;
        }
        return buffer.array();
    }

    private static boolean isRangeValid(long offset, long size, long total) {
        return offset >= 0 && size >= 0 && offset <= total && size <= total - offset;
    }

    private static boolean matches(byte[] source, int offset, byte[] expected) {
        if (offset < 0 || offset + expected.length > source.length) return false;
        for (int i = 0; i < expected.length; i++) {
            if (source[offset + i] != expected[i]) return false;
        }
        return true;
    }

    private static int u16le(byte[] b, int p) {
        return (b[p] & 0xFF) | ((b[p + 1] & 0xFF) << 8);
    }

    private static long u32le(byte[] b, int p) {
        return ((long) b[p] & 0xFF)
                | (((long) b[p + 1] & 0xFF) << 8)
                | (((long) b[p + 2] & 0xFF) << 16)
                | (((long) b[p + 3] & 0xFF) << 24);
    }

    private static long u32be(byte[] b, int p) {
        return (((long) b[p] & 0xFF) << 24)
                | (((long) b[p + 1] & 0xFF) << 16)
                | (((long) b[p + 2] & 0xFF) << 8)
                | ((long) b[p + 3] & 0xFF);
    }

    private static final class DirectoryTask {
        final long offset;
        final long size;
        final int depth;
        DirectoryTask(long offset, long size, int depth) {
            this.offset = offset;
            this.size = size;
            this.depth = depth;
        }
    }
}
