package com.nuvio.app.features.player

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.core.content.FileProvider
import com.nuvio.app.core.diagnostics.SentryNetworkBreadcrumbInterceptor
import com.nuvio.app.core.network.NetworkErrorInterceptor
import com.nuvio.app.features.streams.redactedForLogs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.net.URI

/**
 * Downloads subtitle files from remote URLs to local cache and provides
 * content:// URIs via FileProvider so external players can read them.
 */
object SubtitleFileCache {
    private const val TAG = "SubtitleFileCache"
    private const val SUBTITLE_CACHE_DIR = "subtitles"

    private var appContext: Context? = null
    private val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .addInterceptor(NetworkErrorInterceptor())
            .addInterceptor(SentryNetworkBreadcrumbInterceptor())
            .build()
    }

    fun initialize(context: Context) {
        appContext = context.applicationContext
    }

    private val cacheDir: File?
        get() = appContext?.let { File(it.filesDir, SUBTITLE_CACHE_DIR).also { dir -> dir.mkdirs() } }

    /**
     * Downloads subtitle files and returns updated [SubtitleInput] list with
     * content:// URIs instead of HTTP URLs.
     *
     * Subtitles that fail to download are silently skipped (not included in result).
     * Returns null if no subtitles could be downloaded.
     */
    suspend fun cacheSubtitles(subtitles: List<SubtitleInput>): List<SubtitleInput>? {
        if (subtitles.isEmpty()) return null
        val context = appContext ?: return null

        val cached = subtitles.mapNotNull { input ->
            try {
                val localUri = downloadToCache(context, input)
                if (localUri != null) {
                    input.copy(url = localUri.toString())
                } else {
                    Log.w(TAG, "Failed to download subtitle: ${input.name}")
                    null
                }
            } catch (e: Exception) {
                Log.w(TAG, "Error caching subtitle: ${input.name}", e)
                null
            }
        }

        return cached.ifEmpty { null }
    }

    /**
     * Downloads a single subtitle file and returns a content:// URI.
     */
    private suspend fun downloadToCache(context: Context, input: SubtitleInput): Uri? =
        withContext(Dispatchers.IO) {
            val dir = cacheDir ?: return@withContext null
            val extension = guessExtension(input.url)
            val sourceKey = java.security.MessageDigest.getInstance("SHA-256")
                .digest(input.url.toByteArray(Charsets.UTF_8))
                .take(6)
                .joinToString("") { byte -> "%02x".format(byte) }
            val filename = sanitizeFilename("${input.lang}_${input.name}_$sourceKey.$extension")
            val file = File(dir, filename)

            try {
                // Keep previously cached subtitles across playback sessions and app restarts.
                if (file.isFile && file.length() > 0L) {
                    return@withContext FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        file
                    )
                }
                if (input.url.startsWith("file:")) {
                    File(URI(input.url)).copyTo(file, overwrite = true)
                    return@withContext FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                }
                val request = Request.Builder().url(input.url).build()
                okHttpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        Log.w(TAG, "HTTP ${response.code} downloading subtitle: ${input.url.redactedForLogs()}")
                        return@withContext null
                    }

                    val body = response.body ?: return@withContext null
                    file.outputStream().use { output ->
                        body.byteStream().copyTo(output)
                    }
                }

                // Return content:// URI via FileProvider
                FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    file
                )
            } catch (e: Exception) {
                Log.w(TAG, "Failed to download subtitle file: ${input.url.redactedForLogs()}", e)
                file.delete()
                null
            }
        }

    /** Copies a user-picked content URI into persistent app storage. */
    suspend fun cacheExternalSubtitle(uri: Uri, displayName: String): Uri? =
        withContext(Dispatchers.IO) {
            val context = appContext ?: return@withContext null
            val dir = cacheDir ?: return@withContext null
            runCatching {
                val safeName = sanitizeFilename(displayName.ifBlank { "external-subtitle.srt" })
                val key = java.security.MessageDigest.getInstance("SHA-256")
                    .digest(uri.toString().toByteArray(Charsets.UTF_8))
                    .take(6)
                    .joinToString("") { byte -> "%02x".format(byte) }
                val extension = safeName.substringAfterLast('.', "srt").ifBlank { "srt" }
                val file = File(dir, "local_$key.$extension")
                if (!file.isFile || file.length() == 0L) {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        file.outputStream().use { output -> input.copyTo(output) }
                    } ?: return@withContext null
                }
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            }.getOrNull()
        }

    /**
     * Removes all cached subtitle files.
     */
    fun clearCache() {
        try {
            cacheDir?.listFiles()?.forEach { it.delete() }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to clear subtitle cache", e)
        }
    }

    private fun guessExtension(url: String): String {
        val path = url.substringBefore('?').substringBefore('#').trimEnd('/')
        return when {
            path.endsWith(".vtt", ignoreCase = true) -> "vtt"
            path.endsWith(".ass", ignoreCase = true) -> "ass"
            path.endsWith(".ssa", ignoreCase = true) -> "ssa"
            path.endsWith(".ttml", ignoreCase = true) -> "ttml"
            path.endsWith(".dfxp", ignoreCase = true) -> "dfxp"
            else -> "srt"
        }
    }

    private fun sanitizeFilename(name: String): String {
        return name.replace(Regex("[^a-zA-Z0-9._\\-]"), "_")
            .take(100) // Limit filename length
    }
}
