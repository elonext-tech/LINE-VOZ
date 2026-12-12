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
                    Modifier.fillMaxSize(),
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
        compact: Boolean,
        danger: Boolean = false,
        action: () -> Unit
    ) {

        TextButton(
            onClick = action,
            modifier = Modifier.size(
                if (compact) 44.dp else 52.dp
            ),
            shape = CircleShape,
            contentPadding = PaddingValues(0.dp),
            colors = ButtonDefaults.textButtonColors(
                containerColor = Color(0x12FFFFFF),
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

        val auth = FirebaseAuth.getInstance()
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

        var height by remember { mutableStateOf(720) }
        var fps by remember { mutableStateOf(30) }
        var mic by remember { mutableStateOf(true) }
        var options by remember { mutableStateOf(false) }
        var focus by remember { mutableStateOf<String?>(null) }

        val sharing by Rtc.sharing.collectAsState()
        val status by Rtc.status.collectAsState()
        val members by Rtc.members.collectAsState()
        val videos by Rtc.videos.collectAsState()
        val names by Rtc.memberNames.collectAsState()
        val speaking by Rtc.speaking.collectAsState()

        var visible by remember { mutableStateOf(true) }
        var touch by remember { mutableStateOf(0) }

        val compact = videos.isNotEmpty() || sharing

        LaunchedEffect(compact, touch, options) {

            visible = true

            if (compact && !options) {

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

                Api.session = ""

                joined = false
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

                runCatching {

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

                }.onFailure {

                    msg = it.message ?: "Login falhou"
                }
            }
        }

        val permissions = rememberLauncherForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions()
        ) {}

        val capture = rememberLauncherForActivityResult(
            ActivityResultContracts.StartActivityForResult()
        ) { result ->

            val data = result.data

            if (result.resultCode == RESULT_OK && data != null) {

                scope.launch {

                    runCatching {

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

                    }.onFailure {

                        msg = it.message ?: "Falha na captura"

                        runCatching {
                            Api.call("stopShare")
                        }
                    }
                }
            }
        }

        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(if (compact) 8.dp else 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {

            if (!compact || visible) {

                Text(
                    "LineVoz",
                    color = crystal,
                    style = MaterialTheme.typography.headlineLarge
                )
            }

            if (user == null) {

                Button(
                    onClick = {

                        login.launch(
                            GoogleSignIn.getClient(
                                this@MainActivity,
                                gso
                            ).signInIntent
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {

                    Text("Entrar com Google")
                }

            } else if (!joined) {

                Text(user?.email ?: "")

                RoomPin(
                    pass,
                    { pass = it },
                    verifying,
                    failed
                )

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
                                    Manifest.permission.RECORD_AUDIO,
                                    Manifest.permission.POST_NOTIFICATIONS
                                )
                            )

                            msg = "Autorize o microfone e toque novamente"

                        } else {

                            scope.launch {

                                verifying = true

                                runCatching {

                                    val r = Api.call(
                                        "joinRoom",
                                        JSONObject().put("password", pass)
                                    )

                                    Api.session = r.getString("session")

                                    ContextCompat.startForegroundService(
                                        this@MainActivity,
                                        Intent(
                                            this@MainActivity,
                                            LiveService::class.java
                                        )
                                    )

                                    Rtc.join(
                                        user!!.uid,
                                        r.getLong("endsAtMs")
                                    )

                                    joined = true

                                    pass = ""

                                    msg = ""

                                }.onFailure {

                                    failed++

                                    msg = it.message ?: "Falha de acesso"
                                }

                                verifying = false
                            }
                        }
                    },
                    enabled = pass.length == 4 && !verifying,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = orange
                    )
                ) {

                    Text(
                        if (verifying)
                            "Verificando..."
                        else
                            "Entrar na sala"
                    )
                }

                TextButton(
                    onClick = {

                        auth.signOut()

                        GoogleSignIn.getClient(
                            this@MainActivity,
                            gso
                        ).signOut()

                        user = null
                    }
                ) {

                    Text("Sair da conta")
                }

            } else {

                BoxWithConstraints(
                    Modifier.fillMaxWidth()
                ) {

                    val wide = maxWidth > 600.dp

                    Column(
                        verticalArrangement =
                            Arrangement.spacedBy(8.dp)
                    ) {

                        if (visible || !compact) {

                            Text(
                                "${members.size}/8 • $status",
                                color = crystal,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }

                        if (videos.isNotEmpty()) {

                            val selected = videos
                                .filterKeys {
                                    focus == null || it == focus
                                }
                                .entries.toList()

                            selected.chunked(
                                if (wide && focus == null) 2 else 1
                            ).forEach { group ->

                                Row(
                                    horizontalArrangement =
                                        Arrangement.spacedBy(6.dp)
                                ) {

                                    group.forEach { (uid, track) ->

                                        key(uid, track) {

                                            Box(
                                                Modifier
                                                    .weight(1f)
                                                    .aspectRatio(16f / 9f)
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
                                                                        if (focus == uid)
                                                                            null
                                                                        else
                                                                            uid

                                                                    touch++
                                                                }
                                                            )
                                                        }
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                        } else if (sharing) {

                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height(160.dp)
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

                            names.entries.toList()
                                .chunked(if (wide) 4 else 2)
                                .forEach { group ->

                                    Row(
                                        horizontalArrangement =
                                            Arrangement.spacedBy(6.dp)
                                    ) {

                                        group.forEach { (uid, name) ->

                                            val active = uid in speaking

                                            Box(
                                                Modifier
                                                    .weight(1f)
                                                    .border(
                                                        1.dp,
                                                        if (active)
                                                            cyan
                                                        else
                                                            Color(0x12FFFFFF),
                                                        RoundedCornerShape(24.dp)
                                                    )
                                                    .background(
                                                        Color(0x0AFFFFFF),
                                                        RoundedCornerShape(24.dp)
                                                    )
                                                    .padding(8.dp)
                                            ) {

                                                Text(
                                                    (if (active) "● " else "") + name,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    color = if (active)
                                                        cyan
                                                    else
                                                        crystal
                                                )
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
                                        enabled = !sharing
                                    ) {

                                        Text("${h}p")
                                    }
                                }
                            }

                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement =
                                    Arrangement.spacedBy(
                                        6.dp,
                                        Alignment.CenterHorizontally
                                    )
                            ) {

                                Dock(
                                    if (mic) "Mic" else "Mudo",
                                    mic,
                                    compact
                                ) {

                                    mic = !mic

                                    Rtc.mic(mic)

                                    touch++
                                }

                                Dock(
                                    if (sharing) "Parar" else "Tela",
                                    sharing,
                                    compact,
                                    danger = sharing
                                ) {

                                    touch++

                                    if (sharing) {

                                        Rtc.stopShare()

                                        scope.launch {

                                            runCatching {
                                                Api.call("stopShare")
                                            }
                                        }

                                    } else {

                                        capture.launch(
                                            getSystemService(
                                                MediaProjectionManager::class.java
                                            ).createScreenCaptureIntent()
                                        )
                                    }
                                }

                                Dock(
                                    "Foco",
                                    focus != null,
                                    compact
                                ) {

                                    focus =
                                        if (focus == null)
                                            videos.keys.firstOrNull()
                                        else
                                            null

                                    touch++
                                }

                                Dock(
                                    "Ajustes",
                                    options,
                                    compact
                                ) {

                                    options = !options

                                    touch++
                                }

                                Dock(
                                    "Sair",
                                    false,
                                    compact,
                                    danger = true
                                ) {

                                    Rtc.leave()

                                    stopService(
                                        Intent(
                                            this@MainActivity,
                                            LiveService::class.java
                                        )
                                    )

                                    scope.launch {

                                        runCatching {
                                            Api.call("leaveRoom")
                                        }

                                        Api.session = ""

                                        joined = false
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (msg.isNotBlank()) {

                Text(
                    msg,
                    color = Color(0xFFFF9999)
                )
            }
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
