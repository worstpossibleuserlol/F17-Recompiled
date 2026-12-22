package com.f17recompiled;

import org.junit.Test;
import java.io.File;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class IsoRegionVerifierTest {
    private static final int SECTOR = 2048;
    private static final int FIFA17_TITLE_ID = 0x454109F4;
    private static final byte[] MAGIC =
            "MICROSOFT*XBOX*MEDIA".getBytes(java.nio.charset.StandardCharsets.US_ASCII);

    @Test public void recognizesFifa17NtscUDefaultXex() throws Exception {
        assertEquals(IsoRegionVerifier.Region.FIFA17, inspectSynthetic(0x000000FF, FIFA17_TITLE_ID));
    }

    @Test public void acceptsPalEuropeRegion() throws Exception {
        assertEquals(IsoRegionVerifier.Region.FIFA17, inspectSynthetic(0x00FF0000, FIFA17_TITLE_ID));
    }

    @Test public void acceptsNtscJRegion() throws Exception {
        assertEquals(IsoRegionVerifier.Region.FIFA17, inspectSynthetic(0x0000FF00, FIFA17_TITLE_ID));
    }

    @Test public void acceptsRegionFreeImage() throws Exception {
        assertEquals(IsoRegionVerifier.Region.FIFA17, inspectSynthetic(0x7FFFFFFF, FIFA17_TITLE_ID));
    }

    @Test public void acceptsIsoAndXisoExtensionsCaseInsensitively() {
        assertTrue(IsoRegionVerifier.isSupportedImageName("FIFA17.iso"));
        assertTrue(IsoRegionVerifier.isSupportedImageName("FIFA17.XISO"));
        assertFalse(IsoRegionVerifier.isSupportedImageName("FIFA17.zip"));
        assertFalse(IsoRegionVerifier.isSupportedImageName(null));
    }

    @Test public void rejectsAnotherXboxTitle() throws Exception {
        assertEquals(IsoRegionVerifier.Region.OTHER, inspectSynthetic(0x000000FF, 0x454109F2));
    }

    @Test public void unknownImageDoesNotPassRegionGate() throws Exception {
        File file = File.createTempFile("f17-empty-", ".iso");
        try (RandomAccessFile raf = new RandomAccessFile(file, "rw")) {
            raf.setLength(40L * SECTOR);
            assertEquals(IsoRegionVerifier.Region.UNKNOWN,
                    IsoRegionVerifier.inspect(raf.getChannel(), raf.length()));
        } finally {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
        }
    }

    private IsoRegionVerifier.Region inspectSynthetic(int region, int titleId) throws Exception {
        File file = File.createTempFile("f17-xiso-", ".iso");
        try (RandomAccessFile raf = new RandomAccessFile(file, "rw")) {
            raf.setLength(36L * SECTOR);

            byte[] volume = new byte[SECTOR];
            System.arraycopy(MAGIC, 0, volume, 0, MAGIC.length);
            putLe32(volume, 0x14, 33);
            putLe32(volume, 0x18, SECTOR);
            System.arraycopy(MAGIC, 0, volume, 0x7EC, MAGIC.length);
            raf.seek(32L * SECTOR);
            raf.write(volume);

            byte[] directory = new byte[SECTOR];
            putLe32(directory, 4, 34);
            putLe32(directory, 8, 0x300);
            directory[12] = 0x20;
            byte[] name = "default.xex".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
            directory[13] = (byte) name.length;
            System.arraycopy(name, 0, directory, 14, name.length);
            raf.seek(33L * SECTOR);
            raf.write(directory);

            byte[] xex = new byte[0x300];
            xex[0] = 'X'; xex[1] = 'E'; xex[2] = 'X'; xex[3] = '2';
            putBe32(xex, 0x10, 0x100);
            putBe32(xex, 0x14, 1);
            putBe32(xex, 0x18, 0x00040006);
            putBe32(xex, 0x1C, 0x40);
            putBe32(xex, 0x40 + 0x0C, titleId);
            putBe32(xex, 0x100 + 0x178, region);
            raf.seek(34L * SECTOR);
            raf.write(xex);
            raf.getChannel().force(true);

            return IsoRegionVerifier.inspect(raf.getChannel(), raf.length());
        } finally {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
        }
    }

    private static void putLe32(byte[] bytes, int offset, int value) {
        ByteBuffer.wrap(bytes, offset, 4).order(ByteOrder.LITTLE_ENDIAN).putInt(value);
    }
    private static void putBe32(byte[] bytes, int offset, int value) {
        ByteBuffer.wrap(bytes, offset, 4).order(ByteOrder.BIG_ENDIAN).putInt(value);
    }
}
