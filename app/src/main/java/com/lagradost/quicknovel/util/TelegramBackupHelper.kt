package com.lagradost.quicknovel.util

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * User-configured Telegram Bot backup helper.
 * Credentials are stored strictly in private device preferences and NEVER hardcoded or included
 * in shareable app backups. Every error message redacts the bot token.
 */
object TelegramBackupHelper {
    const val PREFS_NAME = "novel_intent_telegram_private"
    private const val KEY_BOT_TOKEN = "tg_bot_token"
    private const val KEY_CHAT_ID = "tg_chat_id"
    private const val KEY_LAST_BACKUP_MS = "tg_last_backup_ms"
    private const val MAX_TELEGRAM_FILE_BYTES = 49L * 1024L * 1024L

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .writeTimeout(120, TimeUnit.SECONDS)
            .build()
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getBotToken(context: Context): String = prefs(context).getString(KEY_BOT_TOKEN, "").orEmpty().trim()
    fun getChatId(context: Context): String = prefs(context).getString(KEY_CHAT_ID, "").orEmpty().trim()
    fun getLastBackupMs(context: Context): Long = prefs(context).getLong(KEY_LAST_BACKUP_MS, 0L)

    fun saveCredentials(context: Context, botToken: String, chatId: String) {
        prefs(context).edit()
            .putString(KEY_BOT_TOKEN, botToken.trim())
            .putString(KEY_CHAT_ID, chatId.trim())
            .apply()
    }

    fun clearCredentials(context: Context) {
        prefs(context).edit()
            .remove(KEY_BOT_TOKEN)
            .remove(KEY_CHAT_ID)
            .apply()
    }

    private fun recordLastBackup(context: Context) {
        prefs(context).edit().putLong(KEY_LAST_BACKUP_MS, System.currentTimeMillis()).apply()
    }

    fun redactToken(message: String, token: String): String {
        val clean = token.trim()
        if (clean.isEmpty()) return message
        return message.replace(clean, "[REDACTED_TOKEN]")
    }

    private val BOT_TOKEN_REGEX = Regex("""^\d{6,14}:[A-Za-z0-9_-]{20,}$""")
    private val CHAT_ID_REGEX = Regex("""^-?\d{5,20}$|^@[A-Za-z0-9_]{4,}$""")

    fun isValidBotTokenFormat(token: String): Boolean {
        val trimmed = token.trim()
        return trimmed.isNotEmpty() && BOT_TOKEN_REGEX.matches(trimmed)
    }

    fun isValidChatIdFormat(chatId: String): Boolean {
        val trimmed = chatId.trim()
        return trimmed.isNotEmpty() && CHAT_ID_REGEX.matches(trimmed)
    }

    suspend fun testConnection(
        botToken: String,
        chatId: String,
    ): Result<String> = withContext(Dispatchers.IO) {
        val token = botToken.trim()
        val chat = chatId.trim()
        runCatching {
            require(isValidBotTokenFormat(token)) {
                "Enter a valid Bot Token from @BotFather (example format: 123456789:ABC...)."
            }
            require(isValidChatIdFormat(chat)) {
                "Enter a valid Telegram Chat ID (numeric ID or @channel)."
            }
            val request = Request.Builder()
                .url("https://api.telegram.org/bot$token/getMe")
                .get()
                .build()
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val desc = runCatching { JSONObject(body).optString("description") }.getOrNull().orEmpty()
                    throw IllegalStateException(
                        redactToken("Telegram rejected connection (HTTP ${response.code}): ${desc.ifBlank { "check token" }}", token)
                    )
                }
                val json = JSONObject(body)
                if (!json.optBoolean("ok", false)) {
                    throw IllegalStateException("Telegram API returned an error response.")
                }
                val username = json.optJSONObject("result")?.optString("username").orEmpty()
                "Connected to @${username.ifBlank { "bot" }}"
            }
        }.recoverCatching { error ->
            throw IllegalStateException(redactToken(error.message ?: "Connection failed", token))
        }
    }

    suspend fun uploadDocument(
        botToken: String,
        chatId: String,
        file: File,
        caption: String,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val token = botToken.trim()
        val chat = chatId.trim()
        runCatching {
            require(isValidBotTokenFormat(token)) { "Bot Token is missing or invalid." }
            require(isValidChatIdFormat(chat)) { "Chat ID is missing or invalid." }
            require(file.exists() && file.isFile) { "Backup file does not exist: ${file.name}" }
            require(file.length() in 1L..MAX_TELEGRAM_FILE_BYTES) {
                if (file.length() <= 0L) "${file.name} is empty."
                else "${file.name} exceeds Telegram's 50 MB bot upload limit."
            }

            val mediaType = when (file.extension.lowercase()) {
                "epub" -> "application/epub+zip"
                "json" -> "application/json"
                else -> "application/octet-stream"
            }.toMediaType()

            val body = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("chat_id", chat)
                .addFormDataPart("caption", caption.take(1024))
                .addFormDataPart("document", file.name, file.asRequestBody(mediaType))
                .build()

            val request = Request.Builder()
                .url("https://api.telegram.org/bot$token/sendDocument")
                .post(body)
                .build()

            client.newCall(request).execute().use { response ->
                val text = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val desc = runCatching { JSONObject(text).optString("description") }.getOrNull().orEmpty()
                    throw IllegalStateException(
                        redactToken("Upload failed for ${file.name} (HTTP ${response.code}): ${desc.ifBlank { "check chat ID & bot permissions" }}", token)
                    )
                }
            }
        }.recoverCatching { error ->
            throw IllegalStateException(redactToken(error.message ?: "Upload failed", token))
        }
    }

    data class TelegramBackupSummary(
        val uploadedCount: Int,
        val skippedCount: Int,
        val deletedLocalCount: Int,
        val failedNames: List<String>,
    )

    suspend fun backupAppDataAndEpubs(
        context: Context,
        scope: BackupUtils.BackupScope,
        includeAppBackupJson: Boolean,
        deleteLocalEpubAfterUpload: Boolean,
        onProgress: (String) -> Unit,
    ): Result<TelegramBackupSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val token = getBotToken(context)
            val chatId = getChatId(context)
            require(isValidBotTokenFormat(token)) { "Please enter your Telegram Bot Token first." }
            require(isValidChatIdFormat(chatId)) { "Please enter your Telegram Chat ID first." }

            var uploaded = 0
            var skipped = 0
            var deletedLocal = 0
            val failed = mutableListOf<String>()

            if (includeAppBackupJson) {
                onProgress("Preparing app data backup…")
                val backupFile = BackupUtils.writeScopedBackupToCache(context, scope).getOrThrow()
                try {
                    onProgress("Uploading ${backupFile.name}…")
                    uploadDocument(
                        botToken = token,
                        chatId = chatId,
                        file = backupFile,
                        caption = "Novel Intent backup · ${backupFile.name}",
                    ).onSuccess {
                        uploaded++
                    }.onFailure {
                        failed.add(backupFile.name)
                    }
                } finally {
                    backupFile.delete()
                }
            }

            // Upload any local compiled EPUBs in the app's epub cache/downloads directories
            val epubCandidates = linkedSetOf<File>()
            listOfNotNull(
                context.getExternalFilesDir(null)?.let { File(it, "Epub") },
                File(context.filesDir, "epub"),
                File(context.filesDir, "Epub"),
            ).filter { it.exists() && it.isDirectory }.forEach { dir ->
                dir.walkTopDown()
                    .maxDepth(3)
                    .filter { it.isFile && it.extension.equals("epub", ignoreCase = true) }
                    .forEach { epubCandidates.add(it) }
            }

            for ((index, epub) in epubCandidates.withIndex()) {
                if (epub.length() > MAX_TELEGRAM_FILE_BYTES) {
                    skipped++
                    continue
                }
                onProgress("Uploading EPUB ${index + 1}/${epubCandidates.size}: ${epub.name}")
                val res = uploadDocument(
                    botToken = token,
                    chatId = chatId,
                    file = epub,
                    caption = "Novel Intent EPUB · ${epub.nameWithoutExtension}",
                )
                if (res.isSuccess) {
                    uploaded++
                    if (deleteLocalEpubAfterUpload && epub.delete()) {
                        deletedLocal++
                    }
                } else {
                    failed.add(epub.name)
                }
            }

            if (uploaded > 0) {
                recordLastBackup(context)
            }
            TelegramBackupSummary(
                uploadedCount = uploaded,
                skippedCount = skipped,
                deletedLocalCount = deletedLocal,
                failedNames = failed,
            )
        }
    }
}
