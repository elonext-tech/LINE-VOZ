package com.linevoz.com

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import org.webrtc.*

/** A local, video-only MP4. The picker grants write access to one document. */
object Clip {
    val active = MutableStateFlow(false)
    val message = MutableStateFlow("")
    var pending: VideoTrack? = null
    private var source: VideoTrack? = null
    private var sink: VideoSink? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    fun stop(track: VideoTrack? = source) {
        if (source !== track) return
        sink?.let { runCatching { source?.removeSink(it) } }
        sink = null
        source = null
    }

    fun start(context: Context, uri: Uri, track: VideoTrack) {
        if (active.value) return
        active.value = true
        message.value = "Preparando vídeo"
        source = track
        scope.launch {
            val size = CompletableDeferred<Pair<Int, Int>>()
            try {
                sink = VideoSink { size.complete(it.rotatedWidth to it.rotatedHeight) }
                track.addSink(sink!!)
                val (w, h) = withTimeout(6000) { size.await() }
                check(source === track)
                track.removeSink(sink!!)
                sink = null
                withContext(Dispatchers.IO) {
                    context.contentResolver.openFileDescriptor(uri, "rw")!!.use { file ->
                        val mux = MediaMuxer(file.fileDescriptor, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                        try {
                            val codec = MediaCodec.createEncoderByType("video/avc")
                            try {
                                val scale = minOf(1.0, 1280.0 / maxOf(w, h))
                                val format = MediaFormat.createVideoFormat("video/avc",
                                    (w * scale).toInt() / 2 * 2, (h * scale).toInt() / 2 * 2)
                                format.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                                format.setInteger(MediaFormat.KEY_BIT_RATE, 2500000)
                                format.setInteger(MediaFormat.KEY_FRAME_RATE, 30)
                                format.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2)
                                codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                                encode(codec, mux, track)
                            } finally { codec.release() }
                        } finally { mux.release() }
                    }
                }
                message.value = "Vídeo salvo"
            } catch (e: Exception) {
                message.value = "Falha ao gravar vídeo: ${e.message}"
            } finally {
                stop()
                active.value = false
            }
        }
    }

    private suspend fun encode(codec: MediaCodec, mux: MediaMuxer, track: VideoTrack) {
        val surface = codec.createInputSurface()
        val renderer = EglRenderer("Clip")
        try {
            renderer.init(Rtc.egl.eglBaseContext, EglBase.CONFIG_RECORDABLE, GlRectDrawer())
            renderer.createEglSurface(surface)
            renderer.setFpsReduction(30f)
            codec.start()
            withContext(Dispatchers.Main) {
                check(source === track)
                sink = renderer
                track.addSink(renderer)
                message.value = "Gravando vídeo localmente"
            }
            val info = MediaCodec.BufferInfo()
            var index = -1
            var end = 0L
            var samples = 0
            while (true) {
                if (end == 0L && withContext(Dispatchers.Main) { source == null }) {
                    codec.signalEndOfInputStream()
                    end = android.os.SystemClock.elapsedRealtime() + 5000
                }
                check(end == 0L || android.os.SystemClock.elapsedRealtime() < end)
                val i = codec.dequeueOutputBuffer(info, 30000)
                if (i == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    index = mux.addTrack(codec.outputFormat)
                    mux.start()
                } else if (i >= 0) {
                    if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                        mux.writeSampleData(index, codec.getOutputBuffer(i)!!, info)
                        samples++
                    }
                    codec.releaseOutputBuffer(i, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                }
            }
            check(samples > 0)
            mux.stop()
        } finally {
            withContext(Dispatchers.Main) { stop(track) }
            renderer.release()
            surface.release()
        }
    }
}
