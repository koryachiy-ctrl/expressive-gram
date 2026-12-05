package com.expressive.gram

import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import org.drinkless.tdlib.Client
import org.drinkless.tdlib.TdApi
import java.io.File

enum class AuthStep {
    WAIT_API_KEYS,
    WAIT_PHONE,
    WAIT_CODE,
    WAIT_PASSWORD,
    READY
}

data class TgChatItem(
    val id: Long,
    val title: String,
    val lastText: String,
    val order: Long
)

data class TgMessageItem(
    val id: Long,
    val text: String,
    val isOutgoing: Boolean,
    val date: Int
)

object TelegramClientManager {
    private const val PREF = "tg_real_prefs"
    private val mainHandler = Handler(Looper.getMainLooper())
    private var client: Client? = null
    private var appContext: Context? = null

    val authStep = mutableStateOf(AuthStep.WAIT_API_KEYS)
    val statusError = mutableStateOf("")
    val chats = mutableStateListOf<TgChatItem>()
    val chatMessages = mutableStateMapOf<Long, MutableList<TgMessageItem>>()

    private val rawChats = HashMap<Long, TgChatItem>()

    fun getApiId(context: Context): Int =
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).getInt("api_id", 0)

    fun getApiHash(context: Context): String =
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString("api_hash", "") ?: ""

    fun saveApiCredentials(context: Context, apiId: Int, apiHash: String) {
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
            .putInt("api_id", apiId)
            .putString("api_hash", apiHash.trim())
            .apply()
    }

    fun initIfNeeded(context: Context) {
        appContext = context.applicationContext
        val apiId = getApiId(context)
        val apiHash = getApiHash(context)
        if (apiId <= 0 || apiHash.isBlank()) {
            authStep.value = AuthStep.WAIT_API_KEYS
            return
        }
        if (client != null) return

        try {
            val logReq = TdApi.SetLogVerbosityLevel()
            logReq.newVerbosityLevel = 1
            Client.execute(logReq)
        } catch (_: Exception) {}

        client = Client.create(
            { obj -> handleUpdate(obj) },
            { err -> mainHandler.post { statusError.value = err.message ?: "TDLib error" } },
            null
        )
    }

    private fun handleUpdate(obj: TdApi.Object?) {
        when (obj) {
            is TdApi.UpdateAuthorizationState -> handleAuthState(obj.authorizationState)
            is TdApi.UpdateNewChat -> {
                val c = obj.chat
                val item = TgChatItem(
                    id = c.id,
                    title = c.title.ifBlank { "Чат" },
                    lastText = extractMessageText(c.lastMessage),
                    order = c.positions.firstOrNull()?.order ?: 0L
                )
                rawChats[c.id] = item
                refreshChatList()
            }
            is TdApi.UpdateChatLastMessage -> {
                val existing = rawChats[obj.chatId]
                if (existing != null) {
                    rawChats[obj.chatId] = existing.copy(
                        lastText = extractMessageText(obj.lastMessage),
                        order = obj.positions.firstOrNull()?.order ?: existing.order
                    )
                    refreshChatList()
                }
            }
            is TdApi.UpdateChatPosition -> {
                val existing = rawChats[obj.chatId]
                if (existing != null) {
                    rawChats[obj.chatId] = existing.copy(order = obj.position.order)
                    refreshChatList()
                }
            }
            is TdApi.UpdateNewMessage -> {
                val m = obj.message
                mainHandler.post {
                    val list = chatMessages[m.chatId]?.toMutableList() ?: mutableListOf()
                    if (list.none { it.id == m.id }) {
                        list.add(
                            0,
                            TgMessageItem(
                                id = m.id,
                                text = extractMessageText(m),
                                isOutgoing = m.isOutgoing,
                                date = m.date
                            )
                        )
                        chatMessages[m.chatId] = list
                    }
                }
            }
        }
    }

    private fun handleAuthState(state: TdApi.AuthorizationState?) {
        val ctx = appContext ?: return
        when (state) {
            is TdApi.AuthorizationStateWaitTdlibParameters -> {
                val p = TdApi.SetTdlibParameters()
                p.databaseDirectory = File(ctx.filesDir, "tdlib").absolutePath
                p.useMessageDatabase = true
                p.useSecretChats = false
                p.apiId = getApiId(ctx)
                p.apiHash = getApiHash(ctx)
                p.systemLanguageCode = "ru"
                p.deviceModel = Build.MODEL
                p.applicationVersion = "2.0"
                client?.send(p) { res ->
                    if (res is TdApi.Error) {
                        mainHandler.post { statusError.value = res.message }
                    }
                }
            }
            is TdApi.AuthorizationStateWaitPhoneNumber -> {
                mainHandler.post {
                    statusError.value = ""
                    authStep.value = AuthStep.WAIT_PHONE
                }
            }
            is TdApi.AuthorizationStateWaitCode -> {
                mainHandler.post {
                    statusError.value = ""
                    authStep.value = AuthStep.WAIT_CODE
                }
            }
            is TdApi.AuthorizationStateWaitPassword -> {
                mainHandler.post {
                    statusError.value = ""
                    authStep.value = AuthStep.WAIT_PASSWORD
                }
            }
            is TdApi.AuthorizationStateReady -> {
                mainHandler.post {
                    statusError.value = ""
                    authStep.value = AuthStep.READY
                }
                loadChats()
            }
        }
    }

    fun submitPhone(phone: String) {
        val req = TdApi.SetAuthenticationPhoneNumber()
        req.phoneNumber = phone.trim()
        client?.send(req) { res ->
            if (res is TdApi.Error) mainHandler.post { statusError.value = res.message }
        }
    }

    fun submitCode(code: String) {
        val req = TdApi.CheckAuthenticationCode()
        req.code = code.trim()
        client?.send(req) { res ->
            if (res is TdApi.Error) mainHandler.post { statusError.value = res.message }
        }
    }

    fun submitPassword(password: String) {
        val req = TdApi.CheckAuthenticationPassword()
        req.password = password
        client?.send(req) { res ->
            if (res is TdApi.Error) mainHandler.post { statusError.value = res.message }
        }
    }

    fun loadChats() {
        val req = TdApi.GetChats()
        req.chatList = TdApi.ChatListMain()
        req.limit = 40
        client?.send(req) { res ->
            if (res is TdApi.Error) mainHandler.post { statusError.value = res.message }
        }
    }

    fun loadHistory(chatId: Long) {
        val req = TdApi.GetChatHistory()
        req.chatId = chatId
        req.fromMessageId = 0
        req.offset = 0
        req.limit = 40
        req.onlyLocal = false
        client?.send(req) { res ->
            if (res is TdApi.Messages) {
                val items = res.messages.map { m ->
                    TgMessageItem(m.id, extractMessageText(m), m.isOutgoing, m.date)
                }.toMutableList()
                mainHandler.post { chatMessages[chatId] = items }
            }
        }
    }

    fun sendTextMessage(chatId: Long, text: String) {
        val content = TdApi.InputMessageText()
        content.text = TdApi.FormattedText(text, null)
        val req = TdApi.SendMessage()
        req.chatId = chatId
        req.inputMessageContent = content
        client?.send(req) { res ->
            if (res is TdApi.Error) mainHandler.post { statusError.value = res.message }
        }
    }

    fun logout(context: Context) {
        client?.send(TdApi.LogOut(), null)
        client = null
        rawChats.clear()
        chats.clear()
        chatMessages.clear()
        authStep.value = AuthStep.WAIT_PHONE
        initIfNeeded(context)
    }

    private fun refreshChatList() {
        val sorted = rawChats.values.sortedByDescending { it.order }
        mainHandler.post {
            chats.clear()
            chats.addAll(sorted)
        }
    }

    private fun extractMessageText(msg: TdApi.Message?): String {
        if (msg == null) return ""
        return when (val c = msg.content) {
            is TdApi.MessageText -> c.text?.text ?: ""
            is TdApi.MessagePhoto -> "[Фото] ${c.caption?.text ?: ""}".trim()
            is TdApi.MessageVideo -> "[Видео] ${c.caption?.text ?: ""}".trim()
            is TdApi.MessageVoiceNote -> "[Голосовое сообщение]"
            is TdApi.MessageSticker -> "[Стикер ${c.sticker?.emoji ?: ""}]"
            is TdApi.MessageDocument -> "[Файл: ${c.document?.fileName ?: ""}]"
            else -> "[Сообщение]"
        }
    }
}
