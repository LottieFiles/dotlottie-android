package com.lottiefiles.dotlottie.core.loader

import com.lottiefiles.dotlottie.core.util.DotLottieContent
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class NetworkLoaderCacheTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun returnsCachedJsonForUrlWithoutJsonExtension() {
        val cacheDir = tempFolder.newFolder("cache")
        val url = "https://example.com/animations/hero?token=abc123"
        val expectedJson = """{"v":"5.7.4","layers":[]}"""
        File(cacheDir, "${url.hashCode()}.json").writeText(expectedJson)

        val result = readCachedContent(cacheDir, url)

        assertTrue(result is DotLottieContent.Json)
        assertEquals(expectedJson, (result as DotLottieContent.Json).jsonString)
    }

    @Test
    fun returnsCachedJsonForUrlWithQueryStringAfterJsonExtension() {
        val cacheDir = tempFolder.newFolder("cache")
        val url = "https://example.com/animations/hero.json?v=2"
        val expectedJson = """{"v":"5.7.4"}"""
        File(cacheDir, "${url.hashCode()}.json").writeText(expectedJson)

        val result = readCachedContent(cacheDir, url)

        assertTrue(result is DotLottieContent.Json)
        assertEquals(expectedJson, (result as DotLottieContent.Json).jsonString)
    }

    @Test
    fun returnsCachedBytesForBinaryDotLottie() {
        val cacheDir = tempFolder.newFolder("cache")
        val url = "https://example.com/animations/hero.lottie"
        val expectedBytes = byteArrayOf(0x50, 0x4B, 0x03, 0x04)
        File(cacheDir, "${url.hashCode()}.bytes").writeBytes(expectedBytes)

        val result = readCachedContent(cacheDir, url)

        assertTrue(result is DotLottieContent.Binary)
        assertArrayEquals(expectedBytes, (result as DotLottieContent.Binary).data)
    }

    @Test
    fun returnsTheNewerFileWhenBothAreCached() {
        val cacheDir = tempFolder.newFolder("cache")
        val url = "https://example.com/animations/hero"
        val json = File(cacheDir, "${url.hashCode()}.json").apply { writeText("""{"v":"5.7.4"}""") }
        val bytes = File(cacheDir, "${url.hashCode()}.bytes").apply { writeBytes(byteArrayOf(0x50, 0x4B, 0x03, 0x04)) }
        val now = System.currentTimeMillis()

        json.setLastModified(now - 60_000)
        bytes.setLastModified(now)
        assertTrue(readCachedContent(cacheDir, url) is DotLottieContent.Binary)

        json.setLastModified(now)
        bytes.setLastModified(now - 60_000)
        assertTrue(readCachedContent(cacheDir, url) is DotLottieContent.Json)
    }

    @Test
    fun returnsNullWhenCacheIsEmpty() {
        val cacheDir = tempFolder.newFolder("cache")
        val url = "https://example.com/animations/missing"

        val result = readCachedContent(cacheDir, url)

        assertNull(result)
    }
}
