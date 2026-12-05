package com.expressive.gram

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Refresh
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
    val text: Color,
    val subText: Color
)

val EXPRESSIVE_PALETTES = listOf(
    ExpressivePalette("Коралл и Шоколад", Color(0xFF1F1412), Color(0xFF33211D), Color(0xFFFF8A65), Color(0xFFFFF3EE), Color(0xFFCBB2AA)),
    ExpressivePalette("Лаванда и Индиго", Color(0xFF161626), Color(0xFF252640), Color(0xFF9FA8FF), Color(0xFFF3F4FF), Color(0xFFB2B4D4)),
    ExpressivePalette("AMOLED Чёрная", Color(0xFF000000), Color(0xFF1B1B1F), Color(0xFF6BA6FF), Color.White, Color(0xFF9A9AA4))
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        TelegramClientManager.initIfNeeded(this)
        setContent {
            ExpressiveTelegramRoot()
        }
    }
}

@Composable
fun ScallopedAvatar(
    color: Color,
    letter: String,
    modifier: Modifier = Modifier.size(50.dp)
) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val r = size.minDimension / 2f
            val cx = size.width / 2f
            val cy = size.height / 2f
            val path = Path()
            for (i in 0..120) {
                val angle = (i / 120.0) * 2.0 * PI
                val wave = 1.0 + 0.09 * cos(10 * angle)
                val x = (cx + r * 0.9 * wave * cos(angle)).toFloat()
                val y = (cy + r * 0.9 * wave * sin(angle)).toFloat()
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            drawPath(path = path, color = color)
        }
        Text(text = letter, color = Color(0xFF1A100D), fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpressiveTelegramRoot() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("expressive_gram", Context.MODE_PRIVATE) }
    var paletteIdx by remember { mutableIntStateOf(prefs.getInt("palette", 0)) }
    val palette = EXPRESSIVE_PALETTES.getOrElse(paletteIdx) { EXPRESSIVE_PALETTES[0] }

    val authStep by TelegramClientManager.authStep
    val errorText by TelegramClientManager.statusError
    var openChat by remember { mutableStateOf<TgChatItem?>(null) }
    var showSettings by remember { mutableStateOf(false) }

    BackHandler(enabled = openChat != null || showSettings) {
        when {
            showSettings -> showSettings = false
            openChat != null -> openChat = null
        }
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = palette.accent,
            background = palette.bg,
            surface = palette.bg,
            surfaceContainer = palette.card,
            onBackground = palette.text,
            onSurface = palette.text
        )
    ) {
        when {
            showSettings -> {
                SettingsScreen(
                    palette = palette,
                    paletteIdx = paletteIdx,
                    onPaletteChange = {
                        paletteIdx = it
                        prefs.edit().putInt("palette", it).apply()
                    },
                    onLogout = {
                        showSettings = false
                        openChat = null
                        TelegramClientManager.logout(context)
                    },
                    onBack = { showSettings = false }
                )
            }
            authStep != AuthStep.READY -> {
                LoginScreen(palette = palette, authStep = authStep, errorText = errorText)
            }
            openChat != null -> {
                val chat = openChat!!
                LaunchedEffect(chat.id) {
                    TelegramClientManager.loadHistory(chat.id)
                }
                RealChatScreen(
                    chat = chat,
                    palette = palette,
                    onBack = { openChat = null }
                )
            }
            else -> {
                var query by remember { mutableStateOf("") }
                var showSearch by remember { mutableStateOf(false) }

                Scaffold(
                    containerColor = palette.bg,
                    topBar = {
                        TopAppBar(
                            colors = TopAppBarDefaults.topAppBarColors(containerColor = palette.bg),
                            title = {
                                if (showSearch) {
                                    OutlinedTextField(
                                        value = query,
                                        onValueChange = { query = it },
                                        placeholder = { Text("Поиск чатов...") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(999.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                } else {
                                    Text("ExpressiveGram", color = palette.text, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp)
                                }
                            },
                            actions = {
                                IconButton(onClick = { showSearch = !showSearch }) {
                                    Icon(Icons.Rounded.Search, contentDescription = "Поиск", tint = palette.text)
                                }
                                IconButton(onClick = { TelegramClientManager.loadChats() }) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = "Обновить", tint = palette.text)
                                }
                                IconButton(onClick = { showSettings = true }) {
                                    Icon(Icons.Rounded.Settings, contentDescription = "Настройки", tint = palette.text)
                                }
                            }
                        )
                    }
                ) { innerPadding ->
                    val list = TelegramClientManager.chats.filter {
                        query.isBlank() || it.title.contains(query, ignoreCase = true)
                    }
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .padding(horizontal = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(vertical = 8.dp)
                    ) {
                        items(list, key = { it.id }) { chat ->
                            val letter = chat.title.firstOrNull()?.uppercaseChar()?.toString() ?: "T"
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(28.dp))
                                    .background(palette.card)
                                    .clickable { openChat = chat }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                ScallopedAvatar(color = palette.accent, letter = letter)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = chat.title,
                                        color = palette.text,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        text = chat.lastText,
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

@Composable
fun LoginScreen(
    palette: ExpressivePalette,
    authStep: AuthStep,
    errorText: String
) {
    val context = LocalContext.current
    var apiIdInput by remember { mutableStateOf("") }
    var apiHashInput by remember { mutableStateOf("") }
    var phoneInput by remember { mutableStateOf("+7") }
    var codeInput by remember { mutableStateOf("") }
    var passwordInput by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
            .systemBarsPadding()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(32.dp))
                .background(palette.card)
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("Вход в Telegram", color = palette.text, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp)

            if (errorText.isNotBlank()) {
                Text(errorText, color = Color(0xFFFF6B6B), fontSize = 13.sp)
            }

            when (authStep) {
                AuthStep.WAIT_API_KEYS -> {
                    Text(
                        "Введите api_id и api_hash с сайта my.telegram.org (раздел API development tools):",
                        color = palette.subText,
                        fontSize = 13.sp
                    )
                    OutlinedTextField(
                        value = apiIdInput,
                        onValueChange = { apiIdInput = it },
                        label = { Text("api_id (число)") },
                        singleLine = true,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = apiHashInput,
                        onValueChange = { apiHashInput = it },
                        label = { Text("api_hash") },
                        singleLine = true,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            val id = apiIdInput.trim().toIntOrNull() ?: 0
                            if (id > 0 && apiHashInput.isNotBlank()) {
                                TelegramClientManager.saveApiCredentials(context, id, apiHashInput)
                                TelegramClientManager.initIfNeeded(context)
                            }
                        },
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.fillMaxWidth().height(50.dp)
                    ) {
                        Text("Продолжить")
                    }
                }
                AuthStep.WAIT_PHONE -> {
                    OutlinedTextField(
                        value = phoneInput,
                        onValueChange = { phoneInput = it },
                        label = { Text("Номер телефона (+7...)") },
                        singleLine = true,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = { TelegramClientManager.submitPhone(phoneInput) },
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.fillMaxWidth().height(50.dp)
                    ) {
                        Text("Отправить код")
                    }
                }
                AuthStep.WAIT_CODE -> {
                    OutlinedTextField(
                        value = codeInput,
                        onValueChange = { codeInput = it },
                        label = { Text("Код из Telegram / SMS") },
                        singleLine = true,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = { TelegramClientManager.submitCode(codeInput) },
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.fillMaxWidth().height(50.dp)
                    ) {
                        Text("Войти")
                    }
                }
                AuthStep.WAIT_PASSWORD -> {
                    OutlinedTextField(
                        value = passwordInput,
                        onValueChange = { passwordInput = it },
                        label = { Text("Облачный пароль (2FA)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = { TelegramClientManager.submitPassword(passwordInput) },
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.fillMaxWidth().height(50.dp)
                    ) {
                        Text("Подтвердить")
                    }
                }
                AuthStep.READY -> {}
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RealChatScreen(
    chat: TgChatItem,
    palette: ExpressivePalette,
    onBack: () -> Unit
) {
    var inputText by remember { mutableStateOf("") }
    val messages = TelegramClientManager.chatMessages[chat.id] ?: emptyList()
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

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
                    Text(chat.title, color = palette.text, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                reverseLayout = true,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 12.dp)
            ) {
                items(messages, key = { it.id }) { msg ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = if (msg.isOutgoing) Arrangement.End else Arrangement.Start
                    ) {
                        Column(
                            modifier = Modifier
                                .widthIn(max = 290.dp)
                                .clip(
                                    RoundedCornerShape(
                                        topStart = 22.dp,
                                        topEnd = 22.dp,
                                        bottomStart = if (msg.isOutgoing) 22.dp else 6.dp,
                                        bottomEnd = if (msg.isOutgoing) 6.dp else 22.dp
                                    )
                                )
                                .background(if (msg.isOutgoing) palette.accent else palette.card)
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = msg.text,
                                color = if (msg.isOutgoing) Color(0xFF1B110E) else palette.text,
                                fontSize = 14.sp
                            )
                            Text(
                                text = timeFmt.format(Date(msg.date * 1000L)),
                                color = if (msg.isOutgoing) Color(0xFF3E2723) else palette.subText,
                                fontSize = 10.sp,
                                modifier = Modifier.align(Alignment.End)
                            )
                        }
                    }
                }
            }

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
                    onClick = {
                        val clean = inputText.trim()
                        if (clean.isNotEmpty()) {
                            inputText = ""
                            TelegramClientManager.sendTextMessage(chat.id, clean)
                        }
                    },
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
fun SettingsScreen(
    palette: ExpressivePalette,
    paletteIdx: Int,
    onPaletteChange: (Int) -> Unit,
    onLogout: () -> Unit,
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
                title = { Text("Настройки", color = palette.text, fontWeight = FontWeight.Bold) }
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
                Text("Палитра Expressive", color = palette.text, fontWeight = FontWeight.Bold, fontSize = 15.sp)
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
                        Text(p.name, color = palette.text, fontSize = 14.sp)
                    }
                }
            }

            Button(
                onClick = onLogout,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB71C1C)),
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.fillMaxWidth().height(50.dp)
            ) {
                Text("Выйти из аккаунта Telegram", color = Color.White)
            }
        }
    }
}
