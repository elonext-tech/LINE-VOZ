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
    private val received = mutableMapOf<String, VideoTrack>()
    private val voiceAt = mutableMapOf<String, Long>()
    private val peers = mutableMapOf<String, Peer>()

    private var meterJob: Job? = null
    private var job: Job? = null

    private var audio: AudioTrack? = null
    private var asrc: AudioSource? = null
    private var video: VideoTrack? = null
    private var vsrc: VideoSource? = null
    private var cap: ScreenCapturerAndroid? = null
    private var helper: SurfaceTextureHelper? = null

    private var me = ""
    private var maxHeight = 720
    private var fps = 30

    private fun publishVideos() {
        videos.value = received.filterKeys {
            it in activeShares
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

        asrc = factory.createAudioSource(MediaConstraints())
        audio = factory.createAudioTrack("voice", asrc)

        meterJob = scope.launch {
            while (isActive) {

                peers.values.toList().forEach { p ->

                    p.pc.getStats { report ->

                        scope.launch {

                            if (peers[p.uid] === p) {

                                for (stat in report.statsMap.values) {

                                    val m = stat.members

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
                            }
                        }
                    }
                }

                speaking.value = voiceAt.filterValues {
                    System.currentTimeMillis() - it < 500
                }.keys.toSet()

                delay(200)
            }
        }

        job = scope.launch {

            var heartbeat = 0L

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

                            member.getString("uid") to
                                member.optString("nome")
                        }

                    members.value =
                        memberNames.value.values.toList()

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

                    publishVideos()

                    (peers.keys - ids.toSet()).forEach {
                        peers.remove(it)?.close()
                        received.remove(it)
                    }

                    publishVideos()

                    ids.filter { it != me }.forEach { other ->

                        if (!peers.containsKey(other)) {

                            val peer = Peer(other)
                            peers[other] = peer

                            if (me < other) {
                                peer.offer()
                            }
                        }
                    }

                    val signals = r.getJSONArray("signals")
                    val ack = JSONArray()

                    for (i in 0 until signals.length()) {

                        val signal = signals.getJSONObject(i)

                        val peer =
                            peers[signal.getString("from")]
                                ?: continue

                        peer.receive(
                            signal.getString("type"),
                            signal.getJSONObject("data")
                        )

                        ack.put(signal.getString("id"))
                    }

                    if (ack.length() > 0) {

                        Api.call(
                            "ackSignals",
                            JSONObject().put("ids", ack)
                        )
                    }

                    status.value = "Sala conectada"

                } catch (e: CancellationException) {

                    throw e

                } catch (e: Exception) {

                    status.value =
                        e.message ?: "Falha de conexão"
                }

                delay(6000)
            }

            status.value = "Sessão encerrada"

            leave()

            app.stopService(
                Intent(app, LiveService::class.java)
            )
        }
    }

    fun mic(on: Boolean) {
        audio?.setEnabled(on)
    }

    fun startShare(
        data: Intent,
        height: Int,
        rate: Int
    ) {

        stopShare()

        maxHeight = height
        fps = rate

        val metrics = app.resources.displayMetrics

        val scale = minOf(
            1f,
            height.toFloat() /
                minOf(metrics.widthPixels, metrics.heightPixels)
        )

        val width =
            (metrics.widthPixels * scale).toInt() / 2 * 2

        val screenHeight =
            (metrics.heightPixels * scale).toInt() / 2 * 2

        vsrc = factory.createVideoSource(true)

        helper = SurfaceTextureHelper.create(
            "capture",
            egl.eglBaseContext
        )

        cap = ScreenCapturerAndroid(
            data,
            object : MediaProjection.Callback() {

                override fun onStop() {

                    scope.launch {

                        stopShare()

                        runCatching {
                            Api.call("stopShare")
                        }
                    }
                }
            }
        )

        cap!!.initialize(
            helper,
            app,
            vsrc!!.capturerObserver
        )

        cap!!.startCapture(width, screenHeight, rate)

        video = factory.createVideoTrack("screen", vsrc)

        sharing.value = true

        peers.values.forEach {
            it.attach()
        }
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

        video?.dispose()
        video = null

        vsrc?.dispose()
        vsrc = null

        sharing.value = false
    }

    fun leave() {

        meterJob?.cancel()
        meterJob = null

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

        videos.value = emptyMap()
        members.value = emptyList()
    }

    private class Peer(val uid: String) {

        var v: RtpSender? = null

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

                override fun onTrack(t: RtpTransceiver) {

                    val track = t.receiver.track()

                    if (track is VideoTrack) {

                        scope.launch {

                            received[uid] = track
                            publishVideos()
                        }
                    }
                }

                override fun onSignalingChange(
                    s: PeerConnection.SignalingState?
                ) {}

                override fun onIceConnectionChange(
                    s: PeerConnection.IceConnectionState?
                ) {}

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
                override fun onDataChannel(d: DataChannel?) {}
                override fun onRenegotiationNeeded() {}
            }
        )!!

        init {

            if (me < uid) {

                pc.addTransceiver(
                    MediaStreamTrack.MediaType.MEDIA_TYPE_AUDIO
                )

                pc.addTransceiver(
                    MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO
                )

                attach()
            }
        }

        fun attach() {

            pc.transceivers.forEach { t ->

                when (t.mediaType) {

                    MediaStreamTrack.MediaType.MEDIA_TYPE_AUDIO -> {

                        t.sender.setTrack(audio, false)
                    }

                    MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO -> {

                        v = t.sender

                        t.sender.setTrack(video, false)

                        val parameters = t.sender.parameters

                        parameters.encodings.forEach {

                            it.maxBitrateBps = when {

                                maxHeight >= 2160 -> 20000000

                                maxHeight >= 1440 -> 12000000

                                maxHeight >= 1080 -> 7000000

                                maxHeight >= 720 -> 4000000

                                else -> 1000000
                            }

                            it.maxFramerate = fps
                        }

                        t.sender.setParameters(parameters)
                    }

                    else -> Unit
                }
            }
        }

        private fun send(
            type: String,
            data: JSONObject
        ) {

            scope.launch {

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

        fun offer() {
            create(true)
        }

        private fun create(offer: Boolean) {

            val observer = object : Obs() {

                override fun onCreateSuccess(
                    d: SessionDescription?
                ) {

                    if (d == null) return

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

        fun receive(
            type: String,
            d: JSONObject
        ) {

            if (type == "ice") {

                val candidate = IceCandidate(
                    d.optString("sdpMid"),
                    d.optInt("sdpMLineIndex"),
                    d.getString("candidate")
                )

                if (remote) {

                    pc.addIceCandidate(candidate)

                } else {

                    ice.add(candidate)
                }

                return
            }

            if (type != "offer" && type != "answer") return

            pc.setRemoteDescription(

                object : Obs() {

                    override fun onSetSuccess() {

                        scope.launch {

                            remote = true

                            ice.forEach {
                                pc.addIceCandidate(it)
                            }

                            ice.clear()

                            attach()

                            if (type == "offer") {

                                create(false)
                            }
                        }
                    }
                },

                SessionDescription(
                    SessionDescription.Type.fromCanonicalForm(type),
                    d.getString("sdp")
                )
            )
        }

        fun close() {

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
