package com.sajjadamin.bikolpo.core.voice

import android.content.Context
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import com.sajjadamin.bikolpo.BuildConfig
import com.sajjadamin.bikolpo.core.prefs.BikolpoPreferences
import com.sajjadamin.bikolpo.core.prefs.VoiceVersionStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream
import kotlin.coroutines.coroutineContext

data class VoiceManifest(
    @SerializedName("schema_version") val schemaVersion: Int,
    @SerializedName("updated_at") val updatedAt: String,
    @SerializedName("shared_detector") val sharedDetector: DetectorSpec,
    @SerializedName("languages") val languages: List<LanguagePackSpec>,
    @SerializedName("punctuation_pack") val punctuationPack: PunctuationPackSpec? = null
)

data class PunctuationPackFileSpec(
    @SerializedName("filename") val filename: String,
    @SerializedName("url") val url: String,
    @SerializedName("size_bytes") val sizeBytes: Long,
    @SerializedName("sha256") val sha256: String? = null
)

data class PunctuationPackSpec(
    @SerializedName("version") val version: Int,
    @SerializedName("model") val model: PunctuationPackFileSpec,
    @SerializedName("tokenizer") val tokenizer: PunctuationPackFileSpec
) {
    fun totalDownloadBytes(): Long = (model.sizeBytes + tokenizer.sizeBytes).coerceAtLeast(0L)
}

data class DetectorSpec(
    @SerializedName("version") val version: Int,
    @SerializedName("filename") val filename: String,
    @SerializedName("url") val url: String,
    @SerializedName("size_bytes") val sizeBytes: Long
)

data class LanguagePackSpec(
    @SerializedName("code") val code: String,
    @SerializedName("pack_id") val packId: String? = null,
    @SerializedName("name") val name: String,
    @SerializedName("native_name") val nativeName: String,
    @SerializedName("version") val version: Int,
    @SerializedName("filename") val filename: String,
    @SerializedName("url") val url: String,
    @SerializedName("size_bytes") val sizeBytes: Long
) {
    fun resolvedPackId(): String = packId?.takeIf { it.isNotBlank() } ?: code
}

sealed class VoicePackState {
    data object NotDownloaded : VoicePackState()
    data class Downloading(val progress: Float) : VoicePackState()
    data class Installed(
        val sizeBytes: Long,
        val installedVersion: Int
    ) : VoicePackState()

    data class UpdateAvailable(
        val sizeBytes: Long,
        val installedVersion: Int,
        val latestVersion: Int,
        val downloadSizeBytes: Long
    ) : VoicePackState()

    data class Error(val message: String) : VoicePackState()
}

class VoicePackManager(
    private val voicePacksDir: File,
    private val versionStore: VoiceVersionStore,
    private val manifestUrl: String = BuildConfig.VOICE_MANIFEST_URL,
    private val manifestClient: OkHttpClient = defaultManifestClient(),
    private val downloadClient: OkHttpClient = defaultDownloadClient(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    constructor(
        context: Context,
        preferences: BikolpoPreferences = BikolpoPreferences(context)
    ) : this(
        voicePacksDir = File(context.filesDir, VOICE_PACKS_DIR_NAME),
        versionStore = preferences
    )

    private val gson = Gson()
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)

    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val activeCalls = ConcurrentHashMap<String, Call>()

    private val _manifest = MutableStateFlow(loadInitialManifest())
    val manifest: StateFlow<VoiceManifest> = _manifest.asStateFlow()

    private val _packStates = MutableStateFlow<Map<String, VoicePackState>>(emptyMap())
    val packStates: StateFlow<Map<String, VoicePackState>> = _packStates.asStateFlow()

    private val _punctuationPackState = MutableStateFlow<VoicePackState>(VoicePackState.NotDownloaded)
    val punctuationPackState: StateFlow<VoicePackState> = _punctuationPackState.asStateFlow()

    init {
        voicePacksDir.mkdirs()
        refreshStates()
    }

    fun getPackFile(langCode: String): File {
        val spec = findLanguageSpec(langCode) ?: error("Unsupported voice language: $langCode")
        return File(voicePacksDir, spec.filename)
    }

    fun getDetectorFile(): File = File(voicePacksDir, _manifest.value.sharedDetector.filename)

    fun getPunctuationDir(): File = File(voicePacksDir, PUNCTUATION_DIR_NAME)

    fun getPunctuationModelFile(): File {
        val filename = _manifest.value.punctuationPack?.model?.filename ?: DEFAULT_PUNCT_MODEL_FILENAME
        return File(getPunctuationDir(), filename)
    }

    fun getPunctuationTokenizerFile(): File {
        val filename = _manifest.value.punctuationPack?.tokenizer?.filename ?: DEFAULT_PUNCT_TOKENIZER_FILENAME
        return File(getPunctuationDir(), filename)
    }

    fun isPunctuationReady(): Boolean {
        val model = getPunctuationModelFile()
        val tok = getPunctuationTokenizerFile()
        return model.isFile && model.length() > 0L && tok.isFile && tok.length() > 0L
    }

    fun isReady(langCode: String): Boolean {
        val spec = findLanguageSpec(langCode) ?: return false
        val packFile = File(voicePacksDir, spec.filename)
        val detectorFile = getDetectorFile()
        return packFile.isFile && packFile.length() > 0L &&
            detectorFile.isFile && detectorFile.length() > 0L
    }

    suspend fun refreshManifest(): VoiceManifest = withContext(ioDispatcher) {
        val resolved = resolveManifestWithFallback()
        _manifest.value = resolved
        refreshStates()
        resolved
    }

    fun sharedLanguageSpecs(langCode: String): List<LanguagePackSpec> {
        val spec = findLanguageSpec(langCode) ?: return emptyList()
        val pid = spec.resolvedPackId()
        return _manifest.value.languages.filter { it.resolvedPackId() == pid }
    }

    fun refreshStates() {
        val currentManifest = _manifest.value
        val detectorExists = getDetectorFile().let { it.isFile && it.length() > 0L }
        val installedDetectorVer = versionStore.getInstalledDetectorVersion()
        val detectorNeedsUpdate = installedDetectorVer in 1 until currentManifest.sharedDetector.version

        val next = mutableMapOf<String, VoicePackState>()
        for (spec in currentManifest.languages) {
            val packKey = spec.resolvedPackId()
            val existing = _packStates.value[spec.code]
            if (activeJobs[packKey]?.isActive == true && existing is VoicePackState.Downloading) {
                next[spec.code] = existing
                continue
            }

            val packFile = File(voicePacksDir, spec.filename)
            if (packFile.isFile && packFile.length() > 0L && detectorExists) {
                val installedVer = versionStore.getInstalledPackVersion(packKey)
                    .takeIf { it > 0 }
                    ?: versionStore.getInstalledPackVersion(spec.code).takeIf { it > 0 }
                    ?: 1
                if (spec.version > installedVer || detectorNeedsUpdate) {
                    next[spec.code] = VoicePackState.UpdateAvailable(
                        sizeBytes = packFile.length(),
                        installedVersion = installedVer,
                        latestVersion = spec.version,
                        downloadSizeBytes = spec.sizeBytes
                    )
                } else {
                    next[spec.code] = VoicePackState.Installed(
                        sizeBytes = packFile.length(),
                        installedVersion = installedVer
                    )
                }
            } else {
                next[spec.code] = VoicePackState.NotDownloaded
            }
        }
        _packStates.value = next

        val punctSpec = currentManifest.punctuationPack
        if (activeJobs[PUNCTUATION_CALL_KEY]?.isActive == true &&
            _punctuationPackState.value is VoicePackState.Downloading
        ) {
            return
        }
        if (punctSpec != null && isPunctuationReady()) {
            val installedVer = versionStore.getInstalledPunctuationPackVersion().takeIf { it > 0 } ?: 1
            val totalInstalledBytes = getPunctuationModelFile().length() + getPunctuationTokenizerFile().length()
            _punctuationPackState.value = if (punctSpec.version > installedVer) {
                VoicePackState.UpdateAvailable(
                    sizeBytes = totalInstalledBytes,
                    installedVersion = installedVer,
                    latestVersion = punctSpec.version,
                    downloadSizeBytes = punctSpec.totalDownloadBytes()
                )
            } else {
                VoicePackState.Installed(
                    sizeBytes = totalInstalledBytes,
                    installedVersion = installedVer
                )
            }
        } else {
            _punctuationPackState.value = VoicePackState.NotDownloaded
        }
    }

    fun downloadLanguage(langCode: String) {
        val initialSpec = findLanguageSpec(langCode)
        val initialKey = initialSpec?.resolvedPackId() ?: langCode
        if (activeJobs[initialKey]?.isActive == true) return

        val job = scope.launch {
            updateStateForPack(initialKey, langCode, VoicePackState.Downloading(0f))
            try {
                // Always refresh the remote catalog before downloading so updates/URLs stay fresh.
                val resolvedManifest = resolveManifestWithFallback()
                _manifest.value = resolvedManifest

                val spec = resolvedManifest.languages.find { it.code == langCode }
                    ?: error("Language not available")
                val packKey = spec.resolvedPackId()
                val detectorSpec = resolvedManifest.sharedDetector

                val detectorFile = File(voicePacksDir, detectorSpec.filename)
                val installedDetectorVer = versionStore.getInstalledDetectorVersion()
                val needsDetector = !detectorFile.isFile ||
                    detectorFile.length() <= 0L ||
                    (installedDetectorVer in 1 until detectorSpec.version)

                val totalExpectedBytes = spec.sizeBytes + if (needsDetector) detectorSpec.sizeBytes else 0L
                var completedBytes = 0L

                if (needsDetector) {
                    downloadAndDecompressGz(
                        callKey = packKey,
                        url = detectorSpec.url,
                        destFile = detectorFile,
                        fallbackCompressedBytes = detectorSpec.sizeBytes
                    ) { downloaded, _ ->
                        val denom = totalExpectedBytes.coerceAtLeast(1L).toFloat()
                        val progress = ((completedBytes + downloaded).toFloat() / denom).coerceIn(0f, 0.99f)
                        updateStateForPack(packKey, langCode, VoicePackState.Downloading(progress))
                    }
                    versionStore.setInstalledDetectorVersion(detectorSpec.version)
                    completedBytes += detectorSpec.sizeBytes
                }

                val packFile = File(voicePacksDir, spec.filename)
                downloadAndDecompressGz(
                    callKey = packKey,
                    url = spec.url,
                    destFile = packFile,
                    fallbackCompressedBytes = spec.sizeBytes
                ) { downloaded, contentLength ->
                    val denom = when {
                        needsDetector -> totalExpectedBytes
                        contentLength > 0L -> contentLength
                        else -> spec.sizeBytes
                    }.coerceAtLeast(1L)
                    val progress = ((completedBytes + downloaded).toFloat() / denom.toFloat()).coerceIn(0f, 1f)
                    updateStateForPack(packKey, langCode, VoicePackState.Downloading(progress))
                }

                versionStore.setInstalledPackVersion(packKey, spec.version)
                updateStateForPack(
                    packKey,
                    langCode,
                    VoicePackState.Installed(
                        sizeBytes = packFile.length(),
                        installedVersion = spec.version
                    )
                )
            } catch (_: CancellationException) {
                refreshStates()
            } catch (_: Exception) {
                updateStateForPack(
                    initialKey,
                    langCode,
                    VoicePackState.Error("Couldn't download voice pack. Please check your connection and try again.")
                )
            } finally {
                activeCalls.remove(initialKey)
                activeJobs.remove(initialKey)
            }
        }
        activeJobs[initialKey] = job
    }

    fun cancelDownload(langCode: String) {
        val packKey = findLanguageSpec(langCode)?.resolvedPackId() ?: langCode
        activeCalls.remove(packKey)?.cancel()
        activeJobs.remove(packKey)?.cancel()
        refreshStates()
    }

    fun deleteLanguage(langCode: String) {
        cancelDownload(langCode)
        val spec = findLanguageSpec(langCode) ?: return
        val packKey = spec.resolvedPackId()
        File(voicePacksDir, spec.filename).delete()
        versionStore.clearInstalledPackVersion(packKey)
        for (shared in sharedLanguageSpecs(langCode)) {
            versionStore.clearInstalledPackVersion(shared.code)
        }

        val anyPackLeft = _manifest.value.languages.any { other ->
            val f = File(voicePacksDir, other.filename)
            f.isFile && f.length() > 0L
        }
        if (!anyPackLeft) {
            getDetectorFile().delete()
            versionStore.clearInstalledDetectorVersion()
        }
        refreshStates()
    }

    fun downloadPunctuationPack() {
        if (activeJobs[PUNCTUATION_CALL_KEY]?.isActive == true) return
        val job = scope.launch {
            _punctuationPackState.value = VoicePackState.Downloading(0f)
            try {
                val resolvedManifest = resolveManifestWithFallback()
                _manifest.value = resolvedManifest
                val spec = resolvedManifest.punctuationPack ?: DEFAULT_PUNCTUATION_PACK

                val totalBytes = spec.totalDownloadBytes().coerceAtLeast(1L)
                var completedBytes = 0L

                val tokFile = File(getPunctuationDir(), spec.tokenizer.filename)
                downloadAndDecompressGz(
                    callKey = PUNCTUATION_CALL_KEY,
                    url = spec.tokenizer.url,
                    destFile = tokFile,
                    fallbackCompressedBytes = spec.tokenizer.sizeBytes,
                    expectedSha256 = spec.tokenizer.sha256
                ) { downloaded, _ ->
                    val progress = ((completedBytes + downloaded).toFloat() / totalBytes.toFloat())
                        .coerceIn(0f, 0.99f)
                    _punctuationPackState.value = VoicePackState.Downloading(progress)
                }
                completedBytes += spec.tokenizer.sizeBytes

                val modelFile = File(getPunctuationDir(), spec.model.filename)
                downloadAndDecompressGz(
                    callKey = PUNCTUATION_CALL_KEY,
                    url = spec.model.url,
                    destFile = modelFile,
                    fallbackCompressedBytes = spec.model.sizeBytes,
                    expectedSha256 = spec.model.sha256
                ) { downloaded, _ ->
                    val progress = ((completedBytes + downloaded).toFloat() / totalBytes.toFloat())
                        .coerceIn(0f, 1f)
                    _punctuationPackState.value = VoicePackState.Downloading(progress)
                }

                versionStore.setInstalledPunctuationPackVersion(spec.version)
                _punctuationPackState.value = VoicePackState.Installed(
                    sizeBytes = modelFile.length() + tokFile.length(),
                    installedVersion = spec.version
                )
            } catch (_: CancellationException) {
                refreshStates()
            } catch (_: Exception) {
                _punctuationPackState.value = VoicePackState.Error(
                    "Couldn't download Smart Punctuation pack. Please check your connection and try again."
                )
            } finally {
                activeCalls.remove(PUNCTUATION_CALL_KEY)
                activeJobs.remove(PUNCTUATION_CALL_KEY)
            }
        }
        activeJobs[PUNCTUATION_CALL_KEY] = job
    }

    fun cancelPunctuationDownload() {
        activeCalls.remove(PUNCTUATION_CALL_KEY)?.cancel()
        activeJobs.remove(PUNCTUATION_CALL_KEY)?.cancel()
        refreshStates()
    }

    fun deletePunctuationPack() {
        cancelPunctuationDownload()
        getPunctuationModelFile().delete()
        getPunctuationTokenizerFile().delete()
        getPunctuationDir().takeIf { it.isDirectory && it.listFiles().isNullOrEmpty() }?.delete()
        versionStore.clearInstalledPunctuationPackVersion()
        refreshStates()
    }

    private fun findLanguageSpec(langCode: String): LanguagePackSpec? =
        _manifest.value.languages.find { it.code == langCode }

    private fun loadInitialManifest(): VoiceManifest {
        val cached = readCachedManifest()
        return if (cached != null) mergeWithDefaultManifest(cached) else DEFAULT_MANIFEST
    }

    private fun resolveManifestWithFallback(): VoiceManifest {
        val remote = fetchRemoteManifest()
        if (remote != null) {
            val merged = mergeWithDefaultManifest(remote.first)
            writeManifestCache(remote.second)
            return merged
        }
        val cached = readCachedManifest()
        if (cached != null) {
            return mergeWithDefaultManifest(cached)
        }
        return DEFAULT_MANIFEST
    }

    private fun mergeWithDefaultManifest(manifest: VoiceManifest): VoiceManifest {
        val existingCodes = manifest.languages.map { it.code }.toSet()
        val missingDefaults = DEFAULT_MANIFEST.languages.filter { it.code !in existingCodes }
        val mergedPunct = manifest.punctuationPack ?: DEFAULT_MANIFEST.punctuationPack
        return if (missingDefaults.isEmpty() && mergedPunct == manifest.punctuationPack) {
            manifest
        } else {
            manifest.copy(
                languages = manifest.languages + missingDefaults,
                punctuationPack = mergedPunct
            )
        }
    }

    private fun fetchRemoteManifest(): Pair<VoiceManifest, String>? {
        if (!isValidManifestUrl(manifestUrl)) return null
        return try {
            val request = Request.Builder().url(manifestUrl).build()
            manifestClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val raw = response.body?.string() ?: return null
                val parsed = parseAndValidateManifest(raw) ?: return null
                parsed to raw
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun readCachedManifest(): VoiceManifest? {
        val cacheFile = File(voicePacksDir, MANIFEST_CACHE_FILE)
        if (!cacheFile.isFile || cacheFile.length() <= 0L) return null
        return try {
            parseAndValidateManifest(cacheFile.readText())
        } catch (_: Exception) {
            null
        }
    }

    private fun writeManifestCache(rawJson: String) {
        try {
            voicePacksDir.mkdirs()
            val cacheFile = File(voicePacksDir, MANIFEST_CACHE_FILE)
            val tmpFile = File(voicePacksDir, "$MANIFEST_CACHE_FILE.tmp")
            tmpFile.writeText(rawJson)
            if (cacheFile.exists()) cacheFile.delete()
            if (!tmpFile.renameTo(cacheFile)) {
                tmpFile.copyTo(cacheFile, overwrite = true)
                tmpFile.delete()
            }
        } catch (_: Exception) {
        }
    }

    internal fun parseAndValidateManifest(rawJson: String): VoiceManifest? {
        val parsed = try {
            gson.fromJson(rawJson, VoiceManifest::class.java)
        } catch (_: Exception) {
            return null
        } ?: return null

        if (parsed.schemaVersion < 1) return null
        if (!isValidHttpsDownload(parsed.sharedDetector.url, parsed.sharedDetector.filename)) {
            return null
        }
        if (parsed.languages.isEmpty()) return null
        for (lang in parsed.languages) {
            if (lang.code.isBlank() || lang.name.isBlank() || lang.version < 1) return null
            if (!isValidHttpsDownload(lang.url, lang.filename)) return null
        }
        parsed.punctuationPack?.let { punct ->
            if (punct.version < 1) return null
            if (!isValidHttpsDownload(punct.model.url, punct.model.filename)) return null
            if (!isValidHttpsDownload(punct.tokenizer.url, punct.tokenizer.filename)) return null
        }
        return parsed
    }

    private fun isValidHttpsDownload(url: String?, filename: String?): Boolean {
        if (url.isNullOrBlank() || filename.isNullOrBlank()) return false
        if (!url.startsWith("https://", ignoreCase = true)) return false
        if (filename.contains('/') || filename.contains('\\') || filename.contains("..")) return false
        return true
    }

    private fun isValidManifestUrl(url: String): Boolean =
        url.startsWith("https://", ignoreCase = true) ||
            url.startsWith("http://127.0.0.1") ||
            url.startsWith("http://localhost")

    private suspend fun downloadAndDecompressGz(
        callKey: String,
        url: String,
        destFile: File,
        fallbackCompressedBytes: Long,
        expectedSha256: String? = null,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ) {
        if (!url.startsWith("https://", ignoreCase = true)) {
            throw IOException("Insecure download URL rejected")
        }
        voicePacksDir.mkdirs()
        destFile.parentFile?.mkdirs()
        val tmpDir = File(voicePacksDir, ".tmp").apply { mkdirs() }
        val tmpFile = File(tmpDir, "${destFile.name}.tmp")
        if (tmpFile.exists()) tmpFile.delete()

        val request = Request.Builder().url(url).build()
        val call = downloadClient.newCall(request)
        activeCalls[callKey] = call

        try {
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("HTTP ${response.code}")
                }
                val body = response.body ?: throw IOException("Empty response")
                val total = body.contentLength().takeIf { it > 0L } ?: fallbackCompressedBytes

                val countingStream = CountingInputStream(body.byteStream()) { readBytes ->
                    onProgress(readBytes, total)
                }

                val expectedHex = expectedSha256?.trim()?.takeIf { it.isNotEmpty() }
                val digest = expectedHex?.let {
                    MessageDigest.getInstance("SHA-256")
                }

                GZIPInputStream(countingStream, 32 * 1024).use { gzIn ->
                    FileOutputStream(tmpFile).use { out ->
                        val buffer = ByteArray(32 * 1024)
                        while (true) {
                            coroutineContext.ensureActive()
                            val n = gzIn.read(buffer)
                            if (n < 0) break
                            if (n > 0) {
                                digest?.update(buffer, 0, n)
                                out.write(buffer, 0, n)
                            }
                        }
                        out.fd.sync()
                    }
                }

                if (digest != null && expectedHex != null) {
                    val actualHex = digest.digest().joinToString("") { b -> "%02x".format(b) }
                    if (!actualHex.equals(expectedHex, ignoreCase = true)) {
                        throw IOException("Checksum mismatch for ${destFile.name}")
                    }
                }
            }

            if (destFile.exists()) destFile.delete()
            if (!tmpFile.renameTo(destFile)) {
                tmpFile.copyTo(destFile, overwrite = true)
                tmpFile.delete()
            }
        } catch (t: Throwable) {
            tmpFile.delete()
            throw t
        }
    }

    private fun updateStateForPack(packKey: String, fallbackLang: String, state: VoicePackState) {
        val matchingCodes = _manifest.value.languages
            .filter { it.resolvedPackId() == packKey }
            .map { it.code }
            .ifEmpty { listOf(fallbackLang) }
        _packStates.update { current ->
            current.toMutableMap().apply {
                for (code in matchingCodes) {
                    put(code, state)
                }
            }
        }
    }

    private class CountingInputStream(
        input: InputStream,
        private val onRead: (Long) -> Unit
    ) : FilterInputStream(input) {
        private var totalRead = 0L
        private var lastReported = 0L

        override fun read(): Int {
            val b = super.read()
            if (b >= 0) {
                totalRead++
                reportIfNeeded()
            }
            return b
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            val n = super.read(b, off, len)
            if (n > 0) {
                totalRead += n
                reportIfNeeded()
            }
            return n
        }

        private fun reportIfNeeded() {
            if (totalRead - lastReported >= 64 * 1024) {
                lastReported = totalRead
                onRead(totalRead)
            }
        }
    }

    companion object {
        const val VOICE_PACKS_DIR_NAME = "voice_packs"
        const val PUNCTUATION_DIR_NAME = "punctuation"
        const val DEFAULT_PUNCT_MODEL_FILENAME = "model_int8.onnx"
        const val DEFAULT_PUNCT_TOKENIZER_FILENAME = "spm.model"
        const val MANIFEST_CACHE_FILE = "manifest_cache.json"
        private const val PUNCTUATION_CALL_KEY = "__punctuation_pack__"

        val DEFAULT_PUNCTUATION_PACK = PunctuationPackSpec(
            version = 1,
            model = PunctuationPackFileSpec(
                filename = DEFAULT_PUNCT_MODEL_FILENAME,
                url = "https://github.com/sajjad-amin/bikolpo-keyboard-android/releases/download/punctuation-v1/punct_47lang_int8.onnx.gz",
                sizeBytes = 42_509_436L,
                sha256 = "c818aba349d6e8de54e5298b119183b5a21a254e28cec0cb8fade8128902ac8b"
            ),
            tokenizer = PunctuationPackFileSpec(
                filename = DEFAULT_PUNCT_TOKENIZER_FILENAME,
                url = "https://github.com/sajjad-amin/bikolpo-keyboard-android/releases/download/punctuation-v1/punct_47lang_spm.model.gz",
                sizeBytes = 563_480L,
                sha256 = "1bc15b6e5fd80dfac9999582ce3efcad2ac1f7cf4e0e9769b329f5de9ca5af47"
            )
        )

        val DEFAULT_MANIFEST = VoiceManifest(
            schemaVersion = 1,
            updatedAt = "2027-01-02T00:00:00Z",
            sharedDetector = DetectorSpec(
                version = 1,
                filename = "silero_vad.onnx",
                url = "https://huggingface.co/TelegramMessenger/TinyASR/resolve/main/models/silero_vad.onnx.gz",
                sizeBytes = 1_936_861L
            ),
            languages = listOf(
                LanguagePackSpec(
                    code = "bn",
                    packId = "bn",
                    name = "Bangla",
                    nativeName = "বাংলা",
                    version = 1,
                    filename = "bn.tzf",
                    url = "https://huggingface.co/TelegramMessenger/TinyASR/resolve/main/models/bn.tzf.gz",
                    sizeBytes = 35_834_382L
                ),
                LanguagePackSpec(
                    code = "en",
                    packId = "en",
                    name = "English",
                    nativeName = "English",
                    version = 1,
                    filename = "en.tzf",
                    url = "https://huggingface.co/TelegramMessenger/TinyASR/resolve/main/models/en-ru-uk.tzf.gz",
                    sizeBytes = 33_400_935L
                ),
                LanguagePackSpec(
                    code = "ar",
                    packId = "ar",
                    name = "Arabic",
                    nativeName = "العربية",
                    version = 1,
                    filename = "ar.tzf",
                    url = "https://huggingface.co/TelegramMessenger/TinyASR/resolve/main/models/ar.tzf.gz",
                    sizeBytes = 31_288_180L
                ),
                LanguagePackSpec(
                    code = "ur",
                    packId = "hi-mr-ur",
                    name = "Urdu",
                    nativeName = "اردو",
                    version = 1,
                    filename = "hi-mr-ur.tzf",
                    url = "https://huggingface.co/TelegramMessenger/TinyASR/resolve/main/models/hi-mr-ur.tzf.gz",
                    sizeBytes = 31_845_582L
                ),
                LanguagePackSpec(
                    code = "hi",
                    packId = "hi-mr-ur",
                    name = "Hindi",
                    nativeName = "हिन्दी",
                    version = 1,
                    filename = "hi-mr-ur.tzf",
                    url = "https://huggingface.co/TelegramMessenger/TinyASR/resolve/main/models/hi-mr-ur.tzf.gz",
                    sizeBytes = 31_845_582L
                )
            ),
            punctuationPack = DEFAULT_PUNCTUATION_PACK
        )

        private fun defaultManifestClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .writeTimeout(8, TimeUnit.SECONDS)
            .build()

        private fun defaultDownloadClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .build()
    }
}
