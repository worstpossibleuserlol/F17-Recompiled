package com.f17recompiled;

import org.junit.Test;
import static org.junit.Assert.*;

public class DriverStoreTest {
    @Test public void safeNameStripsTraversalAndSeparators() {
        String safe=DriverStore.safeName("../../vendor/private/driver.zip");
        assertFalse(safe.contains("/"));assertFalse(safe.contains("\\"));
        assertFalse(safe.contains(".."));assertTrue(safe.endsWith(".zip"));
    }
    @Test public void safeNameUsesFallbackForBlankValues() {
        assertEquals("custom-driver.zip",DriverStore.safeName("   "));
        assertEquals("custom-driver.zip",DriverStore.safeName(null));
    }
    @Test public void allowedExtensionsAreExplicit() {
        assertTrue(DriverStore.isAllowedExtension("zip"));assertTrue(DriverStore.isAllowedExtension("APK"));
        assertTrue(DriverStore.isAllowedExtension("so"));assertFalse(DriverStore.isAllowedExtension("json"));
        assertFalse(DriverStore.isAllowedExtension("exe"));
    }
    @Test public void displayAliasCanBeShortAndReadable() {
        assertEquals("MaliSX2",DriverStore.normalizeDisplayName("  MaliSX2  "));
        assertEquals("malisx2-173627",DriverStore.defaultDisplayName("malisx2-173627.so"));
    }
    @Test public void displayAliasRejectsBlankOrLongValues() {
        try{DriverStore.normalizeDisplayName("  ");fail("blank alias should fail");}catch(IllegalArgumentException expected){}
        try{DriverStore.normalizeDisplayName(repeat("x",49));fail("long alias should fail");}catch(IllegalArgumentException expected){}
    }
    @Test public void formatSizeUsesBinaryUnits() {
        assertEquals("0 B",DriverStore.formatSize(0));assertEquals("1.0 KB",DriverStore.formatSize(1024));
        assertEquals("1.0 MB",DriverStore.formatSize(1024L*1024L));
    }
    private static String repeat(String value,int count) {
        StringBuilder b=new StringBuilder();for(int i=0;i<count;i++)b.append(value);return b.toString();
    }
}