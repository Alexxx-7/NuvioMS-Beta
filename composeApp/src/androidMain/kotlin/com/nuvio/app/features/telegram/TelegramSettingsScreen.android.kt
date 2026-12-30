package com.nuvio.app.features.telegram

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.rememberCoroutineScope
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.library.LocalMediaFilenameParser
import com.nuvio.app.features.library.LibraryRepository
import com.nuvio.app.features.library.toLibraryItem
import com.nuvio.app.features.tmdb.TmdbMetadataService
import kotlinx.coroutines.launch

@Composable
actual fun TelegramSettingsScreen(
    onPlayVideo: (sourceUrl: String, title: String, metaId: String, metaType: String, poster: String?) -> Unit,
) {
    val auth by TelegramTdlibPlatform.state.collectAsStateWithLifecycle()
    val chats by TelegramTdlibPlatform.chats.collectAsStateWithLifecycle()
    val selectedChats by TelegramTdlibPlatform.selectedChats.collectAsStateWithLifecycle()
    val videos by TelegramTdlibPlatform.videos.collectAsStateWithLifecycle()
    val downloads by TelegramTdlibPlatform.downloads.collectAsStateWithLifecycle()

    var apiId by rememberSaveable { mutableStateOf("") }
    var apiHash by rememberSaveable { mutableStateOf("") }
    var phone by rememberSaveable { mutableStateOf("") }
    var code by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var emailCode by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var selectedChat by rememberSaveable { mutableStateOf<Long?>(null) }
    var matchCandidates by remember { mutableStateOf<Map<Int, List<MetaPreview>>>(emptyMap()) }
    val matchedItems by TelegramTdlibPlatform.matches.collectAsStateWithLifecycle()
    var matchingFileId by remember { mutableStateOf<Int?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(auth.status) {
        if (auth.status == TelegramAuthStatus.AUTHORIZED) TelegramTdlibPlatform.loadChats()
    }

    LazyColumn(
        modifier = Modifier.fillMaxWidth().heightIn(max = 720.dp).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text("Telegram personal account", style = MaterialTheme.typography.titleLarge)
            Text(
                "Connect your own Telegram account. API ID and API hash are encrypted with Android Keystore on this device; Telegram verification codes and two-step passwords are never stored.",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        if (auth.status == TelegramAuthStatus.ERROR && auth.detail.isNotBlank()) {
            item {
                Text(
                    "Telegram error: ${auth.detail}",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        if (auth.status == TelegramAuthStatus.DISCONNECTED || auth.status == TelegramAuthStatus.ERROR) {
            item {
                OutlinedTextField(
                    value = apiId, onValueChange = { apiId = it.filter(Char::isDigit) },
                    label = { Text("API ID") }, modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = apiHash, onValueChange = { apiHash = it },
                    label = { Text("API hash") }, modifier = Modifier.fillMaxWidth(),
                    visualTransformation = PasswordVisualTransformation(),
                )
                Button(onClick = {
                    error = null
                    runCatching { TelegramTdlibPlatform.connect(apiId.toInt(), apiHash) }
                        .onFailure { error = it.message ?: "Could not connect" }
                }, enabled = apiId.isNotBlank() && apiHash.isNotBlank()) { Text("Connect and save securely") }
                if (TelegramTdlibPlatform.hasSavedCredentials()) {
                    Button(onClick = {
                        TelegramTdlibPlatform.clearSavedCredentials()
                        apiId = ""
                        apiHash = ""
                    }) { Text("Clear saved API credentials") }
                }
            }
        }
        when (auth.status) {
            TelegramAuthStatus.CONNECTING -> item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CircularProgressIndicator()
                    Text(auth.detail.ifBlank { "Connecting to Telegram…" })
                }
            }
            TelegramAuthStatus.WAITING_FOR_PHONE -> item {
                OutlinedTextField(phone, { phone = it }, label = { Text("Phone number") }, modifier = Modifier.fillMaxWidth())
                Button(onClick = { runCatching { TelegramTdlibPlatform.submitPhoneNumber(phone) }.onFailure { error = it.message } }) { Text("Continue") }
            }
            TelegramAuthStatus.WAITING_FOR_CODE -> item {
                Text("Enter the login code sent by Telegram.")
                OutlinedTextField(code, { code = it }, label = { Text("Login code") }, modifier = Modifier.fillMaxWidth())
                Button(onClick = { runCatching { TelegramTdlibPlatform.submitCode(code) }.onFailure { error = it.message } }) { Text("Verify code") }
            }
            TelegramAuthStatus.WAITING_FOR_PASSWORD -> item {
                Text("Two-step verification is enabled.")
                OutlinedTextField(password, { password = it }, label = { Text("Telegram password") }, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
                Button(onClick = { runCatching { TelegramTdlibPlatform.submitPassword(password) }.onFailure { error = it.message } }) { Text("Verify password") }
            }
            TelegramAuthStatus.WAITING_FOR_EMAIL -> item {
                OutlinedTextField(email, { email = it }, label = { Text("Email address") }, modifier = Modifier.fillMaxWidth())
                Button(onClick = { runCatching { TelegramTdlibPlatform.submitEmailAddress(email) }.onFailure { error = it.message } }) { Text("Continue") }
            }
            TelegramAuthStatus.WAITING_FOR_EMAIL_CODE -> item {
                OutlinedTextField(emailCode, { emailCode = it }, label = { Text("Email verification code") }, modifier = Modifier.fillMaxWidth())
                Button(onClick = { runCatching { TelegramTdlibPlatform.submitEmailCode(emailCode) }.onFailure { error = it.message } }) { Text("Verify email") }
            }
            TelegramAuthStatus.AUTHORIZED -> {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Connected", color = MaterialTheme.colorScheme.primary)
                        Button(onClick = { TelegramTdlibPlatform.loadChats() }) { Text("Refresh chats") }
                        Button(onClick = { TelegramTdlibPlatform.logOut() }) { Text("Log out") }
                    }
                    Text("Select the personal channels or chats you want in your Telegram shelf. This selection is separate from public Telegram search.")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Selected sources: ${selectedChats.size}", style = MaterialTheme.typography.bodySmall)
                        Button(
                            onClick = {
                                runCatching {
                                    TelegramTdlibPlatform.indexSelectedChats()
                                    selectedChat = null
                                }.onFailure { error = it.message ?: "Could not scan selected sources" }
                            },
                            enabled = selectedChats.isNotEmpty(),
                        ) { Text("Scan selected sources") }
                    }
                }
                items(chats, key = { it.id }) { chat ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(chat.title, style = MaterialTheme.typography.titleMedium)
                            Text(
                                if (chat.id in selectedChats) "Personal source selected" else "Personal source not selected",
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { TelegramTdlibPlatform.toggleSelectedChat(chat.id) }) {
                                    Text(if (chat.id in selectedChats) "Remove source" else "Select source")
                                }
                                Button(onClick = {
                                    selectedChat = chat.id
                                    TelegramTdlibPlatform.indexChat(chat.id)
                                }) {
                                    Text(if (selectedChat == chat.id) "Rescan source" else "Scan recent videos")
                                }
                            }
                        }
                    }
                }
                if (selectedChat != null || selectedChats.isNotEmpty()) {
                    item { Text("Telegram shelf", style = MaterialTheme.typography.titleLarge) }
                    item {
                        Text("Telegram shelf · ${videos.size} videos", style = MaterialTheme.typography.titleMedium)
                        Text("Unmatched Queue · ${videos.count { matchedItems[it.fileId] == null }}", style = MaterialTheme.typography.titleMedium)
                        Text("TMDB matches are saved on this device. Scanning selected personal sources reads recent message metadata only; files are downloaded only when requested.", style = MaterialTheme.typography.bodySmall)
                    }
                    items(videos, key = { "${it.chatId}:${it.messageId}" }) { video ->
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(video.fileName, style = MaterialTheme.typography.titleMedium)
                                if (video.caption.isNotBlank()) Text(video.caption, style = MaterialTheme.typography.bodySmall)
                                val matched = matchedItems[video.fileId]
                                if (matched != null) {
                                    Text("Matched: ${matched.name} · ${matched.releaseInfo.orEmpty()}", color = MaterialTheme.colorScheme.primary)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(onClick = { TelegramTdlibPlatform.clearMatch(video.fileId) }) { Text("Clear match") }
                                        Button(onClick = {
                                            LibraryRepository.remove(matched.id)
                                            TelegramTdlibPlatform.clearMatch(video.fileId)
                                        }) { Text("Remove from Nuvio library") }
                                    }
                                } else {
                                    val hint = LocalMediaFilenameParser.parse(video.fileName)
                                    Button(onClick = {
                                        if (hint == null) {
                                            error = "Could not identify a title from this filename."
                                        } else {
                                            matchingFileId = video.fileId
                                            scope.launch {
                                                val results = runCatching {
                                                    TmdbMetadataService.searchLocalMedia(hint.title, hint.year, hint.isEpisode)
                                                }.getOrElse {
                                                    error = it.message ?: "TMDB search failed"
                                                    emptyList()
                                                }
                                                matchCandidates = matchCandidates + (video.fileId to results)
                                                matchingFileId = null
                                                if (results.isEmpty()) error = "No TMDB results. Check that TMDB is enabled in Settings."
                                            }
                                        }
                                    }, enabled = matchingFileId != video.fileId) {
                                        Text(if (matchingFileId == video.fileId) "Searching TMDB…" else "Find TMDB match")
                                    }
                                    val rankedCandidates = hint?.let {
                                        val candidates = matchCandidates[video.fileId].orEmpty()
                                        val aliasesById = candidates.associate { candidate ->
                                            candidate.id to (
                                                listOfNotNull(candidate.originalTitle) + candidate.alternativeTitles
                                            )
                                        }
                                        TelegramMediaMatchScorer.rank(it, candidates, aliasesById)
                                    }.orEmpty()
                                    rankedCandidates.take(5).forEach { ranked ->
                                        val candidate = ranked.preview
                                        Button(onClick = {
                                            scope.launch {
                                                runCatching {
                                                    LibraryRepository.ensureLoaded()
                                                    val libraryItem = candidate.toLibraryItem(System.currentTimeMillis())
                                                    val alreadySaved = LibraryRepository.uiState.value.items.any {
                                                        it.id == libraryItem.id && it.type == libraryItem.type
                                                    }
                                                    if (!alreadySaved) LibraryRepository.toggleSaved(libraryItem)
                                                    TelegramTdlibPlatform.saveMatch(video.fileId, candidate)
                                                }.onFailure { error = it.message ?: "Could not save this TMDB match" }
                                            }
                                        }) {
                                            Text("${candidate.name} ${candidate.releaseInfo.orEmpty()} · Add to NuvioMS")
                                        }
                                    }
                                }
                                val state = downloads[video.fileId]
                                if (matched != null && state != TelegramDownloadState.COMPLETE) {
                                    Button(onClick = {
                                        runCatching {
                                            val streamUrl = TelegramTdlibPlatform.streamVideo(video.fileId)
                                            onPlayVideo(
                                                streamUrl,
                                                matched.name,
                                                matched.id,
                                                matched.type,
                                                matched.poster,
                                            )
                                        }.onFailure {
                                            error = it.message ?: "Could not start Telegram streaming"
                                        }
                                    }) {
                                        Text("Stream in NuvioMS · download while playing")
                                    }
                                }
                                if (state == TelegramDownloadState.COMPLETE && !video.localPath.isNullOrBlank()) {
                                    Button(onClick = {
                                        if (matched == null) {
                                            error = "Match this Telegram video with TMDB before playing it in NuvioMS."
                                        } else {
                                            val localFile = java.io.File(video.localPath)
                                            if (localFile.isFile && localFile.length() > 0L) {
                                                onPlayVideo(
                                                    android.net.Uri.fromFile(localFile).toString(),
                                                    matched.name,
                                                    matched.id,
                                                    matched.type,
                                                    matched.poster,
                                                )
                                            } else {
                                                error = "The downloaded Telegram file is not available on this device."
                                            }
                                        }
                                    }, enabled = matched != null) {
                                        Text("Play in NuvioMS")
                                    }
                                }
                                val totalMb = video.totalBytes / (1024.0 * 1024.0)
                                val downloadedMb = video.downloadedBytes / (1024.0 * 1024.0)
                                Text(
                                    when (state) {
                                        TelegramDownloadState.COMPLETE -> "Downloaded · ${"%.1f".format(downloadedMb)} MB"
                                        TelegramDownloadState.DOWNLOADING -> "Downloading · ${"%.1f".format(downloadedMb)} / ${"%.1f".format(totalMb)} MB"
                                        TelegramDownloadState.STARTING -> "Preparing download…"
                                        null -> "Available in Telegram"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                )
                                if (state != TelegramDownloadState.COMPLETE) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(onClick = { TelegramTdlibPlatform.downloadVideo(video.fileId) }) { Text(if (state == TelegramDownloadState.DOWNLOADING) "Resume download" else "Download") }
                                        if (state == TelegramDownloadState.DOWNLOADING || state == TelegramDownloadState.STARTING) {
                                            Button(onClick = { TelegramTdlibPlatform.cancelVideoDownload(video.fileId) }) { Text("Cancel") }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (videos.isEmpty()) item { Text("No videos found in the recent messages of the selected sources.") }
                }
            }
            TelegramAuthStatus.ACTION_REQUIRED -> item { Text("Telegram requires another authorization step: ${auth.detail}") }
            TelegramAuthStatus.ERROR -> item { Text(auth.detail, color = MaterialTheme.colorScheme.error) }
            else -> Unit
        }
        if (!error.isNullOrBlank()) item { Text(error!!, color = MaterialTheme.colorScheme.error) }
        item {
            Spacer(Modifier.height(20.dp))
            Text(
                "Privacy: NuvioMS only reads chat metadata during indexing. Downloads start only when you tap Download. Removing an item from NuvioMS does not delete the Telegram message.",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}
