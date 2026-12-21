package com.f17recompiled;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
public class ModStoreTest {
    @Test public void formatSizeUsesBinaryUnits() {
        assertEquals("0 B", ModStore.formatSize(0));
        assertEquals("1.0 KB", ModStore.formatSize(1024));
        assertEquals("1.0 MB", ModStore.formatSize(1024L * 1024L));
    }
}
