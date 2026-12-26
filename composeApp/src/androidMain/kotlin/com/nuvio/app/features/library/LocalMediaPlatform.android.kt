package com.nuvio.app.features.library

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.webkit.MimeTypeMap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.nuvio.app.features.streams.StreamSubtitle

actual object LocalMediaPlatform {
    private const val preferencesName = "nuvio_local_media"
    private const val folderUriKey = "tree_uri"
    private var appContext: Context? = null
    private var cachedScanResult: LocalMediaScanResult? = null
    private var cachedScanAtMillis: Long = 0L
    private const val scanCacheTtlMillis = 30_000L

    fun initialize(context: Context) {
        appContext = context.applicationContext
    }

    private fun savedTreeUri(): Uri? =
        appContext?.getSharedPreferences(preferencesName, Context.MODE_PRIVATE)
            ?.getString(folderUriKey, null)
            ?.let(Uri::parse)

    fun rememberTreeUri(uri: Uri) {
        cachedScanResult = null
        cachedScanAtMillis = 0L
        appContext?.getSharedPreferences(preferencesName, Context.MODE_PRIVATE)
            ?.edit()
            ?.putString(folderUriKey, uri.toString())
            ?.apply()
    }

    /**
     * Copies a completed Telegram download into the folder selected for Your Media.
     * The original TDLib cache file is retained so playback and Telegram resume remain safe.
     */
    fun copyCompletedDownloadToYourMedia(sourceFile: java.io.File, displayName: String): String? {
        val context = appContext ?: return null
        val treeUri = savedTreeUri() ?: return null
        if (!sourceFile.isFile || sourceFile.length() <= 0L) return null
        return runCatching {
            val rootId = DocumentsContract.getTreeDocumentId(treeUri)
            val rootUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootId)
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, rootId)
            val existingId = context.contentResolver.query(
                childrenUri,
                arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_MIME_TYPE,
                ),
                null,
                null,
                null,
            )?.use { cursor ->
                val idIndex = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIndex = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeIndex = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                var found: String? = null
                while (cursor.moveToNext() && found == null) {
                    val name = cursor.getString(nameIndex).orEmpty()
                    val mime = cursor.getString(mimeIndex).orEmpty()
                    if (name == displayName && mime != DocumentsContract.Document.MIME_TYPE_DIR) {
                        found = cursor.getString(idIndex)
                    }
                }
                found
            }
            if (!existingId.isNullOrBlank()) {
                cachedScanResult = null
                cachedScanAtMillis = 0L
                return@runCatching DocumentsContract.buildDocumentUriUsingTree(treeUri, existingId).toString()
            }
            val extension = displayName.substringAfterLast('.', "").lowercase()
            val mimeType = MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension) ?: "video/*"
            val destination = DocumentsContract.createDocument(
                context.contentResolver,
                rootUri,
                mimeType,
                displayName,
            ) ?: return@runCatching null
            val copiedBytes = context.contentResolver.openOutputStream(destination, "w")?.use { output ->
                sourceFile.inputStream().use { input -> input.copyTo(output) }
            } ?: 0L
            if (copiedBytes <= 0L) {
                runCatching { DocumentsContract.deleteDocument(context.contentResolver, destination) }
                return@runCatching null
            }
            cachedScanResult = null
            cachedScanAtMillis = 0L
            destination.toString()
        }.getOrNull()
    }

    actual fun findSiblingSubtitles(videoUri: String, displayName: String): List<StreamSubtitle> {
        val context = appContext ?: return emptyList()
        val video = runCatching { Uri.parse(videoUri) }.getOrNull() ?: return emptyList()
        val documentId = runCatching { DocumentsContract.getDocumentId(video) }.getOrNull() ?: return emptyList()
        val parentId = documentId.substringBeforeLast('/', "")
        if (parentId.isBlank()) return emptyList()
        val baseName = displayName.substringBeforeLast('.', displayName).trim()
        if (baseName.isBlank()) return emptyList()
        val childrenUri = runCatching { DocumentsContract.buildChildDocumentsUriUsingTree(video, parentId) }.getOrNull() ?: return emptyList()
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
        )
        return runCatching {
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                buildList {
                    val idIndex = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                    val nameIndex = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    while (cursor.moveToNext()) {
                        val name = cursor.getString(nameIndex).orEmpty()
                        val subtitleStem = name.substringBeforeLast('.', name).trim()
                        val normalizedStem = subtitleStem.lowercase()
                        val normalizedBase = baseName.lowercase()
                        val isSiblingSubtitle = normalizedStem == normalizedBase ||
                            normalizedStem.startsWith("$normalizedBase.") ||
                            normalizedStem.startsWith("${normalizedBase}_") ||
                            normalizedStem.startsWith("$normalizedBase-")
                        if (isSiblingSubtitle &&
                            name.substringAfterLast('.', "").equals("srt", ignoreCase = true)
                        ) {
                            val suffix = subtitleStem.drop(baseName.length).trimStart('.', '_', '-')
                            val language = suffix
                                .takeIf { it.matches(Regex("[A-Za-z]{2,3}([_-][A-Za-z]{2,8})?")) }
                                ?.replace('_', '-')
                                ?: "und"
                            val id = cursor.getString(idIndex)
                            val subtitleUri = DocumentsContract.buildDocumentUriUsingTree(video, id).toString()
                            add(StreamSubtitle(url = subtitleUri, language = language, name = name))
                        }
                    }
                }
            }.orEmpty()
        }.getOrDefault(emptyList())
    }

    actual suspend fun scanSavedFolder(): LocalMediaScanResult? = withContext(Dispatchers.IO) {
        val context = appContext ?: return@withContext null
        val treeUri = savedTreeUri() ?: return@withContext null
        val now = System.currentTimeMillis()
        cachedScanResult?.takeIf { now - cachedScanAtMillis < scanCacheTtlMillis }?.let { return@withContext it }
        scanTree(context, treeUri)
    }

    suspend fun scanTree(context: Context, treeUri: Uri): LocalMediaScanResult? =
        withContext(Dispatchers.IO) {
            val rootId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
                ?: return@withContext null
            val rootUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootId)
            val rootName = queryDocumentName(context, rootUri) ?: "Local folder"
            val entries = mutableListOf<LocalMediaEntry>()
            val visited = mutableSetOf<String>()

            fun walk(parentId: String, depth: Int) {
                if (depth > 12 || entries.size >= 3000 || !visited.add(parentId)) return
                val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentId)
                val projection = arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_MIME_TYPE,
                    DocumentsContract.Document.COLUMN_SIZE,
                    DocumentsContract.Document.COLUMN_LAST_MODIFIED,
                )
                val children = runCatching {
                    context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                        buildList {
                            val idIndex = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                            val nameIndex = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                            val mimeIndex = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                            val sizeIndex = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                            val modifiedIndex = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                            while (cursor.moveToNext()) {
                                val id = cursor.getString(idIndex)
                                val name = cursor.getString(nameIndex).orEmpty()
                                val mime = cursor.getString(mimeIndex)
                                val size = if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) cursor.getLong(sizeIndex) else null
                                val modified = if (modifiedIndex >= 0 && !cursor.isNull(modifiedIndex)) cursor.getLong(modifiedIndex) else null
                                add(ChildDocument(id, name, mime, size, modified))
                            }
                        }
                    }.orEmpty()
                }.getOrDefault(emptyList())

                children.forEach { child ->
                    if (child.mimeType == DocumentsContract.Document.MIME_TYPE_DIR) {
                        walk(child.id, depth + 1)
                    } else if (isVideo(child.mimeType, child.name) && entries.size < 3000) {
                        val uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, child.id)
                        entries += LocalMediaEntry(
                            uri = uri.toString(),
                            displayName = child.name,
                            sizeBytes = child.sizeBytes,
                            modifiedAtMillis = child.modifiedAtMillis,
                            mimeType = child.mimeType,
                            hint = LocalMediaFilenameParser.parse(child.name),
                        )
                    }
                }
            }

            walk(rootId, 0)
            LocalMediaScanResult(rootName, entries.sortedBy { it.displayName.lowercase() }).also { result ->
                cachedScanResult = result
                cachedScanAtMillis = System.currentTimeMillis()
            }
        }

    private fun queryDocumentName(context: Context, uri: Uri): String? {
        val projection = arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
        return runCatching {
            context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
    }

    private fun isVideo(mimeType: String?, name: String): Boolean {
        if (mimeType?.startsWith("video/") == true) return true
        return name.substringAfterLast('.', "").lowercase() in setOf(
            "mp4", "mkv", "webm", "avi", "mov", "m4v", "ts", "m2ts", "mpg", "mpeg", "3gp", "wmv",
        )
    }

    private data class ChildDocument(
        val id: String,
        val name: String,
        val mimeType: String?,
        val sizeBytes: Long?,
        val modifiedAtMillis: Long?,
    )
}

@Composable
actual fun LocalMediaFolderPicker(
    pickerRequested: Boolean,
    onPickerRequestHandled: () -> Unit,
    onScanResult: (LocalMediaScanResult) -> Unit,
    onError: (String) -> Unit,
) {
    val context = LocalContext.current
    val callback = remember(onScanResult, onError) { onScanResult to onError }
    val scope = rememberCoroutineScope()
    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
                LocalMediaPlatform.rememberTreeUri(uri)
            }.onFailure { callback.second(it.message ?: "Folder access could not be saved") }
            scope.launch {
                val result = LocalMediaPlatform.scanTree(context, uri)
                if (result != null) callback.first(result)
                else callback.second("The selected folder could not be scanned")
            }
        }
    }
    LaunchedEffect(pickerRequested) {
        if (pickerRequested) {
            onPickerRequestHandled()
            launcher.launch(null)
        }
    }
}
