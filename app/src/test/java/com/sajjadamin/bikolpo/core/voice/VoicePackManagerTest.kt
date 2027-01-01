package com.sajjadamin.bikolpo.core.voice

import com.sajjadamin.bikolpo.core.prefs.VoiceVersionStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.TimeUnit

class VoicePackManagerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var server: MockWebServer
    private lateinit var voicePacksDir: File
    private lateinit var store: FakeVoiceVersionStore

    private class FakeVoiceVersionStore : VoiceVersionStore {
        private val packVersions = mutableMapOf<String, Int>()
        private var detectorVersion = 0

        override fun getInstalledPackVersion(langCode: String): Int = packVersions[langCode] ?: 0
        override fun setInstalledPackVersion(langCode: String, version: Int) {
            packVersions[langCode] = version
        }
        override fun clearInstalledPackVersion(langCode: String) {
            packVersions.remove(langCode)
        }
        override fun getInstalledDetectorVersion(): Int = detectorVersion
        override fun setInstalledDetectorVersion(version: Int) {
            detectorVersion = version
        }
        override fun clearInstalledDetectorVersion() {
            detectorVersion = 0
        }
    }

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        voicePacksDir = tempFolder.newFolder("voice_packs")
        store = FakeVoiceVersionStore()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun testClient(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(2, TimeUnit.SECONDS)
        .readTimeout(2, TimeUnit.SECONDS)
        .build()

    private fun sampleManifestJson(bnVersion: Int = 1, bnUrl: String = "https://example.com/bn.tzf.gz"): String = """
        {
          "schema_version": 1,
          "updated_at": "2027-01-02T00:00:00Z",
          "shared_detector": {
            "version": 1,
            "filename": "silero_vad.onnx",
            "url": "https://example.com/silero_vad.onnx.gz",
            "size_bytes": 12345
          },
          "languages": [
            {
              "code": "bn",
              "name": "Bangla",
              "native_name": "বাংলা",
              "version": $bnVersion,
              "filename": "bn.tzf",
              "url": "$bnUrl",
              "size_bytes": 99999
            },
            {
              "code": "en",
              "name": "English",
              "native_name": "English",
              "version": 1,
              "filename": "en.tzf",
              "url": "https://example.com/en.tzf.gz",
              "size_bytes": 88888
            }
          ]
        }
    """.trimIndent()

    @Test
    fun parsesValidManifestAndRejectsHttpOrTraversalUrls() {
        val manager = VoicePackManager(
            voicePacksDir = voicePacksDir,
            versionStore = store,
            manifestUrl = server.url("/voice-packs.json").toString(),
            manifestClient = testClient(),
            downloadClient = testClient(),
            ioDispatcher = Dispatchers.Unconfined
        )

        val valid = manager.parseAndValidateManifest(sampleManifestJson(bnVersion = 3))
        assertEquals(3, valid?.languages?.first { it.code == "bn" }?.version)

        val insecureHttp = manager.parseAndValidateManifest(
            sampleManifestJson(bnUrl = "http://example.com/bn.tzf.gz")
        )
        assertNull(insecureHttp)

        val pathTraversal = manager.parseAndValidateManifest(
            sampleManifestJson().replace("\"bn.tzf\"", "\"../bn.tzf\"")
        )
        assertNull(pathTraversal)
    }

    @Test
    fun threeTierFallbackResolvesRemoteThenCacheThenDefault() = runBlocking {
        // Tier 1: Remote succeeds and caches to disk.
        server.enqueue(MockResponse().setResponseCode(200).setBody(sampleManifestJson(bnVersion = 4)))
        val manager1 = VoicePackManager(
            voicePacksDir = voicePacksDir,
            versionStore = store,
            manifestUrl = server.url("/voice-packs.json").toString(),
            manifestClient = testClient(),
            downloadClient = testClient(),
            ioDispatcher = Dispatchers.Unconfined
        )

        val fetched = manager1.refreshManifest()
        assertEquals(4, fetched.languages.first { it.code == "bn" }.version)
        assertTrue(File(voicePacksDir, VoicePackManager.MANIFEST_CACHE_FILE).isFile)

        // Tier 2: Remote returns 500 -> falls back silently to cached v4 manifest.
        server.enqueue(MockResponse().setResponseCode(500))
        val manager2 = VoicePackManager(
            voicePacksDir = voicePacksDir,
            versionStore = store,
            manifestUrl = server.url("/voice-packs.json").toString(),
            manifestClient = testClient(),
            downloadClient = testClient(),
            ioDispatcher = Dispatchers.Unconfined
        )
        val cachedFallback = manager2.refreshManifest()
        assertEquals(4, cachedFallback.languages.first { it.code == "bn" }.version)

        // Tier 3: Remote fails and no cache exists -> falls back to DEFAULT_MANIFEST.
        val freshDir = tempFolder.newFolder("fresh_voice_packs")
        server.enqueue(MockResponse().setResponseCode(404))
        val manager3 = VoicePackManager(
            voicePacksDir = freshDir,
            versionStore = store,
            manifestUrl = server.url("/voice-packs.json").toString(),
            manifestClient = testClient(),
            downloadClient = testClient(),
            ioDispatcher = Dispatchers.Unconfined
        )
        val defaultFallback = manager3.refreshManifest()
        assertEquals(VoicePackManager.DEFAULT_MANIFEST.schemaVersion, defaultFallback.schemaVersion)
        assertEquals(1, defaultFallback.languages.first { it.code == "bn" }.version)
    }

    @Test
    fun detectsUpdateAvailableWhenRemoteVersionExceedsInstalledVersion() = runBlocking {
        File(voicePacksDir, "silero_vad.onnx").writeBytes(byteArrayOf(1, 2, 3))
        File(voicePacksDir, "bn.tzf").writeBytes(byteArrayOf(4, 5, 6, 7))
        store.setInstalledDetectorVersion(1)
        store.setInstalledPackVersion("bn", 1)

        server.enqueue(MockResponse().setResponseCode(200).setBody(sampleManifestJson(bnVersion = 2)))
        val manager = VoicePackManager(
            voicePacksDir = voicePacksDir,
            versionStore = store,
            manifestUrl = server.url("/voice-packs.json").toString(),
            manifestClient = testClient(),
            downloadClient = testClient(),
            ioDispatcher = Dispatchers.Unconfined
        )

        manager.refreshManifest()

        val state = manager.packStates.value["bn"]
        assertTrue(state is VoicePackState.UpdateAvailable)
        val update = state as VoicePackState.UpdateAvailable
        assertEquals(1, update.installedVersion)
        assertEquals(2, update.latestVersion)
        assertEquals(4L, update.sizeBytes)
        assertEquals(99999L, update.downloadSizeBytes)
    }

    @Test
    fun sharedVoicePackSharesReadyStateAndDeleteAcrossLanguages() = runBlocking {
        val sharedManifest = """
            {
              "schema_version": 1,
              "updated_at": "2027-01-01T00:00:00Z",
              "shared_detector": {
                "version": 1,
                "filename": "silero_vad.onnx",
                "url": "https://example.com/silero_vad.onnx.gz",
                "size_bytes": 12345
              },
              "languages": [
                {
                  "code": "ur",
                  "pack_id": "hi-mr-ur",
                  "name": "Urdu",
                  "native_name": "اردو",
                  "version": 1,
                  "filename": "hi-mr-ur.tzf",
                  "url": "https://example.com/hi-mr-ur.tzf.gz",
                  "size_bytes": 55555
                },
                {
                  "code": "hi",
                  "pack_id": "hi-mr-ur",
                  "name": "Hindi",
                  "native_name": "हिन्दी",
                  "version": 1,
                  "filename": "hi-mr-ur.tzf",
                  "url": "https://example.com/hi-mr-ur.tzf.gz",
                  "size_bytes": 55555
                }
              ]
            }
        """.trimIndent()
        File(voicePacksDir, "silero_vad.onnx").writeBytes(byteArrayOf(1, 2, 3))
        File(voicePacksDir, "hi-mr-ur.tzf").writeBytes(byteArrayOf(9, 8, 7))
        store.setInstalledDetectorVersion(1)
        store.setInstalledPackVersion("hi-mr-ur", 1)

        server.enqueue(MockResponse().setResponseCode(200).setBody(sharedManifest))
        val manager = VoicePackManager(
            voicePacksDir = voicePacksDir,
            versionStore = store,
            manifestUrl = server.url("/voice-packs.json").toString(),
            manifestClient = testClient(),
            downloadClient = testClient(),
            ioDispatcher = Dispatchers.Unconfined
        )

        manager.refreshManifest()

        assertTrue(manager.isReady("ur"))
        assertTrue(manager.isReady("hi"))
        assertEquals(listOf("ur", "hi"), manager.sharedLanguageSpecs("hi").map { it.code })

        manager.deleteLanguage("ur")

        assertTrue(manager.packStates.value["ur"] is VoicePackState.NotDownloaded)
        assertTrue(manager.packStates.value["hi"] is VoicePackState.NotDownloaded)
    }

    @Test
    fun remoteManifestMissingNewLanguagesMergesBuiltInArabicUrduHindiPacks() = runBlocking {
        // Remote manifest only contains bn/en (simulating unpushed remote manifest)
        server.enqueue(MockResponse().setResponseCode(200).setBody(sampleManifestJson(bnVersion = 2)))
        val manager = VoicePackManager(
            voicePacksDir = voicePacksDir,
            versionStore = store,
            manifestUrl = server.url("/voice-packs.json").toString(),
            manifestClient = testClient(),
            downloadClient = testClient(),
            ioDispatcher = Dispatchers.Unconfined
        )

        val resolved = manager.refreshManifest()
        val codes = resolved.languages.map { it.code }
        assertTrue(codes.containsAll(listOf("bn", "en", "ar", "ur", "hi")))
        assertEquals(2, resolved.languages.first { it.code == "bn" }.version)
        assertEquals("hi-mr-ur", resolved.languages.first { it.code == "hi" }.resolvedPackId())
        // Backward-compatibility: missing punctuation_pack merges default cleanly.
        assertEquals(1, resolved.punctuationPack?.version)
    }

    @Test
    fun parsesManifestWithPunctuationPackTracksStateAndDeletesCleanly() = runBlocking {
        val withPunctManifest = """
            {
              "schema_version": 1,
              "updated_at": "2027-01-02T00:00:00Z",
              "shared_detector": {
                "version": 1,
                "filename": "silero_vad.onnx",
                "url": "https://example.com/silero_vad.onnx.gz",
                "size_bytes": 12345
              },
              "languages": [
                {
                  "code": "bn",
                  "name": "Bangla",
                  "native_name": "বাংলা",
                  "version": 1,
                  "filename": "bn.tzf",
                  "url": "https://example.com/bn.tzf.gz",
                  "size_bytes": 99999
                }
              ],
              "punctuation_pack": {
                "version": 2,
                "model": {
                  "filename": "model_int8.onnx",
                  "url": "https://example.com/punct.onnx.gz",
                  "size_bytes": 42000000
                },
                "tokenizer": {
                  "filename": "spm.model",
                  "url": "https://example.com/spm.model.gz",
                  "size_bytes": 560000
                }
              }
            }
        """.trimIndent()
        server.enqueue(MockResponse().setResponseCode(200).setBody(withPunctManifest))

        val manager = VoicePackManager(
            voicePacksDir = voicePacksDir,
            versionStore = store,
            manifestUrl = server.url("/voice-packs.json").toString(),
            manifestClient = testClient(),
            downloadClient = testClient(),
            ioDispatcher = Dispatchers.Unconfined
        )

        val resolved = manager.refreshManifest()
        assertEquals(2, resolved.punctuationPack?.version)
        assertTrue(!manager.isPunctuationReady())

        // Simulate installed v1 punctuation pack files -> detects UpdateAvailable for v2
        val punctDir = File(voicePacksDir, VoicePackManager.PUNCTUATION_DIR_NAME).apply { mkdirs() }
        File(punctDir, "model_int8.onnx").writeBytes(byteArrayOf(1, 2, 3, 4))
        File(punctDir, "spm.model").writeBytes(byteArrayOf(5, 6))
        store.setInstalledPunctuationPackVersion(1)
        manager.refreshStates()

        assertTrue(manager.isPunctuationReady())
        val state = manager.punctuationPackState.value
        assertTrue(state is VoicePackState.UpdateAvailable)
        val update = state as VoicePackState.UpdateAvailable
        assertEquals(1, update.installedVersion)
        assertEquals(2, update.latestVersion)

        // Rejects invalid HTTP url in punctuation_pack
        assertNull(
            manager.parseAndValidateManifest(
                withPunctManifest.replace("https://example.com/punct.onnx.gz", "http://example.com/punct.onnx.gz")
            )
        )

        manager.deletePunctuationPack()
        assertTrue(!manager.isPunctuationReady())
        assertTrue(manager.punctuationPackState.value is VoicePackState.NotDownloaded)
    }
}
