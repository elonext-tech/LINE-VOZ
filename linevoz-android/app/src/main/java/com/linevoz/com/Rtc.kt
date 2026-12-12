package com.linevoz.com

import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjection
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.*
import org.webrtc.*
import org.webrtc.audio.JavaAudioDeviceModule

object Rtc {

    val egl by lazy { EglBase.create() }

    private lateinit var factory: PeerConnectionFactory
    private lateinit var app: Context

    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.Main.immediate
    )

    val speaking = MutableStateFlow<Set<String>>(emptySet())
    val memberNames = MutableStateFlow<Map<String, String>>(emptyMap())
    val status = MutableStateFlow("")
    val videos = MutableStateFlow<Map<String, VideoTrack>>(emptyMap())
    val members = MutableStateFlow<List<String>>(emptyList())
    val sharing = MutableStateFlow(false)

    private var activeShares = emptySet<String>()
    val muted = MutableStateFlow<Set<String>>(emptySet())
    val connection = MutableStateFlow<Map<String, String>>(emptyMap())
    val transmission = MutableStateFlow("")
    val diagnostics = MutableStateFlow("")
    val local = MutableStateFlow<VideoTrack?>(null)

    fun toggleVoice(uid: String) {
        val off = uid !in muted.value
        muted.value = if (off) muted.value + uid else muted.value - uid
        peers[uid]?.remoteAudio?.setEnabled(!off)
    }
    private val received = mutableMapOf<String, VideoTrack>()
    private val voiceAt = mutableMapOf<String, Long>()
    private val peers = mutableMapOf<String, Peer>()

    private val volumes = mutableMapOf<String, Double>()
    fun volume(uid: String, level: Float) {
        volumes[uid] = level.toDouble()
        peers[uid]?.remoteAudio?.setVolume(level.toDouble())
    }

    private var selected: String? = null
    fun select(uid: String?) {
        selected = uid
        peers.values.forEach { it.notifySelection() }
    }

    private var meterJob: Job? = null
    private var job: Job? = null

    private var audio: AudioTrack? = null
    private var asrc: AudioSource? = null
    private var video: VideoTrack? = null
    private var vsrc: VideoSource? = null
    private val sourceFrames = java.util.concurrent.atomic.AtomicLong()
    private val sourceProbe = VideoSink { sourceFrames.incrementAndGet() }
    private var captureStarted = 0L
    private var captureError = ""
    private var cap: ScreenCapturerAndroid? = null
    private var helper: SurfaceTextureHelper? = null

    private var me = ""
    private var maxHeight = 720
    private var fps = 30

    private fun publishVideos() {
        videos.value = received.filterKeys {
            peers[it]?.hasFrames == true
        }
    }

    fun init(c: Context) {
        if (::factory.isInitialized) return

        app = c.applicationContext

        PeerConnectionFactory.initialize(
            PeerConnectionFactory.InitializationOptions
                .builder(app)
                .createInitializationOptions()
        )

        val adm = JavaAudioDeviceModule
            .builder(app)
            .createAudioDeviceModule()

        factory = PeerConnectionFactory.builder()
            .setAudioDeviceModule(adm)
            .setVideoEncoderFactory(
                DefaultVideoEncoderFactory(
                    egl.eglBaseContext,
                    true,
                    true
                )
            )
            .setVideoDecoderFactory(
                DefaultVideoDecoderFactory(
                    egl.eglBaseContext
                )
            )
            .createPeerConnectionFactory()

        adm.release()
    }

    fun join(uid: String, expires: Long) {

        leave()
        me = uid
        status.value = "Conectando"

        asrc = factory.createAudioSource(MediaConstraints().apply {
            optional.add(MediaConstraints.KeyValuePair("googEchoCancellation", "true"))
            optional.add(MediaConstraints.KeyValuePair("googNoiseSuppression", "true"))
        })
        audio = factory.createAudioTrack("voice", asrc)

        // Negotiate a real sender even when screen consent comes much later.
        // No projection or frames exist until LiveService receives consent.
        prepareVideo()
        meterJob = scope.launch {
            var lastLog = 0L
            while (isActive) {

                peers.values.toList().forEach { p ->

                    p.pc.getStats { report ->

                        scope.launch {

                            if (peers[p.uid] === p) {

                                val metrics = mutableListOf("ICE=${p.pc.iceConnectionState()}", p.senderState())
                                var sent = 0L
                                var encoded = 0L
                                var bytes = 0L
                                for (stat in report.statsMap.values) {

                                    val m = stat.members

                                    if (m["kind"] == "video" || m["mediaType"] == "video") {
                                        if (stat.type == "outbound-rtp") {
                                            sent += (m["framesSent"] as? Number)?.toLong() ?: 0
                                            encoded += (m["framesEncoded"] as? Number)?.toLong() ?: 0
                                            bytes += (m["bytesSent"] as? Number)?.toLong() ?: 0
                                            report.statsMap[m["codecId"] as? String]?.members?.get("mimeType")?.let {
                                                metrics.add("codec=$it")
                                            }
                                        }
                                        listOf("frameWidth","frameHeight","encoderImplementation","framesEncoded","framesSent","framesReceived","framesDecoded",
                                            "bytesSent","bytesReceived","packetsLost","framesPerSecond").forEach { key ->
                                            m[key]?.let { metrics.add("$key=$it") }
                                        }
                                    }

                                    if (stat.type == "candidate-pair" && m["nominated"] == true) {
                                        (m["currentRoundTripTime"] as? Number)?.let {
                                            p.rtt = (it.toDouble() * 1000).toInt()
                                        }
                                    }
                                    val level =
                                        (m["audioLevel"] as? Number)
                                            ?.toDouble() ?: 0.0

                                    if (level > .035) {

                                        if (
                                            stat.type == "inbound-rtp" &&
                                            m["kind"] == "audio"
                                        ) {
                                            voiceAt[p.uid] =
                                                System.currentTimeMillis()
                                        }

                                        if (
                                            stat.type == "media-source" &&
                                            m["kind"] == "audio" &&
                                            audio?.enabled() == true
                                        ) {
                                            voiceAt[me] =
                                                System.currentTimeMillis()
                                        }
                                    }
                                }
                                p.stats = metrics.joinToString(" ")
                                p.updateProgress(sent, encoded, bytes)
                            }
                        }
                    }
                }
                connection.value = peers.mapValues { (_, peer) ->
                    when {
                        !peer.connected -> "Reconectando"
                        System.currentTimeMillis() - peer.lastFrame > 15000 -> "Sem quadros"
                        else -> "Conectado"
                    }
                }
                val captured = cap?.numCapturedFrames ?: 0L
                val source = sourceFrames.get()
                if (cap != null && source > 0) local.value = video
                val now = android.os.SystemClock.elapsedRealtime()
                val capture = "framesCaptured=$captured sourceFrames=$source"
                val stage = when {
                    cap == null -> captureError
                    captured == 0L -> "Aguardando a projeção do Android"
                    source == 0L -> "Aguardando quadros na faixa local"
                    peers.isEmpty() -> "Prévia local sem destinatários"
                    else -> "${peers.values.count { it.sending(now) }}/${peers.size} destinos com envio recente"
                }
                transmission.value = stage
                diagnostics.value = "$stage\n$capture" + peers.values.joinToString("") {
                    "\n${memberNames.value[it.uid] ?: "Jogador"} • ${it.stats}"
                }
                if (cap != null && now - lastLog >= 3000) {
                    lastLog = now
                    android.util.Log.i("LineVozRTC", "$capture elapsedMs=${now-captureStarted}")
                    peers.values.forEachIndexed { i, peer ->
                        android.util.Log.i("LineVozRTC", "peer=$i ${peer.stats}")
                    }
                }
                speaking.value = voiceAt.filterValues {
                    System.currentTimeMillis() - it < 500
                }.keys.toSet()

                delay(400)
            }
        }

        job = scope.launch {

            var heartbeat = 0L
            var failures = 0
            val seen = mutableSetOf<String>()

            while (
                isActive &&
                System.currentTimeMillis() < expires
            ) {

                try {

                    if (
                        System.currentTimeMillis() -
                        heartbeat > 30000
                    ) {
                        Api.call("heartbeat")
                        heartbeat = System.currentTimeMillis()
                    }

                    val r = Api.call("roomState")
                    val a = r.getJSONArray("members")

                    val ids = (0 until a.length()).map {
                        a.getJSONObject(it).getString("uid")
                    }

                    memberNames.value =
                        (0 until a.length()).associate {

                            val member = a.getJSONObject(it)

                            member.getString("uid") to (
                                listOf("nome","displayName","name").map { key -> member.optString(key).trim() }
                                    .firstOrNull { it.isNotEmpty() && it != "null" && '@' !in it }
                                    ?: "Jogador ${it + 1}")
                        }

                    members.value =
                        memberNames.value.values.toList()

                    val oldCount = peers.size
                    val previous = activeShares
                    activeShares =
                        (0 until a.length())
                            .filter {
                                a.getJSONObject(it)
                                    .optBoolean("sharing")
                            }
                            .map {
                                a.getJSONObject(it)
                                    .getString("uid")
                            }
                            .toSet()

                    for (p in peers.values) {
                        if (p.uid !in activeShares && (p.uid in previous ||
                            System.currentTimeMillis() - p.lastFrame > 15000)) p.hasFrames = false
                    }
                    (peers.keys - ids.toSet()).forEach {
                        peers.remove(it)?.close()
                        received.remove(it)
                    }

                    publishVideos()

                    ids.filter { it != me }.forEach { other ->

                        if (!peers.containsKey(other)) {

                            val peer = Peer(other)
                            peers[other] = peer

                        }
                        if (me < other) peers[other]?.connect()
                    }

                    if (oldCount != peers.size) {
                        if ((oldCount >= 3) != (peers.size >= 3)) resizeCapture()
                        peers.values.forEach { it.quality(); it.notifySelection() }
                    }
                    val signals = r.getJSONArray("signals")
                    val ack = JSONArray()

                    for (i in 0 until signals.length()) {

                        val signal = signals.optJSONObject(i) ?: continue
                        val id = signal.optString("id").takeIf { it.isNotBlank() } ?: continue
                        if (id in seen) { ack.put(id); continue }

                        val peer =
                            peers[signal.optString("from")]
                                ?: continue

                        peer.receive(
                            signal.optString("type"),
                            signal.optJSONObject("data") ?: continue
                        )

                        seen.add(id)
                        ack.put(id)
                    }

                    if (ack.length() > 0) {

                        Api.call(
                            "ackSignals",
                            JSONObject().put("ids", ack)
                        )
                    }

                    seen.clear()
                    failures = 0
                    val connected = peers.values.count { it.connected }
                    val latency = peers.values.filter { it.connected }.mapNotNull { it.rtt }.maxOrNull()
                    status.value = "Mídia $connected/${peers.size} • ${videos.value.size} vídeos recebidos" +
                        (latency?.let { " • RTT máximo $it ms" } ?: "") +
                        if (peers.values.any { !it.connected && it.age() > 20000 }) " • Reconectando (NAT/STUN)" else ""

                } catch (e: CancellationException) {

                    throw e

                } catch (e: ApiError) {
                    if (e.status == 401 || e.status == 403) break
                    failures++
                    status.value = e.message.orEmpty()
                } catch (e: Exception) {

                    failures++
                    status.value =
                        e.message ?: "Falha de conexão"
                }

                delay(when {
                    failures > 0 -> minOf(30000L, 1500L shl minOf(failures, 5))
                    peers.values.any { !it.connected && it.age() < 20000 } -> 1500L
                    Api.calls.get() >= 95000 -> 15000L
                    Api.calls.get() >= 85000 -> 10000L
                    else -> 6000L
                })
            }

            Api.session = ""
            status.value = "Sessão encerrada"

            leave()

            app.stopService(
                Intent(app, LiveService::class.java)
            )
        }
    }

    fun micEnabled() = audio?.enabled() ?: true

    fun mic(on: Boolean) {
        audio?.setEnabled(on)
    }

    fun startShare(
        data: Intent,
        height: Int,
        rate: Int
    ) {

        if (cap != null) stopShare()
        captureError = ""
        prepareVideo()
        maxHeight = height
        fps = rate

        val (width, screenHeight) = captureSize()
        setupCapture(data, width, screenHeight, rate)
    }

    private fun captureSize(): Pair<Int, Int> {
        val metrics = android.util.DisplayMetrics()
        val manager = app.getSystemService(android.view.WindowManager::class.java)
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            val bounds = manager.maximumWindowMetrics.bounds
            metrics.widthPixels = bounds.width()
            metrics.heightPixels = bounds.height()
        } else {
            @Suppress("DEPRECATION")
            manager.defaultDisplay.getRealMetrics(metrics)
        }

        // Keep tall phones inside the encoder's landscape or portrait envelope.
        val limit = if (peers.size >= 3) minOf(720, maxHeight) else maxHeight
        val scale = minOf(1f,
            limit.toFloat() / minOf(metrics.widthPixels, metrics.heightPixels),
            limit * 16f / 9f / maxOf(metrics.widthPixels, metrics.heightPixels)
        )

        val width =
            (metrics.widthPixels * scale).toInt() / 2 * 2

        val screenHeight =
            (metrics.heightPixels * scale).toInt() / 2 * 2

        return width to screenHeight
    }

    fun resizeCapture() {
        val capture = cap ?: return
        val (w, h) = captureSize()
        runCatching {
            vsrc?.adaptOutputFormat(w, h, fps)
            capture.changeCaptureFormat(w, h, fps)
        }
            .onFailure { status.value = "Não foi possível ajustar a orientação" }
    }

    private fun prepareVideo() {
        if (video != null) return
        vsrc = factory.createVideoSource(true)
        video = factory.createVideoTrack("screen", vsrc).apply { addSink(sourceProbe) }
    }

    fun reportCaptureError(error: Exception) {
        captureError = "Falha na captura • ${error.javaClass.simpleName}"
        android.util.Log.e("LineVozRTC", captureError)
    }

    private fun setupCapture(data: Intent, width: Int, screenHeight: Int, rate: Int) {

        helper = SurfaceTextureHelper.create(
            "capture",
            egl.eglBaseContext
        )

        lateinit var current: ScreenCapturerAndroid
        current = ScreenCapturerAndroid(
            data,
            object : MediaProjection.Callback() {

                override fun onStop() {

                    scope.launch {

                        if (cap !== current) return@launch
                        stopShare()

                        runCatching {
                            Api.call("stopShare")
                        }
                    }
                }
            }
        )

        cap = current
        cap!!.initialize(
            helper,
            app,
            vsrc!!.capturerObserver
        )

        captureStarted = android.os.SystemClock.elapsedRealtime()
        sourceFrames.set(0)
        peers.values.forEach { it.bindVideo() }
        android.util.Log.i("LineVozRTC", "projection ${width}x$screenHeight fps=$rate")
        // ScreenCapturerAndroid ignores the rate argument. Limit frames at the source too.
        vsrc!!.adaptOutputFormat(width, screenHeight, rate)
        cap!!.startCapture(width, screenHeight, rate)

        sharing.value = true
    }

    fun stopShare() {

        peers.values.forEach {
            it.v?.setTrack(null, false)
        }

        val oldCapture = cap
        cap = null

        runCatching { oldCapture?.stopCapture() }
        runCatching { oldCapture?.dispose() }

        helper?.dispose()
        helper = null

        video?.let { Clip.stop(it) }
        local.value = null
        video?.removeSink(sourceProbe)
        sourceFrames.set(0)
        transmission.value = ""
        video?.dispose()
        video = null

        vsrc?.dispose()
        vsrc = null

        sharing.value = false
    }

    fun leave() {
        Clip.stop()
        Clip.pending = null

        meterJob?.cancel()
        meterJob = null

        volumes.clear()
        selected = null
        muted.value = emptySet()
        voiceAt.clear()
        speaking.value = emptySet()

        received.clear()
        activeShares = emptySet()
        memberNames.value = emptyMap()

        job?.cancel()
        job = null

        stopShare()

        peers.values.forEach {
            it.close()
        }

        peers.clear()

        audio?.dispose()
        audio = null

        asrc?.dispose()
        asrc = null

        connection.value = emptyMap()
        captureError = ""
        diagnostics.value = ""
        videos.value = emptyMap()
        members.value = emptyList()
    }

    private class Peer(val uid: String) {

        var v: RtpSender? = null
        var remoteAudio: AudioTrack? = null
        var stats = ""
        private var observed: VideoTrack? = null
        private val probe = object : VideoSink {
            private var next = 0L
            override fun onFrame(frame: VideoFrame) {
                val now = android.os.SystemClock.elapsedRealtime()
                if (now < next) return
                next = now + 500
                scope.launch {
                    if (peers[uid] !== this@Peer) return@launch
                    lastFrame = System.currentTimeMillis()
                    if (!hasFrames) {
                        hasFrames = true
                        publishVideos()
                    }
                }
            }
        }
        var lastFrame = 0L
        var hasFrames = false
        private val created = System.currentTimeMillis()
        fun age() = System.currentTimeMillis() - created
        var rtt: Int? = null
        private var channel: DataChannel? = null
        private var thumb = false
        fun notifySelection() {
            val ch = channel ?: return
            if (ch.state() != DataChannel.State.OPEN) return
            val mode = if ((selected == null && videos.value.size + (if (local.value != null) 1 else 0) < 4) || selected == uid) "full" else "thumb"
            ch.send(DataChannel.Buffer(java.nio.ByteBuffer.wrap(mode.toByteArray()), false))
        }

        private fun control(ch: DataChannel) {
            if (ch.label() != "linevoz-view" || channel != null) return
            channel = ch
            ch.registerObserver(object : DataChannel.Observer {
                override fun onBufferedAmountChange(previousAmount: Long) {}
                override fun onStateChange() {
                    scope.launch { if (channel === ch) notifySelection() }
                }
                override fun onMessage(buffer: DataChannel.Buffer) {
                    if (buffer.binary || buffer.data.remaining() !in 4..5) return
                    val bytes = ByteArray(buffer.data.remaining())
                    buffer.data.get(bytes)
                    val mode = String(bytes)
                    if (mode != "thumb" && mode != "full") return
                    scope.launch {
                        if (channel === ch && thumb != (mode == "thumb")) {
                            thumb = mode == "thumb"
                            quality()
                        }
                    }
                }
            })
            notifySelection()
        }

        var connected = false
        private var lastAttempt = 0L
        private var channels: List<RtpTransceiver>? = null
        private var lastSdp = ""

        private val ice = mutableListOf<IceCandidate>()
        private var remote = false

        val pc = factory.createPeerConnection(

            PeerConnection.RTCConfiguration(
                listOf(
                    PeerConnection.IceServer.builder(
                        "stun:stun.l.google.com:19302"
                    ).createIceServer()
                )
            ).apply {

                sdpSemantics =
                    PeerConnection.SdpSemantics.UNIFIED_PLAN
            },

            object : PeerConnection.Observer {

                override fun onIceCandidate(c: IceCandidate) {

                    send(
                        "ice",
                        JSONObject()
                            .put("candidate", c.sdp)
                            .put("sdpMid", c.sdpMid)
                            .put("sdpMLineIndex", c.sdpMLineIndex)
                    )
                }

                // Receiver wrappers are owned by the cached transceivers below.
                override fun onTrack(t: RtpTransceiver) {}

                override fun onSignalingChange(
                    s: PeerConnection.SignalingState?
                ) {}

                override fun onIceConnectionChange(
                    s: PeerConnection.IceConnectionState?
                ) {
                    scope.launch {
                        if (connected) lastAttempt = System.currentTimeMillis()
                        connected = s == PeerConnection.IceConnectionState.CONNECTED ||
                            s == PeerConnection.IceConnectionState.COMPLETED
                    }
                }

                override fun onIceConnectionReceivingChange(
                    b: Boolean
                ) {}

                override fun onIceGatheringChange(
                    s: PeerConnection.IceGatheringState?
                ) {}

                override fun onIceCandidatesRemoved(
                    c: Array<out IceCandidate>?
                ) {}

                override fun onAddStream(s: MediaStream?) {}
                override fun onRemoveStream(s: MediaStream?) {}
                override fun onDataChannel(d: DataChannel?) {
                    if (d != null) scope.launch { if (peers[uid] === this@Peer) control(d) }
                }
                override fun onRenegotiationNeeded() {}
            }
        )!!

        init {

            if (me < uid) {

                pc.addTransceiver(
                    MediaStreamTrack.MediaType.MEDIA_TYPE_AUDIO
                )

                prepareVideo()
                pc.addTransceiver(requireNotNull(video))

                control(pc.createDataChannel("linevoz-view", DataChannel.Init()))
                attach()
            }
        }

        fun attach() {

            // getTransceivers() disposes the previous Java wrappers.
            if (me > uid && !remote) return
            val cached = channels ?: pc.transceivers.takeIf { it.isNotEmpty() }?.also { channels = it } ?: return
            cached.forEach { t ->
                if (!t.setDirection(RtpTransceiver.RtpTransceiverDirection.SEND_RECV)) status.value = "Falha na direção de mídia"

                when (t.mediaType) {

                    MediaStreamTrack.MediaType.MEDIA_TYPE_AUDIO -> {

                        remoteAudio = t.receiver.track() as? AudioTrack
                        remoteAudio?.setEnabled(uid !in muted.value)
                        remoteAudio?.setVolume(volumes[uid] ?: 1.0)
                        if (!t.sender.setTrack(audio, false)) status.value = "Falha ao associar áudio"
                    }

                    MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO -> {

                        v = t.sender

                        (t.receiver.track() as? VideoTrack)?.let {
                            if (observed !== it) {
                                observed?.removeSink(probe)
                                observed = it
                                hasFrames = false
                                it.addSink(probe)
                            }
                            received[uid] = it
                            publishVideos()
                        }
                        prepareVideo()
                        bindVideo()
                    }
                    else -> Unit
                }
            }
        }

        private var lastSent = 0L
        private var lastEncoded = 0L
        private var lastBytes = 0L
        private var advancedAt = 0L

        fun updateProgress(sent: Long, encoded: Long, bytes: Long) {
            if (cap != null && bytes > lastBytes && (sent > lastSent || encoded > lastEncoded))
                advancedAt = android.os.SystemClock.elapsedRealtime()
            lastSent = sent
            lastEncoded = encoded
            lastBytes = bytes
        }

        fun sending(now: Long) = advancedAt >= captureStarted && now - advancedAt < 5000 && connected

        fun senderState(): String {
            val t = channels?.firstOrNull { it.mediaType == MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO }
            return "SDP=${t?.currentDirection ?: "pendente"} track=${v?.track()?.enabled() == true}"
        }

        fun bindVideo() {
            val sender = v ?: return
            if (sender.track() !== video && !sender.setTrack(video, false)) {
                status.value = "Falha ao associar vídeo"
                android.util.Log.e("LineVozRTC", "setTrack failed")
                return
            }
            quality()
        }

        fun quality() {
            val sender = v ?: return
            val parameters = sender.parameters
            val count = peers.size.coerceAtLeast(1)
            val resolution = when {
                thumb -> 240
                count >= 4 -> minOf(720, maxHeight)
                else -> maxHeight
            }
            val bitrate = when {
                thumb -> 300000
                resolution >= 2160 -> 20000000
                resolution >= 1440 -> 12000000
                resolution >= 1080 -> 7000000
                resolution >= 720 -> 4000000
                else -> 1000000
            }
            parameters.encodings.forEach {
                it.maxBitrateBps = if (count > 1) minOf(bitrate, 8000000 / count) else bitrate
                it.maxFramerate = if (thumb) 10 else if (count >= 4) minOf(30, fps) else fps
                it.scaleResolutionDownBy = maxOf(1.0, captureSize().let { size -> minOf(size.first, size.second) }.toDouble() / resolution)
            }
            if (parameters.encodings.isNotEmpty() && !sender.setParameters(parameters)) status.value = "Qualidade indisponível"
        }

        private fun send(
            type: String,
            data: JSONObject
        ) {

            scope.launch {

                if (peers[uid] !== this@Peer) return@launch
                runCatching {

                    Api.call(
                        "signal",
                        JSONObject()
                            .put("to", uid)
                            .put("type", type)
                            .put("data", data)
                    )

                }.onFailure {

                    status.value =
                        it.message ?: "Falha de sinalização"
                }
            }
        }

        fun connect() {
            val now = System.currentTimeMillis()
            if (connected || now - lastAttempt < 16000) return
            if (lastAttempt != 0L) {
                remote = false
                pc.restartIce()
            }
            lastAttempt = now
            create(true)
        }

        private fun create(offer: Boolean) {

            val observer = object : Obs() {

                override fun onCreateSuccess(
                    d: SessionDescription?
                ) {

                    if (d == null) return

                    scope.launch {
                        if (peers[uid] !== this@Peer) return@launch
                        pc.setLocalDescription(

                        object : Obs() {

                            override fun onSetSuccess() {

                                send(
                                    if (offer) "offer" else "answer",
                                    JSONObject()
                                        .put("type", d.type.canonicalForm())
                                        .put("sdp", d.description)
                                )
                            }
                        },

                        d
                        )
                    }
                }
            }

            if (offer) {

                pc.createOffer(
                    observer,
                    MediaConstraints()
                )

            } else {

                pc.createAnswer(
                    observer,
                    MediaConstraints()
                )
            }
        }

        suspend fun receive(
            type: String,
            d: JSONObject
        ) {

            if (type == "ice") {
                if (d.optString("candidate").length !in 1..4096 || ice.size >= 128) return
                val candidate = IceCandidate(
                    d.optString("sdpMid"),
                    d.optInt("sdpMLineIndex"),
                    d.getString("candidate")
                )

                if (remote) {

                    if (!pc.addIceCandidate(candidate)) status.value = "Falha ICE"

                } else {

                    ice.add(candidate)
                }

                return
            }

            if (type != "offer" && type != "answer") return
            if ((type == "offer") != (uid < me)) return
            val sdp = d.optString("sdp")
            if (d.optString("type") != type || sdp.length !in 1..65536) return
            if (lastSdp == sdp) return
            if (type == "answer" && pc.signalingState() != PeerConnection.SignalingState.HAVE_LOCAL_OFFER) return

            // Only acknowledge an SDP after libwebrtc accepts it.
            val applied = CompletableDeferred<Unit>()
            pc.setRemoteDescription(
                object : Obs() {
                    override fun onSetSuccess() { applied.complete(Unit) }
                    override fun onSetFailure(e: String?) {
                        applied.completeExceptionally(IllegalStateException(e ?: "Erro SDP"))
                    }
                },
                SessionDescription(SessionDescription.Type.fromCanonicalForm(type), sdp)
            )
            check(withTimeoutOrNull(5000) { applied.await() } != null) { "Tempo esgotado no SDP" }
            lastSdp = sdp
            remote = true
            ice.forEach {
                if (!pc.addIceCandidate(it)) status.value = "Falha ICE"
            }
            ice.clear()
            attach()
            if (type == "offer") create(false)
        }

        fun close() {
            observed?.removeSink(probe)
            observed?.let { Clip.stop(it) }
            observed = null

            channel?.unregisterObserver()
            channel?.dispose()
            channel = null
            pc.close()
            pc.dispose()
        }
    }

    private open class Obs : SdpObserver {

        override fun onCreateSuccess(
            d: SessionDescription?
        ) {}

        override fun onSetSuccess() {}

        override fun onCreateFailure(e: String?) {

            status.value = e ?: "Erro SDP"
        }

        override fun onSetFailure(e: String?) {

            status.value = e ?: "Erro SDP"
        }
    }
}
