package com.nuvio.app.features.telegram

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.drinkless.tdlib.Client
import org.drinkless.tdlib.TdApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Android-only personal-account Telegram engine.
 *
 * API credentials are accepted at runtime and are never persisted. TDLib's local
 * database encryption key is generated once and protected by Android Keystore.
 */
object TelegramTdlibPlatform {
    private const val PREFS = "nuvio_telegram_secure"
    private const val DB_KEY = "tdlib_database_key"
    private const val KEY_ALIAS = "com.nuvio.app.telegram.database"
    private const val DATABASE_FOLDER = "telegram/database"
    private const val FILES_FOLDER = "telegram/files"

    private var appContext: Context? = null
    private var client: Client? = null
    private var apiId: Int = 0
    private var apiHash: String = ""

    private val mutableState = MutableStateFlow(TelegramAuthSnapshot())
    val state: StateFlow<TelegramAuthSnapshot> = mutableState.asStateFlow()

    fun initialize(context: Context) {
        appContext = context.applicationContext
    }

    @Synchronized
    fun connect(applicationId: Int, applicationHash: String) {
        val context = checkNotNull(appContext) { "Telegram platform is not initialized" }
        require(applicationId > 0) { "Enter a valid Telegram API ID" }
        require(applicationHash.isNotBlank()) { "Enter a valid Telegram API hash" }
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
                if (update is TdApi.UpdateAuthorizationState) {
                    handleAuthorizationState(update.authorizationState)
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

    private fun send(function: TdApi.Function<*>) {
        val active = client ?: error("Connect Telegram first")
        active.send(function) { result ->
            if (result is TdApi.Error) {
                mutableState.value = TelegramAuthSnapshot(
                    TelegramAuthStatus.ERROR,
                    result.message ?: "Telegram request failed",
                )
            }
        }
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
