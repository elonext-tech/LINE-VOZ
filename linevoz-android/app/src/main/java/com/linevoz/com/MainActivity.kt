package com.linevoz.com

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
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

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)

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
        TextButton(
            onClick = action,
            modifier = Modifier.size(44.dp),
            shape = CircleShape,
            contentPadding = PaddingValues(0.dp),
            colors = ButtonDefaults.textButtonColors(
                containerColor = Color(0x18FFFFFF),
                contentColor = when {
                    danger -> orange
                    active -> cyan
                    else -> crystal
                }
            )
        ) {
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1
            )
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

        var height by remember { mutableStateOf(720) }
        var fps by remember { mutableStateOf(30) }
        var mic by remember { mutableStateOf(true) }
        var options by remember { mutableStateOf(false) }

        var focus by remember {
            mutableStateOf<String?>(null)
        }

        var visible by remember { mutableStateOf(true) }
        var touch by remember { mutableStateOf(0) }
        var captureBusy by remember { mutableStateOf(false) }
        var leaving by remember { mutableStateOf(false) }

        val sharing by Rtc.sharing.collectAsState()
        val status by Rtc.status.collectAsState()
        val members by Rtc.members.collectAsState()
        val videos by Rtc.videos.collectAsState()
        val names by Rtc.memberNames.collectAsState()
        val speaking by Rtc.speaking.collectAsState()

        val compact = videos.isNotEmpty() || sharing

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
            mic = true
        }

        LaunchedEffect(user?.uid) {
            owner = false
            bootstrap = false
            admin = false

            if (user != null) {
                try {
                    val r = Api.call("ownerStatus")
                    owner = r.optBoolean("isOwner")
                    bootstrap = r.optBoolean("canBootstrap")
                } catch (e: Exception) {
                    msg = e.message ?: "Falha ao verificar conta"
                }
            }
        }

        LaunchedEffect(compact, touch, options, admin) {
            visible = true

            if (compact && !options && !admin) {
                delay(3000)
                visible = false
            }
        }

        LaunchedEffect(videos.keys) {
            if (focus !in videos.keys) {
                focus = null
            }
        }

        LaunchedEffect(status) {
            if (status == "Sessão encerrada") {
                resetRoom()
                msg = "Sessão encerrada"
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

                } catch (e: Exception) {
                    msg = e.message ?: "Login falhou"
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
                    try {
                        Api.call("requestShare")

                        ContextCompat.startForegroundService(
                            this@MainActivity,
                            Intent(
                                this@MainActivity,
                                LiveService::class.java
                            )
                                .putExtra("projection", data)
                                .putExtra("height", height)
                                .putExtra("fps", fps)
                        )

                        msg = ""

                    } catch (e: Exception) {

                        msg = e.message ?: "Falha na captura"

                        runCatching {
                            Api.call("stopShare")
                        }

                    } finally {
                        captureBusy = false
                    }
                }

            } else {
                captureBusy = false
                msg = "Captura cancelada"
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = if (!joined) {
                Arrangement.Center
            } else {
                Arrangement.spacedBy(12.dp)
            }
        ) {

            if (!compact || visible || !joined) {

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

                if (
                    (owner || bootstrap) &&
                    !verifying &&
                    !entry
                ) {
                    TextButton(
                        onClick = { admin = true }
                    ) {
                        Text("Central ADM")
                    }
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
                    user?.email ?: "",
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
                                        e.message ?: "Falha de acesso"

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
                        containerColor = orange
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

                TextButton(
                    enabled = !verifying,
                    onClick = {

                        resetRoom()

                        auth.signOut()

                        GoogleSignIn.getClient(
                            this@MainActivity,
                            gso
                        ).signOut()

                        user = null
                        msg = ""
                        failed = 0
                    }
                ) {
                    Text("Sair da conta")
                }

            } else {

                if (visible || !compact) {
                    Text(
                        "${members.size}/8 • $status",
                        color = crystal,
                        style = MaterialTheme.typography.labelMedium
                    )
                }

                if (videos.isNotEmpty()) {

                    val selected = videos.filterKeys {
                        focus == null || it == focus
                    }

                    selected.forEach { (uid, track) ->

                        key(uid, track) {

                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(16f / 9f)
                                    .background(Color.Black)
                            ) {

                                VideoSurface(track)

                                Box(
                                    Modifier
                                        .fillMaxSize()
                                        .pointerInput(uid) {
                                            detectTapGestures(
                                                onTap = {
                                                    touch++
                                                    visible = true
                                                },
                                                onDoubleTap = {
                                                    focus =
                                                        if (focus == uid) {
                                                            null
                                                        } else {
                                                            uid
                                                        }

                                                    touch++
                                                }
                                            )
                                        }
                                )
                            }
                        }
                    }

                } else if (sharing) {

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp)
                            .clickable {
                                touch++
                                visible = true
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "Transmitindo sua tela",
                            color = orange
                        )
                    }
                }

                if (visible || !compact) {

                    BoxWithConstraints(
                        Modifier.fillMaxWidth()
                    ) {

                        val columns =
                            if (maxWidth > 600.dp) 4 else 2

                        Column(
                            verticalArrangement =
                                Arrangement.spacedBy(10.dp)
                        ) {

                            names.entries.toList()
                                .chunked(columns)
                                .forEach { group ->

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement =
                                            Arrangement.spacedBy(10.dp)
                                    ) {

                                        group.forEach { (uid, name) ->

                                            val active = uid in speaking

                                            Column(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(112.dp)
                                                    .background(
                                                        Color(0x0FFFFFFF),
                                                        RoundedCornerShape(16.dp)
                                                    )
                                                    .border(
                                                        1.dp,
                                                        if (active) {
                                                            cyan
                                                        } else {
                                                            Color(0x15FFFFFF)
                                                        },
                                                        RoundedCornerShape(16.dp)
                                                    )
                                                    .padding(12.dp),
                                                horizontalAlignment =
                                                    Alignment.CenterHorizontally,
                                                verticalArrangement =
                                                    Arrangement.Center
                                            ) {

                                                Box(
                                                    Modifier
                                                        .size(44.dp)
                                                        .background(
                                                            Color(0xFF173B4C),
                                                            CircleShape
                                                        ),
                                                    contentAlignment =
                                                        Alignment.Center
                                                ) {

                                                    Text(
                                                        name.take(2).uppercase(),
                                                        color = crystal
                                                    )
                                                }

                                                Spacer(
                                                    Modifier.height(8.dp)
                                                )

                                                Text(
                                                    name,
                                                    color =
                                                        if (active) cyan
                                                        else crystal,
                                                    maxLines = 1,
                                                    overflow =
                                                        TextOverflow.Ellipsis
                                                )
                                            }
                                        }

                                        repeat(columns - group.size) {
                                            Spacer(
                                                Modifier.weight(1f)
                                            )
                                        }
                                    }
                                }
                        }
                    }

                    if (options) {

                        Text(
                            "Qualidade: ${height}p / $fps FPS"
                        )

                        listOf(
                            480, 720, 1080, 1440, 2160
                        ).forEach { h ->

                            OutlinedButton(
                                onClick = {
                                    height = h
                                    fps = if (h == 480) 30 else 60
                                },
                                enabled = !sharing && !captureBusy,
                                modifier = Modifier
                                    .widthIn(max = 280.dp)
                                    .fillMaxWidth()
                            ) {
                                Text("${h}p")
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement =
                            Arrangement.spacedBy(
                                6.dp,
                                Alignment.CenterHorizontally
                            )
                    ) {

                        Dock(
                            if (mic) "Mic" else "Mudo",
                            mic
                        ) {
                            mic = !mic
                            Rtc.mic(mic)
                            touch++
                        }

                        Dock(
                            if (sharing) "Parar" else "Tela",
                            sharing,
                            danger = sharing
                        ) {

                            touch++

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
                                        ).createScreenCaptureIntent()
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

                            touch++
                        }

                        Dock("Opções", options) {
                            options = !options
                            touch++
                        }

                        Dock(
                            "Sair",
                            false,
                            danger = true
                        ) {

                            if (!leaving) {

                                leaving = true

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

                } else {

                    Row(
                        horizontalArrangement =
                            Arrangement.spacedBy(8.dp)
                    ) {

                        Dock("Menu", false) {
                            touch++
                            visible = true
                        }

                        if (sharing) {

                            Dock(
                                "Parar",
                                true,
                                danger = true
                            ) {

                                Rtc.stopShare()

                                scope.launch {
                                    runCatching {
                                        Api.call("stopShare")
                                    }
                                }
                            }
                        }
                    }
                }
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
    private fun VideoSurface(track: VideoTrack) {

        var renderer by remember {
            mutableStateOf<SurfaceViewRenderer?>(null)
        }

        DisposableEffect(track) {

            onDispose {

                renderer?.let {
                    track.removeSink(it)
                    it.release()
                }
            }
        }

        AndroidView(
            factory = { context ->

                SurfaceViewRenderer(context).apply {

                    init(
                        Rtc.egl.eglBaseContext,
                        null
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
    }
}
