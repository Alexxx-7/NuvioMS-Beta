package com.nuvio.app.features.telegram

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.drinkless.tdlib.Client
import org.drinkless.tdlib.TdApi
import com.nuvio.app.features.home.MetaPreview
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import com.nuvio.app.features.library.LocalMediaPlatform
import com.nuvio.app.features.library.LocalMediaFilenameParser

/**
 * Android-only personal-account Telegram engine.
 *
 * API credentials are accepted at runtime and are never persisted. TDLib's local
 * database encryption key is generated once and protected by Android Keystore.
 */
object TelegramTdlibPlatform {
    private const val PREFS = "nuvio_telegram_secure"
    private const val DB_KEY = "tdlib_database_key"
    private const val API_ID_KEY = "telegram_api_id_encrypted"
    private const val API_HASH_KEY = "telegram_api_hash_encrypted"
    private const val MATCHES_KEY = "telegram_tmdb_matches"
    private const val SELECTED_CHATS_KEY = "telegram_selected_personal_sources"
    private const val KEY_ALIAS = "com.nuvio.app.telegram.database"
    private const val DATABASE_FOLDER = "telegram/database"
    private const val FILES_FOLDER = "telegram/files"

    private var appContext: Context? = null
    private var client: Client? = null
    private var apiId: Int = 0
    private var apiHash: String = ""
    private var autoRestoreAttempted: Boolean = false

    private val mutableState = MutableStateFlow(TelegramAuthSnapshot())
    val state: StateFlow<TelegramAuthSnapshot> = mutableState.asStateFlow()

    private val mutableChats = MutableStateFlow<List<TelegramChatSummary>>(emptyList())
    val chats: StateFlow<List<TelegramChatSummary>> = mutableChats.asStateFlow()

    private val mutableSelectedChats = MutableStateFlow<Set<Long>>(emptySet())
    val selectedChats: StateFlow<Set<Long>> = mutableSelectedChats.asStateFlow()

    private val mutableVideos = MutableStateFlow<List<TelegramVideoEntry>>(emptyList())
    val videos: StateFlow<List<TelegramVideoEntry>> = mutableVideos.asStateFlow()

    private val mutableDownloads = MutableStateFlow<Map<Int, TelegramDownloadState>>(emptyMap())
    val downloads: StateFlow<Map<Int, TelegramDownloadState>> = mutableDownloads.asStateFlow()

    private val mutablePublicSearch = MutableStateFlow(TelegramPublicSearchState())
    val publicSearch: StateFlow<TelegramPublicSearchState> = mutablePublicSearch.asStateFlow()

    private val mutableMatches = MutableStateFlow<Map<Int, MetaPreview>>(emptyMap())
    val matches: StateFlow<Map<Int, MetaPreview>> = mutableMatches.asStateFlow()

    private var indexedChatId: Long? = null
    private var indexRequestGeneration: Int = 0
    private var publicSearchGeneration: Int = 0
    private val telegramImportScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val importingTelegramFiles = ConcurrentHashMap.newKeySet<Int>()
    private val importedTelegramFiles = ConcurrentHashMap.newKeySet<Int>()
    private val downloadVideoEntries = ConcurrentHashMap<Int, TelegramVideoEntry>()

    fun initialize(context: Context) {
        appContext = context.applicationContext
        loadMatches()
        loadSelectedChats()
        if (!autoRestoreAttempted) {
            autoRestoreAttempted = true
            restoreSavedConnection()
        }
    }

    private fun restoreSavedConnection() {
        val context = appContext ?: return
        val preferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val encryptedId = preferences.getString(API_ID_KEY, null) ?: return
        val encryptedHash = preferences.getString(API_HASH_KEY, null) ?: return
        runCatching {
            val savedId = decryptSecret(encryptedId).toInt()
            val savedHash = decryptSecret(encryptedHash)
            connect(savedId, savedHash, persistCredentials = false)
        }.onFailure {
            mutableState.value = TelegramAuthSnapshot(
                TelegramAuthStatus.ERROR,
                "Saved Telegram connection data could not be unlocked. Re-enter your API ID and API hash.",
            )
        }
    }

    fun hasSavedCredentials(): Boolean {
        val preferences = appContext?.getSharedPreferences(PREFS, Context.MODE_PRIVATE) ?: return false
        return !preferences.getString(API_ID_KEY, null).isNullOrBlank() &&
            !preferences.getString(API_HASH_KEY, null).isNullOrBlank()
    }

    fun clearSavedCredentials() {
        appContext?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)?.edit()
            ?.remove(API_ID_KEY)
            ?.remove(API_HASH_KEY)
            ?.apply()
    }

    /** Personal sources are independent from public Telegram search providers. */
    fun toggleSelectedChat(chatId: Long) {
        require(chatId != 0L) { "Invalid Telegram source" }
        mutableSelectedChats.value = mutableSelectedChats.value.toMutableSet().apply {
            if (!add(chatId)) remove(chatId)
        }
        persistSelectedChats()
    }

    fun isChatSelected(chatId: Long): Boolean = chatId in mutableSelectedChats.value

    private fun loadSelectedChats() {
        val context = appContext ?: return
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(SELECTED_CHATS_KEY, null) ?: return
        val restored = runCatching {
            val array = JSONArray(raw)
            buildSet {
                for (index in 0 until array.length()) {
                    val chatId = array.optLong(index)
                    if (chatId != 0L) add(chatId)
                }
            }
        }.getOrDefault(emptySet())
        mutableSelectedChats.value = restored
    }

    private fun persistSelectedChats() {
        val context = appContext ?: return
        val array = JSONArray()
        mutableSelectedChats.value.sorted().forEach { array.put(it) }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(SELECTED_CHATS_KEY, array.toString())
            .apply()
    }

    /** Stores the TMDB association locally; it never modifies the Telegram message. */
    fun saveMatch(fileId: Int, preview: MetaPreview) {
        require(fileId > 0)
        mutableMatches.value = mutableMatches.value + (fileId to preview)
        persistMatches()
    }

    /** Removes only NuvioMS metadata for this Telegram file. */
    fun clearMatch(fileId: Int) {
        mutableMatches.value = mutableMatches.value - fileId
        persistMatches()
    }

    private fun loadMatches() {
        val context = appContext ?: return
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(MATCHES_KEY, null)
            ?: return
        val restored = runCatching {
            val array = JSONArray(raw)
            buildMap {
                for (index in 0 until array.length()) {
                    val item = array.getJSONObject(index)
                    val fileId = item.optInt("fileId")
                    val id = item.optString("id")
                    val type = item.optString("type")
                    val name = item.optString("name")
                    if (fileId > 0 && id.isNotBlank() && type.isNotBlank() && name.isNotBlank()) {
                        put(fileId, MetaPreview(
                            id = id,
                            type = type,
                            name = name,
                            poster = item.optString("poster").takeIf(String::isNotBlank),
                            releaseInfo = item.optString("releaseInfo").takeIf(String::isNotBlank),
                            originalTitle = item.optString("originalTitle").takeIf(String::isNotBlank),
                            alternativeTitles = item.optJSONArray("alternativeTitles")?.let { aliases ->
                                buildList {
                                    for (index in 0 until aliases.length()) {
                                        aliases.optString(index).takeIf(String::isNotBlank)?.let(::add)
                                    }
                                }
                            }.orEmpty(),
                        ))
                    }
                }
            }
        }.getOrDefault(emptyMap())
        mutableMatches.value = restored
    }

    private fun persistMatches() {
        val context = appContext ?: return
        val array = JSONArray()
        mutableMatches.value.forEach { (fileId, preview) ->
            array.put(JSONObject().apply {
                put("fileId", fileId)
                put("id", preview.id)
                put("type", preview.type)
                put("name", preview.name)
                put("originalTitle", preview.originalTitle.orEmpty())
                put("alternativeTitles", JSONArray().apply {
                    preview.alternativeTitles.forEach { put(it) }
                })
                put("poster", preview.poster.orEmpty())
                put("releaseInfo", preview.releaseInfo.orEmpty())
            })
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(MATCHES_KEY, array.toString()).apply()
    }

    @Synchronized
    fun connect(applicationId: Int, applicationHash: String, persistCredentials: Boolean = true) {
        val context = checkNotNull(appContext) { "Telegram platform is not initialized" }
        require(applicationId > 0) { "Enter a valid Telegram API ID" }
        require(applicationHash.isNotBlank()) { "Enter a valid Telegram API hash" }
        if (persistCredentials) persistApiCredentials(applicationId, applicationHash.trim())
        disconnect()
        apiId = applicationId
        apiHash = applicationHash.trim()
        mutableState.value = TelegramAuthSnapshot(TelegramAuthStatus.CONNECTING)

        val database = context.filesDir.resolve(DATABASE_FOLDER)
        val files = context.filesDir.resolve(FILES_FOLDER)
        check(database.mkdirs() || database.isDirectory) { "Could not create Telegram database directory" }
        check(files.mkdirs() || files.isDirectory) { "Could not create Telegram files directory" }

        client = Client.create(
            { update ->
                when (update) {
                    is TdApi.UpdateAuthorizationState -> handleAuthorizationState(update.authorizationState)
                    is TdApi.UpdateNewChat -> upsertChat(update.chat)
                    is TdApi.UpdateNewMessage -> addVideoIfSupported(update.message)
                    is TdApi.UpdateFile -> updateDownload(update.file)
                }
            },
            null,
            null,
        )
    }

    fun submitPhoneNumber(phoneNumber: String) {
        require(phoneNumber.isNotBlank()) { "Enter your phone number" }
        send(TdApi.SetAuthenticationPhoneNumber(phoneNumber.trim(), null))
    }

    fun submitCode(code: String) {
        require(code.isNotBlank()) { "Enter the Telegram login code" }
        send(TdApi.CheckAuthenticationCode(code.trim()))
    }

    fun submitPassword(password: String) {
        require(password.isNotBlank()) { "Enter your Telegram two-step verification password" }
        send(TdApi.CheckAuthenticationPassword(password))
    }

    fun submitEmailAddress(email: String) {
        require(email.isNotBlank()) { "Enter your email address" }
        send(TdApi.SetAuthenticationEmailAddress(email.trim()))
    }

    fun submitEmailCode(code: String) {
        require(code.isNotBlank()) { "Enter the email verification code" }
        // The TDLib email-code flow requires an EmailAddressAuthenticationCode object.
        send(TdApi.CheckAuthenticationEmailCode(TdApi.EmailAddressAuthenticationCode(code.trim())))
    }

    /** Loads the user's main Telegram chat list without downloading media. */
    fun loadChats(limit: Int = 200) {
        require(limit in 1..1000) { "Chat limit must be between 1 and 1000" }
        send(TdApi.GetChats(null, limit)) { result ->
            if (result is TdApi.Chats) {
                result.chatIds.forEach { chatId -> send(TdApi.GetChat(chatId)) { chatResult ->
                    if (chatResult is TdApi.Chat) upsertChat(chatResult)
                } }
            }
        }
    }

    /** Indexes recent message metadata only; video bytes remain remote until requested. */
    fun indexChat(chatId: Long, limit: Int = 100) {
        require(limit in 1..100) { "Message limit must be between 1 and 100" }
        val generation = ++indexRequestGeneration
        indexedChatId = chatId
        mutableVideos.value = emptyList()
        send(TdApi.GetChatHistory(chatId, 0L, 0, limit, false)) { result ->
            if (result is TdApi.Messages && generation == indexRequestGeneration && indexedChatId == chatId) {
                result.messages.reversed().forEach(::addVideoIfSupported)
            }
        }
    }

    /** Indexes the user's explicitly selected personal sources into one Telegram shelf. */
    fun indexSelectedChats(limitPerChat: Int = 100) {
        require(limitPerChat in 1..100) { "Message limit must be between 1 and 100" }
        val sourceIds = mutableSelectedChats.value.toList()
        require(sourceIds.isNotEmpty()) { "Select at least one Telegram source first" }
        val generation = ++indexRequestGeneration
        indexedChatId = null
        mutableVideos.value = emptyList()
        sourceIds.forEach { chatId ->
            send(TdApi.GetChatHistory(chatId, 0L, 0, limitPerChat, false)) { result ->
                if (result is TdApi.Messages && generation == indexRequestGeneration && indexedChatId == null) {
                    result.messages.reversed().forEach(::addVideoIfSupported)
                }
            }
        }
    }

    /**
     * Searches Telegram's native public-post index across public channels, not only
     * the chats selected in the personal shelf. starCount is deliberately fixed at
     * zero: NuvioMS never spends Telegram Stars on a search.
     */
    fun searchPublicPosts(query: String, offset: String = "", limit: Int = 50) {
        val normalized = query.trim()
        require(normalized.isNotBlank()) { "Enter a title to search" }
        require(limit in 1..100) { "Search limit must be between 1 and 100" }
        val active = client ?: error("Connect your Telegram account first")
        val generation = ++publicSearchGeneration
        val previousState = mutablePublicSearch.value
        mutablePublicSearch.value = if (offset.isBlank()) {
            TelegramPublicSearchState(query = normalized, isLoading = true)
        } else {
            previousState.copy(query = normalized, isLoading = true, errorMessage = null)
        }
        active.send(TdApi.SearchPublicPosts(normalized, offset, limit, 0L)) { result ->
            if (generation != publicSearchGeneration) return@send
            when (result) {
                is TdApi.FoundPublicPosts -> {
                    val entries = result.messages.mapNotNull { message ->
                        val video = videoEntry(message) ?: return@mapNotNull null
                        TelegramPublicSearchResult(
                            video = video,
                            sourceTitle = mutableChats.value.firstOrNull { it.id == video.chatId }?.title
                                ?: "Public Telegram channel",
                            messageDate = message.date,
                        )
                    }.distinctBy { it.video.chatId to it.video.messageId }
                    mutablePublicSearch.value = TelegramPublicSearchState(
                        query = normalized,
                        results = if (offset.isBlank()) entries else {
                            (mutablePublicSearch.value.results + entries)
                                .distinctBy { it.video.chatId to it.video.messageId }
                        },
                        nextOffset = result.nextOffset.takeIf(String::isNotBlank),
                        isLoading = false,
                        freeSearchLimitReached = result.areLimitsExceeded,
                    )
                    entries.map { it.video.chatId }.distinct().forEach { chatId ->
                        active.send(TdApi.GetChat(chatId)) { chatResult ->
                            if (chatResult is TdApi.Chat) {
                                upsertChat(chatResult)
                                val title = chatResult.title.orEmpty().ifBlank { "Public Telegram channel" }
                                mutablePublicSearch.value = mutablePublicSearch.value.copy(
                                    results = mutablePublicSearch.value.results.map { item ->
                                        if (item.video.chatId == chatId) item.copy(sourceTitle = title) else item
                                    },
                                )
                            }
                        }
                    }
                }
                is TdApi.Error -> mutablePublicSearch.value = mutablePublicSearch.value.copy(
                    isLoading = false,
                    errorMessage = result.message ?: "Telegram public search failed",
                )
                else -> mutablePublicSearch.value = mutablePublicSearch.value.copy(
                    isLoading = false,
                    errorMessage = "Telegram returned an unsupported search response",
                )
            }
        }
    }

    fun clearPublicSearch() {
        publicSearchGeneration++
        mutablePublicSearch.value = TelegramPublicSearchState()
    }

    /** Starts an explicit user-requested download; it never deletes the source Telegram message. */
    fun downloadVideo(fileId: Int) {
        require(fileId > 0) { "Invalid Telegram file" }
        findVideoEntry(fileId)?.let { downloadVideoEntries[fileId] = it }
        mutableDownloads.value = mutableDownloads.value + (fileId to TelegramDownloadState.STARTING)
        send(TdApi.DownloadFile(fileId, 32, 0L, 0L, false)) { result ->
            if (result is TdApi.File) updateDownload(result)
        }
    }

    /**
     * Starts or reuses a TDLib download and returns a loopback URL that ExoPlayer
     * can read progressively as TDLib writes the local file.
     */
    fun streamVideo(fileId: Int): String {
        require(streamSnapshot(fileId) != null) { "Telegram video is no longer indexed" }
        val current = downloads.value[fileId]
        if (current != TelegramDownloadState.DOWNLOADING &&
            current != TelegramDownloadState.STARTING &&
            current != TelegramDownloadState.COMPLETE
        ) {
            downloadVideo(fileId)
        }
        return TelegramLocalStreamServer.urlFor(fileId)
    }

    fun cancelVideoDownload(fileId: Int) {
        send(TdApi.CancelDownloadFile(fileId, false)) { result ->
            if (result is TdApi.Ok) {
                mutableDownloads.value = mutableDownloads.value - fileId
            }
        }
    }

    private fun upsertChat(chat: TdApi.Chat) {
        val item = TelegramChatSummary(chat.id, chat.title.orEmpty())
        mutableChats.value = (mutableChats.value.filterNot { it.id == item.id } + item)
            .sortedBy { it.title.lowercase() }
    }

    private fun preferredImportFileName(video: TelegramVideoEntry): String {
        val filenameHint = LocalMediaFilenameParser.parse(video.fileName)
        val filenameTitle = filenameHint?.title?.trim().orEmpty()
        val genericFilename = filenameHint == null ||
            filenameTitle.isBlank() ||
            filenameTitle.all(Char::isDigit) ||
            Regex("""(?i)^(video|file|movie|document|telegram video|media|clip|download)(?:\s+\d+)?$""")
                .matches(filenameTitle)
        if (!genericFilename) return video.fileName
        val matched = mutableMatches.value[video.fileId] ?: return video.fileName
        val hint = LocalMediaFilenameParser.parse(video.caption)
        val extension = video.fileName.substringAfterLast('.', "")
            .takeIf { it.length in 2..5 && it.all(Char::isLetterOrDigit) }
            ?: return video.fileName
        val base = when {
            matched.type.equals("series", true) && hint != null && hint.isEpisode -> {
                "${matched.name} S${hint.season!!.toString().padStart(2, '0')}E${hint.episode!!.toString().padStart(2, '0')}"
            }
            matched.type.equals("movie", true) -> {
                "${matched.name} ${matched.releaseInfo?.take(4).orEmpty()}".trim()
            }
            else -> return video.fileName
        }
        val quality = Regex("""(?i)(2160p|1080p|720p|480p|4k)""")
            .find(video.fileName)?.value
        val safeBase = (base + quality?.let { " $it" }.orEmpty())
            .replace(Regex("""[\\/:*?"<>|]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
        return "$safeBase.$extension"
    }

    private fun videoEntry(message: TdApi.Message): TelegramVideoEntry? {
        val media = when (val content = message.content) {
            is TdApi.MessageVideo -> content.video?.let { video ->
                Triple(video.video.id, video.fileName, video.duration)
            }
            is TdApi.MessageDocument -> content.document?.takeIf {
                it.mimeType.startsWith("video/", ignoreCase = true) ||
                    it.fileName.substringAfterLast('.', "").lowercase() in setOf("mp4", "mkv", "mov", "avi", "webm", "m4v")
            }?.let { Triple(it.document.id, it.fileName, 0) }
            else -> null
        } ?: return null
        val caption = when (val content = message.content) {
            is TdApi.MessageVideo -> content.caption.text
            is TdApi.MessageDocument -> content.caption.text
            else -> ""
        }
        val totalBytes = when (val content = message.content) {
            is TdApi.MessageVideo -> content.video?.video?.size ?: 0L
            is TdApi.MessageDocument -> content.document?.document?.size ?: 0L
            else -> 0L
        }
        return TelegramVideoEntry(
            chatId = message.chatId,
            messageId = message.id,
            fileId = media.first,
            fileName = media.second.ifBlank { "Telegram video" },
            durationSeconds = media.third,
            caption = caption,
            totalBytes = totalBytes,
        )
    }

    private fun addVideoIfSupported(message: TdApi.Message) {
        val entry = videoEntry(message) ?: return
        mutableVideos.value = (mutableVideos.value.filterNot {
            it.chatId == entry.chatId && it.messageId == entry.messageId
        } + entry).sortedByDescending { it.messageId }
    }

    private fun findVideoEntry(fileId: Int): TelegramVideoEntry? =
        mutableVideos.value.firstOrNull { it.fileId == fileId }
            ?: mutablePublicSearch.value.results.firstOrNull { it.video.fileId == fileId }?.video
            ?: downloadVideoEntries[fileId]

    private fun publishVideoUpdate(video: TelegramVideoEntry) {
        downloadVideoEntries[video.fileId] = video
        mutableVideos.value = mutableVideos.value.map {
            if (it.fileId == video.fileId) video else it
        }
        mutablePublicSearch.value = mutablePublicSearch.value.copy(
            results = mutablePublicSearch.value.results.map { item ->
                if (item.video.fileId == video.fileId) item.copy(video = video) else item
            },
        )
    }

    /** Re-attempts imports after the user chooses or changes the shared Your Media folder. */
    fun importCompletedDownloadsToYourMedia() {
        val candidates = buildList {
            addAll(mutableVideos.value)
            addAll(mutablePublicSearch.value.results.map { it.video })
            addAll(downloadVideoEntries.values)
        }.distinctBy { it.fileId }

        candidates.forEach { video ->
            val fileId = video.fileId
            val localPath = video.localPath?.takeIf(String::isNotBlank) ?: return@forEach
            if (mutableDownloads.value[fileId] != TelegramDownloadState.COMPLETE) return@forEach
            if (!importingTelegramFiles.add(fileId)) return@forEach
            telegramImportScope.launch {
                val importedUri = runCatching {
                    LocalMediaPlatform.copyCompletedDownloadToYourMedia(
                        File(localPath),
                        preferredImportFileName(video),
                    )
                }.getOrNull()
                if (!importedUri.isNullOrBlank()) {
                    importedTelegramFiles.add(fileId)
                    publishVideoUpdate(video.copy(importedUri = importedUri))
                }
                importingTelegramFiles.remove(fileId)
            }
        }
    }

    private fun updateDownload(file: TdApi.File) {
        val localPath = file.local?.path.orEmpty()
        val status = when {
            file.local?.isDownloadingCompleted == true -> TelegramDownloadState.COMPLETE
            file.local?.isDownloadingActive == true -> TelegramDownloadState.DOWNLOADING
            else -> TelegramDownloadState.STARTING
        }
        mutableDownloads.value = mutableDownloads.value + (file.id to status)
        val video = findVideoEntry(file.id)
        val updatedVideo = video?.copy(
            localPath = localPath.takeIf(String::isNotBlank) ?: video.localPath,
            downloadedBytes = file.local?.downloadedSize ?: 0L,
            downloadedPrefixBytes = file.local?.downloadedPrefixSize ?: 0L,
            totalBytes = file.size,
        )
        if (updatedVideo != null) publishVideoUpdate(updatedVideo)

        val completedPath = updatedVideo?.localPath?.takeIf(String::isNotBlank)
        if (
            status == TelegramDownloadState.COMPLETE &&
            updatedVideo != null &&
            completedPath != null &&
            file.id !in importedTelegramFiles &&
            importingTelegramFiles.add(file.id)
        ) {
            telegramImportScope.launch {
                val importedUri = runCatching {
                    LocalMediaPlatform.copyCompletedDownloadToYourMedia(
                        File(completedPath),
                        preferredImportFileName(updatedVideo),
                    )
                }.getOrNull()
                if (!importedUri.isNullOrBlank()) {
                    importedTelegramFiles.add(file.id)
                    publishVideoUpdate(updatedVideo.copy(importedUri = importedUri))
                }
                importingTelegramFiles.remove(file.id)
            }
        }
        TelegramLocalStreamServer.notifyFileChanged()
    }

    /** Snapshot used by the loopback HTTP bridge; null means the item is no longer indexed. */
    fun streamSnapshot(fileId: Int): TelegramVideoEntry? = findVideoEntry(fileId)

    @Synchronized
    fun logOut() {
        send(TdApi.LogOut())
    }

    @Synchronized
    fun disconnect() {
        val active = client
        client = null
        if (active != null) {
            runCatching { active.send(TdApi.Close(), null) }
        }
        apiId = 0
        apiHash = ""
        mutableState.value = TelegramAuthSnapshot(TelegramAuthStatus.DISCONNECTED)
    }

    private fun handleAuthorizationState(authorizationState: TdApi.AuthorizationState) {
        when (authorizationState) {
            is TdApi.AuthorizationStateWaitTdlibParameters -> {
                val context = appContext ?: return
                val database = context.filesDir.resolve(DATABASE_FOLDER)
                val files = context.filesDir.resolve(FILES_FOLDER)
                val parameters = TdApi.SetTdlibParameters(
                    false,
                    database.absolutePath,
                    files.absolutePath,
                    getOrCreateDatabaseKey(context),
                    true,
                    true,
                    true,
                    false,
                    apiId,
                    apiHash,
                    java.util.Locale.getDefault().toLanguageTag(),
                    Build.MODEL ?: "Android device",
                    Build.VERSION.RELEASE ?: "Android",
                    "NuvioMS",
                )
                mutableState.value = TelegramAuthSnapshot(TelegramAuthStatus.CONNECTING, "Configuring secure Telegram storage")
                send(parameters)
            }
            is TdApi.AuthorizationStateWaitPhoneNumber ->
                mutableState.value = TelegramAuthSnapshot(TelegramAuthStatus.WAITING_FOR_PHONE)
            is TdApi.AuthorizationStateWaitCode ->
                mutableState.value = TelegramAuthSnapshot(
                    TelegramAuthStatus.WAITING_FOR_CODE,
                    authorizationState.codeInfo.type.toString(),
                )
            is TdApi.AuthorizationStateWaitPassword ->
                mutableState.value = TelegramAuthSnapshot(
                    TelegramAuthStatus.WAITING_FOR_PASSWORD,
                    authorizationState.passwordHint,
                )
            is TdApi.AuthorizationStateWaitEmailAddress ->
                mutableState.value = TelegramAuthSnapshot(TelegramAuthStatus.WAITING_FOR_EMAIL)
            is TdApi.AuthorizationStateWaitEmailCode ->
                mutableState.value = TelegramAuthSnapshot(TelegramAuthStatus.WAITING_FOR_EMAIL_CODE)
            is TdApi.AuthorizationStateReady ->
                mutableState.value = TelegramAuthSnapshot(TelegramAuthStatus.AUTHORIZED)
            is TdApi.AuthorizationStateLoggingOut ->
                mutableState.value = TelegramAuthSnapshot(TelegramAuthStatus.DISCONNECTED, "Signing out")
            is TdApi.AuthorizationStateClosing ->
                mutableState.value = TelegramAuthSnapshot(TelegramAuthStatus.CONNECTING, "Closing Telegram session")
            is TdApi.AuthorizationStateClosed ->
                mutableState.value = TelegramAuthSnapshot(TelegramAuthStatus.DISCONNECTED)
            else ->
                mutableState.value = TelegramAuthSnapshot(
                    TelegramAuthStatus.ACTION_REQUIRED,
                    authorizationState.javaClass.simpleName,
                )
        }
    }

    private fun send(function: TdApi.Function<*>, onResult: (TdApi.Object) -> Unit = {}) {
        val active = client ?: error("Connect Telegram first")
        active.send(function) { result ->
            if (result is TdApi.Error) {
                mutableState.value = TelegramAuthSnapshot(
                    TelegramAuthStatus.ERROR,
                    result.message ?: "Telegram request failed",
                )
            } else {
                onResult(result)
            }
        }
    }

    private fun persistApiCredentials(applicationId: Int, applicationHash: String) {
        val preferences = checkNotNull(appContext).getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        preferences.edit()
            .putString(API_ID_KEY, encryptSecret(applicationId.toString()))
            .putString(API_HASH_KEY, encryptSecret(applicationHash))
            .apply()
    }

    private fun encryptSecret(value: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, keystoreKey())
        val packed = cipher.iv + cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(packed, Base64.NO_WRAP)
    }

    private fun decryptSecret(value: String): String {
        val packed = Base64.decode(value, Base64.NO_WRAP)
        require(packed.size > 12) { "Saved Telegram credential is invalid" }
        val iv = packed.copyOfRange(0, 12)
        val ciphertext = packed.copyOfRange(12, packed.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, keystoreKey(), GCMParameterSpec(128, iv))
        return cipher.doFinal(ciphertext).toString(Charsets.UTF_8)
    }

    private fun getOrCreateDatabaseKey(context: Context): ByteArray {
        val preferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val stored = preferences.getString(DB_KEY, null)
        if (!stored.isNullOrBlank()) {
            val packed = Base64.decode(stored, Base64.NO_WRAP)
            require(packed.size > 12) { "Telegram database key is invalid" }
            val iv = packed.copyOfRange(0, 12)
            val ciphertext = packed.copyOfRange(12, packed.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, keystoreKey(), GCMParameterSpec(128, iv))
            return cipher.doFinal(ciphertext)
        }

        val rawKey = ByteArray(32).also(SecureRandom()::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, keystoreKey())
        val packed = cipher.iv + cipher.doFinal(rawKey)
        preferences.edit().putString(DB_KEY, Base64.encodeToString(packed, Base64.NO_WRAP)).apply()
        return rawKey
    }

    private fun keystoreKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build(),
        )
        return generator.generateKey()
    }
}

enum class TelegramAuthStatus {
    DISCONNECTED,
    CONNECTING,
    WAITING_FOR_PHONE,
    WAITING_FOR_CODE,
    WAITING_FOR_PASSWORD,
    WAITING_FOR_EMAIL,
    WAITING_FOR_EMAIL_CODE,
    AUTHORIZED,
    ACTION_REQUIRED,
    ERROR,
}

data class TelegramAuthSnapshot(
    val status: TelegramAuthStatus = TelegramAuthStatus.DISCONNECTED,
    val detail: String = "",
)


data class TelegramChatSummary(
    val id: Long,
    val title: String,
)

data class TelegramVideoEntry(
    val chatId: Long,
    val messageId: Long,
    val fileId: Int,
    val fileName: String,
    val durationSeconds: Int,
    val caption: String,
    val localPath: String? = null,
    val downloadedBytes: Long = 0L,
    val downloadedPrefixBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val importedUri: String? = null,
)

data class TelegramPublicSearchResult(
    val video: TelegramVideoEntry,
    val sourceTitle: String,
    val messageDate: Int,
)

data class TelegramPublicSearchState(
    val query: String = "",
    val results: List<TelegramPublicSearchResult> = emptyList(),
    val nextOffset: String? = null,
    val isLoading: Boolean = false,
    val freeSearchLimitReached: Boolean = false,
    val errorMessage: String? = null,
)

enum class TelegramDownloadState {
    STARTING,
    DOWNLOADING,
    COMPLETE,
}
