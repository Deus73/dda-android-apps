package com.digitaldope.support.update

import org.junit.Assert.assertEquals
import org.junit.Test

class UpdateVariantsTest {
    @Test fun choosesFirstSupportedArchitectureAndFallsBackToUniversal() {
        val urls = mapOf("arm64-v8a" to "https://example.invalid/arm64.apk", "armeabi-v7a" to "https://example.invalid/arm32.apk")
        assertEquals(urls["arm64-v8a"], AppUpdates.selectApkUrl("https://example.invalid/all.apk", urls, listOf("arm64-v8a", "armeabi-v7a")))
        assertEquals("https://example.invalid/all.apk", AppUpdates.selectApkUrl("https://example.invalid/all.apk", urls, listOf("x86_64")))
        assertEquals("https://example.invalid/all.apk", AppUpdates.selectApkUrl("https://example.invalid/all.apk", mapOf("x86_64" to "http://example.invalid/bad.apk"), listOf("x86_64")))
    }
}
