package com.expressive.gram

import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

data class ExpressivePalette(
    val name: String,
    val bg: Color,
    val card: Color,
    val accent: Color,
    val secondary: Color,
    val text: Color,
    val subText: Color
)

// Inspired directly by Material 3 Expressive widgets (coral, indigo, mint, dark)
val EXPRESSIVE_PALETTES = listOf(
    ExpressivePalette(
        name = "Коралл и Шоколад (как на фото)",
        bg = Color(0xFF1F1412),
        card = Color(0xFF33211D),
        accent = Color(0xFFFF8A65),
        secondary = Color(0xFFDCE775),
        text = Color(0xFFFFF3EE),
        subText = Color(0xFFCBB2AA)
    ),
    ExpressivePalette(
        name = "Лаванда и Индиго",
        bg = Color(0xFF161626),
        card = Color(0xFF252640),
        accent = Color(0xFF9FA8FF),
        secondary = Color(0xFF80DEEA),
        text = Color(0xFFF3F4FF),
        subText = Color(0xFFB2B4D4)
    ),
    ExpressivePalette(
        name = "Пастель Светлая",
        bg = Color(0xFFF7EFEA),
        card = Color(0xFFFFFFFF),
        accent = Color(0xFFE56B4E),
        secondary = Color(0xFF4B7BEC),
        text = Color(0xFF2B1C18),
        subText = Color(0xFF7B635C)
    ),
    ExpressivePalette(
        name = "AMOLED Expressive",
        bg = Color(0xFF000000),
        card = Color(0xFF1B1B1F),
        accent = Color(0xFF6BA6FF),
        secondary = Color(0xFFFF7EB6),
        text = Color.White,
        subText = Color(0xFF9A9AA4)
    )
)

data class ChatMessage(
    val id: Long,
    val text: String,
    val isMe: Boolean,
    val time: String,
    val reaction: String = ""
)

data class ChatThread(
    val id: Int,
    val title: String,
    val folder: String,
    val badgeColor: Color,
    val emoji: String,
    val isAiBot: Boolean = false,
    val messages: MutableList<ChatMessage>
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ExpressiveGramApp()
        }
    }
}

@Composable
fun ScallopedBadge(
    color: Color,
    emoji: String,
    modifier: Modifier = Modifier.size(50.dp)
) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val r = size.minDimension / 2f
            val cx = size.width / 2f
            val cy = size.height / 2f
            val petals = 10
            val path = Path()
            for (i in 0..120) {
                val angle = (i / 120.0) * 2.0 * PI
                val wave = 1.0 + 0.09 * cos(petals * angle)
                val x = (cx + r * 0.9 * wave * cos(angle)).toFloat()
                val y = (cy + r * 0.9 * wave * sin(angle)).toFloat()
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            drawPath(path = path, color = color)
        }
        Text(text = emoji, fontSize = 20.sp)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpressiveGramApp() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("expressive_gram", Context.MODE_PRIVATE) }
    var paletteIdx by remember { mutableIntStateOf(prefs.getInt("palette", 0)) }
    var geminiKey by remember { mutableStateOf(prefs.getString("gemini_key", "") ?: "") }
    val palette = EXPRESSIVE_PALETTES.getOrElse(paletteIdx) { EXPRESSIVE_PALETTES[0] }

    val chats = remember {
        mutableStateListOf(
            ChatThread(
                id = 1,
                title = "Gemini Бот",
                folder = "Боты",
                badgeColor = Color(0xFF7B61FF),
                emoji = "✨",
                isAiBot = true,
                messages = mutableStateListOf(
                    ChatMessage(1, "Привет! Я встроенный бот в ExpressiveGram. Настрой API-ключ в Настройках и пиши мне!", false, "12:20")
                )
            ),
            ChatThread(
                id = 2,
                title = "Избранное",
                folder = "Личные",
                badgeColor = Color(0xFFFF8A65),
                emoji = "🔖",
                messages = mutableStateListOf(
                    ChatMessage(2, "Заметки, ссылки и идеи в стиле Material 3 Expressive", true, "11:45")
                )
            ),
            ChatThread(
                id = 3,
                title = "POCO C85 Комьюнити",
                folder = "Каналы",
                badgeColor = Color(0xFFDCE775),
                emoji = "📱",
                messages = mutableStateListOf(
                    ChatMessage(3, "Вышел новый дизайн виджетов Material 3 Expressive!", false, "10:30", "❤️")
                )
            ),
            ChatThread(
                id = 4,
                title = "Любимая ❤️",
                folder = "Личные",
                badgeColor = Color(0xFFFF7EB6),
                emoji = "🎀",
                messages = mutableStateListOf(
                    ChatMessage(4, "Как дела, солнышко?", false, "09:15", "💋")
                )
            )
        )
    }

    var selectedFolder by remember { mutableStateOf("Все") }
    var searchQuery by remember { mutableStateOf("") }
    var showSearch by remember { mutableStateOf(false) }
    var openChatId by remember { mutableStateOf<Int?>(null) }
    var showSettings by remember { mutableStateOf(false) }

    BackHandler(enabled = openChatId != null || showSettings) {
        when {
            showSettings -> showSettings = false
            openChatId != null -> openChatId = null
        }
    }

    val scheme = darkColorScheme(
        primary = palette.accent,
        secondary = palette.secondary,
        background = palette.bg,
        surface = palette.bg,
        surfaceContainer = palette.card,
        onBackground = palette.text,
        onSurface = palette.text
    )

    MaterialTheme(colorScheme = scheme) {
        val currentChat = chats.firstOrNull { it.id == openChatId }
        val screenKey = when {
            showSettings -> "settings"
            currentChat != null -> "chat_${currentChat.id}"
            else -> "list"
        }

        AnimatedContent(
            targetState = screenKey,
            transitionSpec = {
                (slideInHorizontally(
                    initialOffsetX = { it / 3 },
                    animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow)
                ) + fadeIn()).togetherWith(
                    slideOutHorizontally(targetOffsetX = { -it / 4 }) + fadeOut()
                )
            },
            label = "nav"
        ) { key ->
            when {
                key == "settings" -> {
                    ExpressiveSettingsScreen(
                        palette = palette,
                        paletteIdx = paletteIdx,
                        geminiKey = geminiKey,
                        onPaletteChange = {
                            paletteIdx = it
                            prefs.edit().putInt("palette", it).apply()
                        },
                        onKeyChange = {
                            geminiKey = it
                            prefs.edit().putString("gemini_key", it.trim()).apply()
                        },
                        onBack = { showSettings = false }
                    )
                }
                currentChat != null -> {
                    ExpressiveChatScreen(
                        chat = currentChat,
                        palette = palette,
                        geminiKey = geminiKey,
                        onBack = { openChatId = null }
                    )
                }
                else -> {
                    Scaffold(
                        containerColor = palette.bg,
                        topBar = {
                            TopAppBar(
                                colors = TopAppBarDefaults.topAppBarColors(containerColor = palette.bg),
                                navigationIcon = {
                                    IconButton(onClick = { showSettings = true }) {
                                        Icon(Icons.Rounded.Menu, contentDescription = "Настройки", tint = palette.text)
                                    }
                                },
                                title = {
                                    if (showSearch) {
                                        OutlinedTextField(
                                            value = searchQuery,
                                            onValueChange = { searchQuery = it },
                                            placeholder = { Text("Поиск чатов...") },
                                            singleLine = true,
                                            shape = RoundedCornerShape(999.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    } else {
                                        Text(
                                            "ExpressiveGram",
                                            color = palette.text,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 22.sp
                                        )
                                    }
                                },
                                actions = {
                                    IconButton(onClick = { showSearch = !showSearch }) {
                                        Icon(Icons.Rounded.Search, contentDescription = "Поиск", tint = palette.text)
                                    }
                                    IconButton(onClick = { showSettings = true }) {
                                        Icon(Icons.Rounded.Settings, contentDescription = "Темы", tint = palette.text)
                                    }
                                }
                            )
                        },
                        floatingActionButton = {
                            FloatingActionButton(
                                onClick = { openChatId = 1 },
                                containerColor = palette.accent,
                                contentColor = Color(0xFF1A100D),
                                shape = RoundedCornerShape(22.dp)
                            ) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Написать")
                            }
                        }
                    ) { innerPadding ->
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                                .padding(horizontal = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            // Expressive Pill Folders
                            val folders = listOf("Все", "Личные", "Каналы", "Боты")
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                folders.forEach { folder ->
                                    val active = folder == selectedFolder
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(if (active) palette.accent else palette.card)
                                            .clickable { selectedFolder = folder }
                                            .padding(horizontal = 16.dp, vertical = 9.dp)
                                    ) {
                                        Text(
                                            text = folder,
                                            color = if (active) Color(0xFF1B110E) else palette.text,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp
                                        )
                                    }
                                }
                            }

                            val filtered = chats.filter { c ->
                                (selectedFolder == "Все" || c.folder == selectedFolder) &&
                                    (searchQuery.isBlank() || c.title.contains(searchQuery, ignoreCase = true))
                            }

                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                contentPadding = PaddingValues(bottom = 84.dp)
                            ) {
                                items(filtered, key = { it.id }) { chat ->
                                    val lastMsg = chat.messages.lastOrNull()
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(28.dp))
                                            .background(palette.card)
                                            .clickable { openChatId = chat.id }
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                                    ) {
                                        ScallopedBadge(
                                            color = chat.badgeColor,
                                            emoji = chat.emoji,
                                            modifier = Modifier.size(52.dp)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = chat.title,
                                                    color = palette.text,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 16.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = lastMsg?.time ?: "",
                                                    color = palette.subText,
                                                    fontSize = 11.sp
                                                )
                                            }
                                            Spacer(Modifier.height(3.dp))
                                            Text(
                                                text = lastMsg?.text ?: "",
                                                color = palette.subText,
                                                fontSize = 13.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpressiveChatScreen(
    chat: ChatThread,
    palette: ExpressivePalette,
    geminiKey: String,
    onBack: () -> Unit
) {
    var inputText by remember { mutableStateOf("") }
    var isThinking by remember { mutableStateOf(false) }
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    fun sendMessage() {
        val clean = inputText.trim()
        if (clean.isEmpty()) return
        inputText = ""
        val now = timeFmt.format(Date())
        chat.messages.add(ChatMessage(System.currentTimeMillis(), clean, true, now))

        if (chat.isAiBot && geminiKey.isNotBlank()) {
            isThinking = true
            askGeminiSimple(geminiKey, clean) { reply ->
                isThinking = false
                chat.messages.add(ChatMessage(System.currentTimeMillis(), reply, false, timeFmt.format(Date())))
            }
        }
    }

    Scaffold(
        containerColor = palette.bg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = palette.card),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Rounded.ArrowBack, contentDescription = "Назад", tint = palette.text)
                    }
                },
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ScallopedBadge(
                            color = chat.badgeColor,
                            emoji = chat.emoji,
                            modifier = Modifier.size(36.dp)
                        )
                        Column {
                            Text(chat.title, color = palette.text, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            Text(
                                text = if (isThinking) "печатает..." else "в сети",
                                color = palette.accent,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
        ) {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 12.dp)
            ) {
                items(chat.messages, key = { it.id }) { msg ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = if (msg.isMe) Arrangement.End else Arrangement.Start
                    ) {
                        Column(
                            modifier = Modifier
                                .widthIn(max = 290.dp)
                                .clip(
                                    RoundedCornerShape(
                                        topStart = 22.dp,
                                        topEnd = 22.dp,
                                        bottomStart = if (msg.isMe) 22.dp else 6.dp,
                                        bottomEnd = if (msg.isMe) 6.dp else 22.dp
                                    )
                                )
                                .background(if (msg.isMe) palette.accent else palette.card)
                                .clickable {
                                    val idx = chat.messages.indexOf(msg)
                                    if (idx >= 0) {
                                        chat.messages[idx] = msg.copy(
                                            reaction = if (msg.reaction.isEmpty()) "❤️" else ""
                                        )
                                    }
                                }
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = msg.text,
                                color = if (msg.isMe) Color(0xFF1B110E) else palette.text,
                                fontSize = 14.sp,
                                lineHeight = 19.sp
                            )
                            Row(
                                modifier = Modifier.align(Alignment.End),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (msg.reaction.isNotEmpty()) {
                                    Text(msg.reaction, fontSize = 12.sp)
                                }
                                Text(
                                    text = msg.time,
                                    color = if (msg.isMe) Color(0xFF3E2723) else palette.subText,
                                    fontSize = 10.sp
                                )
                            }
                        }
                    }
                }
            }

            // Expressive bottom message input bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = { Text("Сообщение...") },
                    singleLine = true,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.weight(1f)
                )
                FilledIconButton(
                    onClick = { sendMessage() },
                    shape = CircleShape,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Rounded.Send, contentDescription = "Отправить")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpressiveSettingsScreen(
    palette: ExpressivePalette,
    paletteIdx: Int,
    geminiKey: String,
    onPaletteChange: (Int) -> Unit,
    onKeyChange: (String) -> Unit,
    onBack: () -> Unit
) {
    Scaffold(
        containerColor = palette.bg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = palette.bg),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Rounded.ArrowBack, contentDescription = "Назад", tint = palette.text)
                    }
                },
                title = { Text("Настройки ExpressiveGram", color = palette.text, fontWeight = FontWeight.Bold) }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(28.dp))
                    .background(palette.card)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Палитра Material 3 Expressive", color = palette.text, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                EXPRESSIVE_PALETTES.forEachIndexed { idx, p ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onPaletteChange(idx) }
                            .padding(vertical = 8.dp, horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        RadioButton(selected = paletteIdx == idx, onClick = { onPaletteChange(idx) })
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(p.accent)
                        )
                        Text(p.name, color = palette.text, fontSize = 14.sp)
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(28.dp))
                    .background(palette.card)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = palette.accent)
                    Text("Gemini Бот в чате", color = palette.text, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
                OutlinedTextField(
                    value = geminiKey,
                    onValueChange = onKeyChange,
                    label = { Text("Gemini API Key (необязательно)") },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "Open-source UI-оболочка в стиле Material 3 Expressive. Для подключения реального аккаунта Telegram в проект нужно подключить библиотеку TDLib и api_id / api_hash с my.telegram.org.",
                    color = palette.subText,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
            }
        }
    }
}

private fun askGeminiSimple(apiKey: String, prompt: String, onDone: (String) -> Unit) {
    val handler = Handler(Looper.getMainLooper())
    Thread {
        try {
            val url = URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash:generateContent?key=$apiKey")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 10000
                readTimeout = 20000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            }
            val payload = JSONObject().put(
                "contents",
                JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", prompt))))
            )
            OutputStreamWriter(conn.outputStream, "UTF-8").use { it.write(payload.toString()) }
            val raw = (if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.use { it.readText() } ?: ""
            conn.disconnect()
            val text = JSONObject(raw).getJSONArray("candidates").getJSONObject(0)
                .getJSONObject("content").getJSONArray("parts").getJSONObject(0).optString("text", "...")
            handler.post { onDone(text) }
        } catch (e: Exception) {
            handler.post { onDone("Ошибка: ${e.message}") }
        }
    }.start()
}
