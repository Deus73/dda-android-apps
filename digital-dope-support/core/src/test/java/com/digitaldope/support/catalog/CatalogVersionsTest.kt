package com.digitaldope.support.catalog

import org.junit.Assert.*
import org.junit.Test

class CatalogVersionsTest {
    private fun app(id: String, title: String, pkg: String = "", code: Long? = null) =
        CatalogApp(id, title, "", "apk", "https://example.com/$id.apk", packageName = pkg, versionCode = code)

    @Test fun onlyNewestPackageVersionIsVisibleEvenAfterRename() {
        val old = app("old", "Old name 5.0.0", "com.example.app", 20)
        val new = app("new", "New name 1.0.0", "com.example.app", 21)
        assertEquals(listOf(new), CatalogVersions.latest(listOf(old, new)))
    }

    @Test fun versionNumbersAreComparedNumericallyForOlderCatalogRecords() {
        val old = app("old", "Test 0.9.0")
        val new = app("new", "Test 0.12.0")
        assertEquals(listOf(new), CatalogVersions.latest(listOf(new, old)))
    }

    @Test fun separatePackagesWithSameDisplayNameRemainDistinct() {
        assertEquals(2, CatalogVersions.latest(listOf(app("a", "Test", "com.a.app", 1), app("b", "Test", "com.b.app", 2))).size)
    }

    @Test fun updatesNeverInstallMissingAppsOrDowngrade() {
        assertFalse(CatalogVersions.needsUpdate(null, 5))
        assertFalse(CatalogVersions.needsUpdate(4, null))
        assertFalse(CatalogVersions.needsUpdate(5, 5))
        assertFalse(CatalogVersions.needsUpdate(6, 5))
        assertTrue(CatalogVersions.needsUpdate(4, 5))
    }

    @Test fun archiveKeepsEveryVersionAndOrdersNewestFirst() {
        val older = app("older", "ASK FOR HELP 0.9.0", "com.digitaldope.support")
        val newer = app("newer", "ASK FOR HELP 0.15.0", "com.digitaldope.support", 20)
        assertEquals(listOf(newer, older), CatalogVersions.all(listOf(older, newer)))
        assertEquals(listOf(newer), CatalogVersions.latest(CatalogVersions.all(listOf(older, newer))))
    }

    @Test fun archiveGroupsPlatformsAndDoesNotAddHistoricalVersionsToUpdateQueue() {
        val archived = app("archived", "ASK FOR HELP 0.14.0", "com.digitaldope.support")
        val current = app("current", "ASK HELP DDA 0.15.0", "com.digitaldope.support", 20)
        val linux = app("linux", "ASK FOR HELP 0.2.0").copy(kind = "deb")
        val all = CatalogVersions.all(listOf(linux, archived, current))
        assertEquals(3, all.size)
        assertEquals("deb", all.last().kind)
        val updates = CatalogVersions.latest(all).filter { it.kind == "apk" && CatalogVersions.needsUpdate(19, it.versionCode) }
        assertEquals(listOf(current), updates)
    }
}
