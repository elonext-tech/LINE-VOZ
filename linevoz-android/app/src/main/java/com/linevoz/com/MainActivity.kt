package com.linevoz.com

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.google.android.gms.auth.api.signin.*
import com.google.firebase.auth.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import org.json.JSONObject
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoTrack

class MainActivity : ComponentActivity() {

    private val cyan = Color(0xFF00D4FF)
    private val orange = Color(0xFFFF6500)
    private val crystal = Color(0xFFBDF6FF)
    private val dark = Color(0xFF03121E)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        Rtc.init(this)

        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = cyan,
                    secondary = orange,
                    background = dark,
                    surface = Color(0xFF071D26)
                )
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = dark
                ) {
                    Box(
                        Modifier.fillMaxSize().background(
                            Brush.linearGradient(
                                listOf(
                                    dark,
                                    Color(0xFF071D26),
                                    dark
                                )
                            )
                        )
                    ) {
                        Screen()
                    }
                }
            }
        }
    }

    @Composable
    private fun Dock(
        label: String,
        active: Boolean,
        danger: Boolean = false,
        action: () -> Unit
    ) {
        val tint = when {
            danger -> orange
            active -> cyan
            else -> crystal
        }
        IconButton(onClick = action, modifier = Modifier.size(48.dp)
            .background(Color(0x18FFFFFF), CircleShape)
            .semantics { contentDescription = label }) {
            Canvas(Modifier.size(24.dp)) {
                val u = size.width / 24
                val stroke = Stroke(width = 1.8f*u, cap = StrokeCap.Round)
                fun line(x: Int, y: Int, a: Int, b: Int) = drawLine(tint,
                    Offset(x*u,y*u), Offset(a*u,b*u), stroke.width, StrokeCap.Round)
                fun rect(x: Int,y: Int,w: Int,h: Int) = drawRoundRect(tint,Offset(x*u,y*u),
                    Size(w*u,h*u),CornerRadius(2*u),style=stroke)
                when (label) {
                    "Mic", "Mudo" -> {
                        rect(9,2,6,12)
                        drawArc(tint,0f,180f,false,Offset(5*u,4*u),Size(14*u,14*u),style=stroke)
                        line(12,18,12,22)
                        if (!active) line(3,3,21,21)
                    }
                    "Tela" -> {
                        rect(2,3,20,14)
                        line(12,17,12,21); line(8,21,16,21)
                        line(12,14,12,7); line(9,10,12,7); line(15,10,12,7)
                    }
                    "Parar", "REC" -> drawRoundRect(tint,Offset(5*u,5*u),Size(14*u,14*u),CornerRadius(3*u))
                    "Foco" -> {
                        for (x in listOf(3,21)) for (y in listOf(3,21)) {
                            line(x,y,if (x==3) 9 else 15,y)
                            line(x,y,x,if (y==3) 9 else 15)
                        }
                    }
                    "Ajustes" -> {
                        line(3,7,7,7); line(13,7,21,7)
                        line(3,17,11,17); line(17,17,21,17)
                        drawCircle(tint,3*u,Offset(10*u,7*u),style=stroke)
                        drawCircle(tint,3*u,Offset(14*u,17*u),style=stroke)
                    }
                    "Sair" -> {
                        line(10,3,3,3); line(3,3,3,21); line(3,21,10,21)
                        line(9,12,21,12); line(17,8,21,12); line(17,16,21,12)
                    }
                }
            }
        }
    }

    @Composable
    private fun Choice(label: String, choices: List<Int>, value: Int, enabled: Boolean,
                       onSelect: (Int) -> Unit) {
        var open by remember { mutableStateOf(false) }
        Box {
            OutlinedButton(onClick = { open = true }, enabled = enabled) {
                Text("$value$label ▾")
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                choices.forEach { n ->
                    DropdownMenuItem(text = { Text("$n$label") }, onClick = {
                        open = false
                        onSelect(n)
                    })
                }
            }
        }
    }

    @Composable
    private fun Screen() {

        val auth = remember {
            FirebaseAuth.getInstance()
        }

        val scope = rememberCoroutineScope()

        var user by remember {
            mutableStateOf(auth.currentUser)
        }

        var verifying by remember { mutableStateOf(false) }
        var failed by remember { mutableStateOf(0) }
        var pass by remember { mutableStateOf("") }
        var msg by remember { mutableStateOf("") }

        var joined by remember {
            mutableStateOf(Api.session.isNotEmpty())
        }

        var owner by remember { mutableStateOf(false) }
        var admin by remember { mutableStateOf(false) }
        var entry by remember { mutableStateOf(false) }
        var bootstrap by remember { mutableStateOf(false) }

        var autoQuality by remember { mutableStateOf(true) }
        var manualUpdate by remember { mutableStateOf(false) }
        val notices = remember { SnackbarHostState() }
        var height by remember { mutableStateOf(720) }
        var fps by remember { mutableStateOf(30) }
        var mic by remember { mutableStateOf(Rtc.micEnabled()) }
        var pushToTalk by remember { mutableStateOf(false) }
        var options by remember { mutableStateOf(false) }

        var focus by remember {
            mutableStateOf<String?>(null)
        }

        val version = remember {
            @Suppress("DEPRECATION")
            val installed = packageManager.getPackageInfo(packageName, 0)
            @Suppress("DEPRECATION")
            "LineVoz ${installed.versionName} • build ${installed.versionCode}"
        }
        var captureBusy by remember { mutableStateOf(false) }
        var leaving by remember { mutableStateOf(false) }

        val sharing by Rtc.sharing.collectAsState()
        val status by Rtc.status.collectAsState()
        val members by Rtc.members.collectAsState()
        val connection by Rtc.connection.collectAsState()
        val remoteVideos by Rtc.videos.collectAsState()
        val roomNames by Rtc.memberNames.collectAsState()
        val names = roomNames.toMutableMap().apply {
            user?.displayName?.takeIf { it.isNotBlank() && '@' !in it }?.let { name ->
                user?.uid?.takeIf { it in this }?.let { this[it] = name }
            }
        }
        val transmission by Rtc.transmission.collectAsState()
        val speaking by Rtc.speaking.collectAsState()

        val compact = remoteVideos.isNotEmpty() || sharing
        val muted by Rtc.muted.collectAsState()
        val local by Rtc.local.collectAsState()
        val self = user?.uid
        val videos = if (local != null && self != null) remoteVideos + (self to local!!) else remoteVideos
        val recording by Clip.active.collectAsState()
        val clipMessage by Clip.message.collectAsState()
        var cinema by remember { mutableStateOf(false) }
        var retry by remember { mutableStateOf(0) }
        var checkFailed by remember { mutableStateOf(false) }
        val selectedTrack = videos[focus] ?: local ?: videos.values.firstOrNull()
        val saveClip = rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("video/mp4")
        ) { uri ->
            val track = Clip.pending
            Clip.pending = null
            if (uri != null && track != null && (track === local || track in videos.values)) {
                Clip.start(applicationContext, uri, track)
            }
        }
        BackHandler(cinema || focus != null) {
            if (cinema) cinema = false else focus = null
        }
        DisposableEffect(cinema) {
            val bars = WindowCompat.getInsetsController(window, window.decorView)
            if (cinema) {
                bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                bars.hide(WindowInsetsCompat.Type.systemBars())
            }
            onDispose { bars.show(WindowInsetsCompat.Type.systemBars()) }
        }
        if (cinema && videos[focus] != null) {
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                VideoSurface(videos.getValue(focus!!))
                Box(Modifier.fillMaxSize().clickable { cinema = false })
            }
        }

        fun resetRoom() {
            Rtc.leave()

            stopService(
                Intent(
                    this@MainActivity,
                    LiveService::class.java
                )
            )

            Api.session = ""
            joined = false
            entry = false
            verifying = false
            captureBusy = false
            pass = ""
            focus = null
            options = false
            pushToTalk = false
            mic = true
        }

        LaunchedEffect(user?.uid, retry) {
            msg = ""
            checkFailed = false
            owner = false
            bootstrap = false
            admin = false

            if (user != null) {
                try {
                    val r = Api.call("ownerStatus")
                    owner = r.optBoolean("isOwner")
                    bootstrap = r.optBoolean("canBootstrap")
                } catch (e: Exception) {
                    checkFailed = true
                    msg = "Não foi possível verificar a conta. Confira sua conexão."
                }
            }
        }

        LaunchedEffect(focus, videos.size) { Rtc.select(focus) }
        LaunchedEffect(videos.keys) {
            if (focus !in videos.keys) {
                cinema = false
                focus = null
            }
        }

        LaunchedEffect(status) {
            if (status == "Sessão encerrada" && joined) {
                resetRoom()
                msg = ""
                notices.showSnackbar("Sessão encerrada")
            }
        }

        val gso = remember {
            GoogleSignInOptions.Builder(
                GoogleSignInOptions.DEFAULT_SIGN_IN
            )
                .requestIdToken(
                    getString(R.string.default_web_client_id)
                )
                .requestEmail()
                .build()
        }

        val login = rememberLauncherForActivityResult(
            ActivityResultContracts.StartActivityForResult()
        ) { result ->

            scope.launch {
                try {
                    val account =
                        GoogleSignIn.getSignedInAccountFromIntent(
                            result.data
                        ).getResult(
                            com.google.android.gms.common.api.ApiException::class.java
                        )

                    auth.signInWithCredential(
                        GoogleAuthProvider.getCredential(
                            account.idToken,
                            null
                        )
                    ).await()

                    user = auth.currentUser
                    msg = ""

                } catch (e: com.google.android.gms.common.api.ApiException) {
                    msg = when (e.statusCode) {
                        10 -> "Erro 10 do Google. Confira o pacote e o SHA-1 desta versão no Firebase. $version"
                        12501 -> { notices.showSnackbar("Login cancelado."); "" }
                        7 -> "Falha na rede. Confira a conexão e tente novamente."
                        else -> "Falha no login Google (código ${e.statusCode})."
                    }
                } catch (e: Exception) {
                    msg = "Falha ao entrar. Confira sua conexão e tente de novo."
                }
            }
        }

        val permissions = rememberLauncherForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions()
        ) { result ->

            msg = if (
                result[Manifest.permission.RECORD_AUDIO] == true
            ) {
                "Microfone autorizado. Entre na sala."
            } else {
                "Autorize o microfone para continuar."
            }
        }

        val capture = rememberLauncherForActivityResult(
            ActivityResultContracts.StartActivityForResult()
        ) { result ->

            val data = result.data

            if (result.resultCode == RESULT_OK && data != null && joined) {

                scope.launch {
                    val session = Api.session
                    var authorized = false
                    try {
                        Api.call("requestShare")
                        authorized = true
                        if (!joined || Api.session != session) return@launch

                        ContextCompat.startForegroundService(
                            this@MainActivity,
                            Intent(
                                this@MainActivity,
                                LiveService::class.java
                            )
                                .putExtra("projection", data)
                                .putExtra("room", session)
                                .putExtra("height", if (autoQuality) (if (members.size > 4) 480 else 720) else height)
                                .putExtra("fps", if (autoQuality) 30 else fps)
                        )

                        msg = ""

                    } catch (e: Exception) {

                        msg = e.message ?: "Falha na captura"

                        if (authorized && session == Api.session) runCatching {
                            Api.call("stopShare")
                        }

                    } finally {
                        captureBusy = false
                    }
                }

            } else {
                captureBusy = false
                scope.launch { notices.showSnackbar("Captura cancelada") }
            }
        }

        val access = !joined && !entry && user != null
        if (!joined && !entry && !admin && !verifying && !recording && !sharing &&
            !captureBusy && !leaving && Api.session.isEmpty()) {
            UpdateDialog(version, manualUpdate) { manualUpdate = false }
        }
        val pageScroll = rememberScrollState()
        val keyboard = WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current)
        LaunchedEffect(access, keyboard, pageScroll.maxValue) {
            if (access && keyboard > 0) pageScroll.scrollTo(pageScroll.maxValue)
        }
        if (!cinema) Box(Modifier.fillMaxSize().imePadding()) {
        if (access) AccessMenu(
            user?.displayName.orEmpty(), user?.email.orEmpty(), version,
            owner || bootstrap, !verifying,
            onAdmin = { admin = true },
            onLogout = {
                resetRoom()
                owner = false
                bootstrap = false
                auth.signOut()
                GoogleSignIn.getClient(this@MainActivity, gso).signOut()
                user = null
                msg = ""
                failed = 0
            },
            onUpdates = { manualUpdate = true }
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = if (access) 48.dp else 0.dp, bottom = if (joined) 64.dp else 0.dp)
                .verticalScroll(pageScroll)
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = if (!joined) {
                Arrangement.Center
            } else {
                Arrangement.spacedBy(8.dp)
            }
        ) {

            if (checkFailed && user != null) {
                TextButton(onClick = { retry++ }) { Text("Verificar conta") }
            }
            if (!compact || !joined) {

                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Line",
                        color = crystal,
                        style = MaterialTheme.typography.headlineLarge
                    )

                    Text(
                        "Voz",
                        color = orange,
                        style = MaterialTheme.typography.headlineLarge
                    )
                }

            }
            if (entry) {

                TacticalEntry()

            } else if (user == null) {

                Spacer(Modifier.height(24.dp))

                Button(
                    onClick = {
                        login.launch(
                            GoogleSignIn.getClient(
                                this@MainActivity,
                                gso
                            ).signInIntent
                        )
                    },
                    modifier = Modifier
                        .widthIn(max = 280.dp)
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Text("Entrar com Google")
                }

            } else if (!joined) {

                Spacer(Modifier.height(16.dp))

                Text(
                    user?.displayName?.takeIf { it.isNotBlank() && '@' !in it } ?: "Jogador",
                    color = crystal,
                    style = MaterialTheme.typography.bodySmall
                )

                Spacer(Modifier.height(16.dp))

                RoomPin(
                    value = pass,
                    onChange = {
                        pass = it
                        msg = ""
                    },
                    busy = verifying,
                    failed = failed
                )

                Spacer(Modifier.height(12.dp))

                Button(
                    onClick = {

                        if (
                            ContextCompat.checkSelfPermission(
                                this@MainActivity,
                                Manifest.permission.RECORD_AUDIO
                            ) != PackageManager.PERMISSION_GRANTED
                        ) {

                            permissions.launch(
                                arrayOf(
                                    Manifest.permission.RECORD_AUDIO
                                )
                            )

                        } else if (!verifying) {

                            verifying = true
                            msg = ""

                            scope.launch {

                                var serverJoined = false

                                try {

                                    val currentUser =
                                        user ?: error("Entre com Google")

                                    val r = Api.call(
                                        "joinRoom",
                                        JSONObject()
                                            .put("password", pass)
                                    )

                                    Api.session =
                                        r.getString("session")

                                    serverJoined = true
                                    if (r.has("isOwner")) owner = r.optBoolean("isOwner")
                                    check(Api.session.isNotBlank())

                                    val expires =
                                        r.getLong("endsAtMs")

                                    ContextCompat.startForegroundService(
                                        this@MainActivity,
                                        Intent(
                                            this@MainActivity,
                                            LiveService::class.java
                                        )
                                    )

                                    Rtc.join(
                                        currentUser.uid,
                                        expires
                                    )

                                    pass = ""
                                    entry = true

                                    delay(2200)

                                    if (Api.session.isNotEmpty()) {
                                        joined = true
                                        mic = true
                                    }

                                } catch (e: Exception) {

                                    if (serverJoined) {
                                        runCatching {
                                            Api.call("leaveRoom")
                                        }

                                        resetRoom()
                                    }

                                    pass = ""
                                    failed++

                                    msg =
                                        when ((e as? ApiError)?.status) {
                                            429 -> "Muitas tentativas. Aguarde antes de tentar novamente."
                                            401, 403 -> "Acesso recusado. Confira o PIN e sua autorização."
                                            400 -> "Confira o PIN da sala."
                                            else -> "Não foi possível entrar. Confira a conexão e tente novamente."
                                        }

                                } finally {
                                    verifying = false
                                    entry = false
                                }
                            }
                        }
                    },
                    enabled =
                        pass.length == 4 && !verifying,
                    modifier = Modifier
                        .widthIn(max = 280.dp)
                        .fillMaxWidth()
                        .height(48.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = cyan, contentColor = dark
                    )
                ) {
                    Text(
                        if (verifying) {
                            "Verificando..."
                        } else {
                            "Entrar na sala"
                        }
                    )
                }

            } else {

                Text("${members.size}/8 • ${videos.size} telas" + if (status.contains("Reconectando")) " • Reconectando" else "",
                    color = crystal, style = MaterialTheme.typography.labelMedium)
                when {
                    transmission.startsWith("Falha na captura") ->
                        Text("Falha ao capturar a tela. Verifique Ajustes e tente compartilhar novamente.", color = orange)
                    sharing && transmission.startsWith("Aguardando") -> Text(transmission, color = crystal)
                    status == "Conectando" -> Text(status, color = crystal)
                    !status.startsWith("Mídia ") && status.isNotBlank() ->
                        Text("Verifique a conexão em Ajustes", color = crystal)
                }
                if (videos.isNotEmpty()) {
                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                        val columns = minOf(videos.size, when {
                            maxWidth <= 600.dp -> 2
                            videos.size in 5..6 || videos.size == 3 -> 3
                            videos.size == 4 -> 2
                            else -> 4
                        })
                        val width = maxWidth
                        val others = videos.keys.sorted().filter { it != focus }
                        val count = if (focus == null) columns else 3
                        val cell = (width - 6.dp * (count-1)) / count
                        val rowHeight = cell * 9 / 16 + 32.dp
                        val rows = (others.size + count - 1) / count
                        val total = if (videos.size == 1) width * 9 / 16 + 32.dp else
                            (if (focus != null) width * 9 / 16 + 38.dp else 0.dp) +
                            (rowHeight + 6.dp) * rows - 6.dp
                        Box(Modifier.fillMaxWidth().height(total)) {
                            videos.entries.sortedBy { it.key }.forEach { (uid, track) ->
                                key(uid, track) {
                                    val large = uid == focus || videos.size == 1
                                    val pos = others.indexOf(uid)
                                    val top = if (large) 0.dp else
                                        (if (focus != null) width * 9 / 16 + 38.dp else 0.dp) +
                                            (rowHeight + 6.dp) * (pos / count)
                                    Column(Modifier.offset(if (large) 0.dp else (cell+6.dp)*(pos%count), top)
                                        .width(if (large) width else cell).clip(RoundedCornerShape(10.dp))
                                        .background(Color(0xFF071D26)).border(1.dp, Color(0xFF244552), RoundedCornerShape(10.dp))) {
                                        Box(Modifier.fillMaxWidth().aspectRatio(16f/9f).background(Color.Black)) {
                                            VideoSurface(track)
                                            Box(Modifier.fillMaxSize().pointerInput(uid, focus) {
                                                detectTapGestures(
                                                    onTap = { focus = if (focus == uid) null else uid },
                                                    onDoubleTap = { focus = uid; cinema = true }
                                                )
                                            })
                                        }
                                        Row(Modifier.fillMaxWidth().height(32.dp).clickable { focus = uid; cinema = true }
                                            .padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                            val state = if (uid == self) "Prévia local" else connection[uid] ?: "Conectando"
                                            Text("● ", color = if (state == "Conectado" || uid == self) orange else Color.Gray,
                                                modifier = Modifier.semantics { contentDescription = state })
                                            Text(if (uid == self) "${names[uid] ?: "Minha tela"} • eu" else names[uid] ?: "Jogador",
                                                color = crystal, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))

                                            Text("⛶", color = Color(0xFF00D4FF))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    names.forEach { (uid, name) ->
                        val tint = if (uid in speaking) cyan else crystal
                        Text(if (uid in muted) "Mudo • $name" else name, color = tint,
                            style = MaterialTheme.typography.labelMedium, maxLines = 1,
                            modifier = Modifier.background(Color(0x18FFFFFF), CircleShape)
                                .clickable(enabled = uid != self) { Rtc.toggleVoice(uid) }
                                .padding(horizontal = 12.dp, vertical = 10.dp))
                    }
                }
                if (clipMessage.isNotEmpty()) Text(clipMessage)
                if (options) AlertDialog(
                    onDismissRequest = { options = false },
                    containerColor = dark,
                    title = { Text("Ajustes", color = cyan) },
                    confirmButton = { TextButton(onClick = { options = false }) { Text("Concluir") } },
                    text = {
                      Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                          verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(version, color = crystal, style = MaterialTheme.typography.labelSmall)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Qualidade automática", Modifier.weight(1f))
                            Switch(checked = autoQuality, enabled = !sharing && !captureBusy,
                                onCheckedChange = { autoQuality = it })
                        }
                        if (!autoQuality) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Choice("p", listOf(480,720,1080,1440,2160), height, !sharing && !captureBusy) { height = it }
                            Choice(" FPS", listOf(30,60), fps, !sharing && !captureBusy) { fps = it }
                        }
                        if (sharing) Text("Pare a transmissão para alterar a qualidade.")
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Segurar para falar")
                            Switch(checked = pushToTalk, onCheckedChange = {
                                pushToTalk = it
                                mic = false
                                Rtc.mic(false)
                            })
                        }
                        OutlinedButton(onClick = {
                            if (recording) Clip.stop() else {
                                Clip.pending = selectedTrack
                                saveClip.launch("LineVoz-${System.currentTimeMillis()}.mp4")
                            }
                        }, enabled = recording || selectedTrack != null) {
                            Text(if (recording) "Parar gravação" else "Gravar vídeo • ${names[focus] ?: if (local != null) "Minha tela" else names[videos.keys.firstOrNull()]}")
                        }
                        if (videos.isNotEmpty()) OutlinedButton(onClick = {
                            focus = focus ?: videos.keys.first()
                            options = false
                            cinema = true
                        }) { Text("Tela cheia") }

                        names.filterKeys { it != user?.uid }.forEach { (uid, name) ->
                            var level by remember(uid) { mutableStateOf(1f) }
                            Text("Volume • $name ${(level * 100).toInt()}%")
                            Slider(value = level, onValueChange = {
                                level = it
                                Rtc.volume(uid, it)
                            }, modifier = Modifier.widthIn(max = 280.dp))
                        }
                        Text("Diagnóstico de mídia", color = cyan)
                        Text(status, style = MaterialTheme.typography.bodySmall)
                        if (transmission.isNotBlank()) Text(transmission, color = crystal)
                        androidx.compose.foundation.text.selection.SelectionContainer {
                            Text(Rtc.diagnostics.collectAsState().value, color = crystal,
                                style = MaterialTheme.typography.bodySmall)
                        }
                      }
                    }
                )
            }

            if (msg.isNotBlank()) {

                Spacer(Modifier.height(8.dp))

                Text(
                    msg,
                    color = Color(0xFFFF9999),
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        SnackbarHost(notices, Modifier.align(Alignment.BottomCenter).padding(bottom = if (joined) 64.dp else 0.dp))
        if (joined) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
            .background(dark).padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                    Row(Modifier.widthIn(max = 440.dp).fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceEvenly) {
                        if (owner || bootstrap) {
                            TextButton(onClick = { admin = true }, modifier = Modifier.size(48.dp),
                                contentPadding = PaddingValues(0.dp)) { Text("ADM", color = orange) }
                        }
                        if (pushToTalk) {
                            Box(Modifier.size(48.dp).background(Color(0x18FFFFFF), CircleShape)
                                .pointerInput(Unit) {
                                    detectTapGestures(onPress = {
                                        mic = true
                                        Rtc.mic(true)
                                        try { tryAwaitRelease() } finally {
                                            mic = false
                                            Rtc.mic(false)
                                        }
                                    })
                                }, contentAlignment = Alignment.Center) {
                                Text("Falar", color = if (mic) cyan else crystal,
                                    style = MaterialTheme.typography.labelSmall)
                            }
                        } else Dock(
                            if (mic) "Mic" else "Mudo",
                            mic
                        ) {
                            mic = !mic
                            Rtc.mic(mic)
                        }

                        Dock(
                            if (sharing) "Parar" else "Tela",
                            sharing,
                            danger = sharing
                        ) {


                            if (sharing) {

                                Rtc.stopShare()

                                scope.launch {
                                    runCatching {
                                        Api.call("stopShare")
                                    }.onFailure {
                                        msg = it.message ?: "Falha"
                                    }
                                }

                            } else if (!captureBusy) {

                                captureBusy = true

                                try {
                                    capture.launch(
                                        getSystemService(
                                            MediaProjectionManager::class.java
                                        ).let { manager ->
                                            if (android.os.Build.VERSION.SDK_INT >= 34)
                                                manager.createScreenCaptureIntent(android.media.projection.MediaProjectionConfig.createConfigForDefaultDisplay())
                                            else manager.createScreenCaptureIntent()
                                        }
                                    )
                                } catch (e: Exception) {
                                    captureBusy = false
                                    msg = e.message ?: "Falha na captura"
                                }
                            }
                        }

                        Dock("Foco", focus != null) {

                            focus =
                                if (focus == null) {
                                    videos.keys.firstOrNull()
                                } else {
                                    null
                                }

                        }

                        Dock(if (recording) "REC" else "Ajustes", options, danger = recording) {
                            if (recording) {
                                Clip.stop()
                                return@Dock
                            }
                            options = !options
                        }

                        Dock(
                            "Sair",
                            false,
                            danger = true
                        ) {

                            if (!leaving) {

                                leaving = true
                                Rtc.leave()
                                stopService(Intent(this@MainActivity, LiveService::class.java))

                                scope.launch {

                                    try {
                                        Api.call("leaveRoom")
                                    } catch (_: Exception) {
                                    } finally {
                                        resetRoom()
                                        leaving = false
                                    }
                                }
                            }
                        }
                    }

            }
        }
        if (admin && (owner || bootstrap)) {

            AdminPanel(
                onClose = {

                    admin = false

                    scope.launch {
                        runCatching {
                            Api.call("ownerStatus")
                        }.onSuccess {
                            owner = it.optBoolean("isOwner")
                            bootstrap = it.optBoolean("canBootstrap")
                        }
                    }
                },
                onReset = {
                    resetRoom()
                }
            )
        }
    }

    @Composable
    private fun VideoSurface(track: VideoTrack) = key(track) {
        var rendered by remember { mutableStateOf(false) }

        var renderer by remember {
            mutableStateOf<SurfaceViewRenderer?>(null)
        }

        DisposableEffect(track) {

            onDispose {

                renderer?.let {
                    runCatching { track.removeSink(it) }
                    it.release()
                }
            }
        }

        AndroidView(
            factory = { context ->

                SurfaceViewRenderer(context).apply {

                    init(
                        Rtc.egl.eglBaseContext,
                        object : RendererCommon.RendererEvents {
                            override fun onFirstFrameRendered() { post { rendered = true } }
                            override fun onFrameResolutionChanged(w: Int, h: Int, rotation: Int) {}
                        }
                    )

                    setScalingType(
                        RendererCommon.ScalingType.SCALE_ASPECT_FIT
                    )

                    track.addSink(this)

                    renderer = this
                }
            },
            modifier = Modifier.fillMaxSize()
        )
        if (!rendered) Text("Aguardando imagem…", color = Color.White)
    }
}
