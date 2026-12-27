package com.digitaldope.support.catalog

import org.junit.Assert.*
import org.junit.Test

class CatalogValidationTest {
    @Test fun rejectsLinksThatCannotBeOpenedAsHttpsDownloads() {
        listOf("http://example.com/a.apk", "javascript:alert(1)", "file:///a.apk", "https://",
            "https://user:password@example.com/a.apk", "https://example.com/a b.apk").forEach {
            assertFalse(it, CatalogValidation.validUrl(it))
        }
        assertTrue(CatalogValidation.validUrl("https://drive.google.com/uc?export=download&id=123"))
        assertTrue(CatalogValidation.validUrl("https://example.com/profile.mobileconfig"))
    }

    @Test fun onlyAcceptsSupportedFileExtensionsAndCatalogFields() {
        assertEquals("apk", CatalogValidation.kindForFile("APP.APK"))
        assertEquals("mobileconfig", CatalogValidation.kindForFile("profile.mobileconfig"))
        assertNull(CatalogValidation.kindForFile("app.apk.zip"))
        assertNull(CatalogValidation.kindForFile("apk"))
        assertFalse(CatalogValidation.valid(" ", "", "apk", "https://example.com/a.apk"))
        assertTrue(CatalogValidation.valid("App", "", "exe", "https://example.com/a.exe"))
        for (kind in CatalogValidation.kinds) {
            assertEquals(kind, CatalogValidation.kindForFile("download.$kind"))
            assertTrue(CatalogValidation.valid("App", "", kind, "https://example.com/download.$kind"))
            assertFalse(CatalogValidation.platform(kind) == "Overig")
        }
        assertFalse(CatalogValidation.valid("App", "", "sh", "https://example.com/a.sh"))
        assertFalse(CatalogValidation.valid("App", "a".repeat(2001), "apk", "https://example.com/a.apk"))
        assertTrue(CatalogValidation.valid("App", "", "apk", "https://example.com/a.apk"))
    }
}
