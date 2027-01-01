package de.pepesus.streamview

import android.content.Context
import android.net.Uri
import android.view.SurfaceView
import androidx.annotation.OptIn
import androidx.media3.common.*
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory

@OptIn(UnstableApi::class)
class Player(private val ctx: Context, val surface: SurfaceView, val changed: () -> Unit, val ended: () -> Unit, val cues: (List<androidx.media3.common.text.Cue>) -> Unit) {
    private var x: ExoPlayer? = null
    private var buf = ""
    var url = ""; private set
    private var ua = ""; private var live = true; private var hls = false; private var alt: String? = null
    private var tries = 0
    var error = ""; private set
    var buffering = false; private set
    private var pausedAt = 0L
    /** Live-Stream kommt trotz neuer Versuche nicht in Gang. */
    var onStuck: () -> Unit = {}
    val playing get() = x?.playWhenReady == true
    val position get() = x?.currentPosition ?: 0
    val duration get() = x?.duration?.takeIf { it != C.TIME_UNSET && it > 0 } ?: 0
    val seekable get() = x?.isCurrentMediaItemSeekable == true && duration > 0
    val video: Format? get() = x?.videoFormat
    val audio: Format? get() = x?.audioFormat
    val size get() = x?.videoSize ?: VideoSize.UNKNOWN

    private val retry = Runnable { start(if (live) 0 else lastPos) }
    private var lastPos = 0L

    private fun make(): ExoPlayer {
        val b = Core.str("buffer", "Normal")
        val (min, max, st, re) = when (b) { "Klein (schnelles Zappen)" -> listOf(4000, 12000, 500, 1000); "Groß (wackelige Leitung)" -> listOf(30000, 60000, 4000, 6000); else -> listOf(12000, 30000, 1000, 2500) }
        val rf = DefaultRenderersFactory(ctx).setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON).setEnableDecoderFallback(true)
        val p = ExoPlayer.Builder(ctx, rf).setLoadControl(DefaultLoadControl.Builder().setBufferDurationsMs(min, max, st, re).setPrioritizeTimeOverSizeThresholds(false).build()).build()
        p.setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true)
        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon().setPreferredAudioLanguages("de", "deu", "ger").setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build()
        p.setVideoSurfaceView(surface)
        p.addListener(object : androidx.media3.common.Player.Listener {
            override fun onPlaybackStateChanged(s: Int) {
                buffering = s == androidx.media3.common.Player.STATE_BUFFERING
                if (s == androidx.media3.common.Player.STATE_READY) { error = "" ; Core.ui.postDelayed(stable, 8000) }
                if (s == androidx.media3.common.Player.STATE_ENDED) if (live) again() else ended()
                changed()
            }
            override fun onPlayerError(e: PlaybackException) { Core.ui.removeCallbacks(stable); fail(e) }
            override fun onVideoSizeChanged(v: VideoSize) = changed()
            override fun onTracksChanged(t: Tracks) = changed()
            override fun onIsPlayingChanged(b: Boolean) = changed()
            override fun onCues(c: androidx.media3.common.text.CueGroup) = cues(c.cues)
        })
        buf = b; return p
    }
    private val stable = Runnable { tries = 0 }

    private fun fail(e: PlaybackException) {
        val p = x ?: return
        if (e.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) { p.seekToDefaultPosition(); p.prepare(); return }
        if (e.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED && !hls) { hls = true; start(0); return }
        val http = (generateSequence(e as Throwable?) { it.cause }.firstOrNull { it is androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException } as? androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException)?.responseCode
        if (p.currentPosition > 0) lastPos = p.currentPosition
        error = when {
            http == 401 || http == 403 -> "Zugriff verweigert (HTTP $http) – evtl. zu viele Verbindungen"
            http == 404 || http == 410 -> "Nicht verfügbar (HTTP $http)"
            http != null -> "Server meldet Fehler $http"
            e.errorCode in 2000..2999 -> "Keine Verbindung zum Stream"
            e.errorCode in 4000..4999 -> "Dieses Videoformat kann das Gerät nicht abspielen"
            e.errorCode in 5000..5999 -> "Tonausgabe fehlgeschlagen"
            else -> "Stream nicht lesbar"
        }
        // Manche Server liefern nur eines der beiden Formate aus: nach dem ersten Fehlversuch abwechseln
        val a = alt; if (a != null && tries >= 1) { alt = url; url = a; hls = a.contains(".m3u8") }
        if (e.errorCode !in 4000..4999) again() else if (live) Core.ui.post { onStuck() }
        changed()
    }
    private fun again() { if (tries++ < 8) { Core.ui.removeCallbacks(retry); Core.ui.postDelayed(retry, minOf(8000L, 600L * (1 shl minOf(tries, 4)))) }; if (live && tries == 3) Core.ui.post { onStuck() } }

    fun play(u: String, isLive: Boolean, agent: String, from: Long = 0, alternative: String? = null) {
        url = u; live = isLive; ua = agent; tries = 0; error = ""; alt = alternative; lastPos = from
        hls = u.substringBefore("?").endsWith(".m3u8") || u.contains("m3u8", true)
        start(from)
    }
    private fun start(from: Long) {
        if (dry) return
        Core.ui.removeCallbacks(retry); Core.ui.removeCallbacks(stable)
        if (x != null && buf != Core.str("buffer", "Normal")) { x!!.release(); x = null }
        val p = x ?: make().also { x = it }
        val ds = DefaultHttpDataSource.Factory().setAllowCrossProtocolRedirects(true).setUserAgent(ua.ifBlank { Net.UA }).setConnectTimeoutMs(12000).setReadTimeoutMs(15000)
        val ex = DefaultExtractorsFactory().setTsExtractorFlags(DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES or DefaultTsPayloadReaderFactory.FLAG_DETECT_ACCESS_UNITS).setConstantBitrateSeekingEnabled(true)
        val mi = MediaItem.Builder().setUri(Uri.parse(url)).apply { if (hls) setMimeType(MimeTypes.APPLICATION_M3U8) }.build()
        p.setMediaSource(DefaultMediaSourceFactory(ds, ex).createMediaSource(mi), if (from > 0) from else C.TIME_UNSET)
        p.prepare(); p.playWhenReady = true; pausedAt = 0; buffering = true
    }
    fun toggle() { val p = x ?: return
        if (p.playWhenReady) { p.playWhenReady = false; pausedAt = System.currentTimeMillis() }
        else { if (live && System.currentTimeMillis() - pausedAt > 20000) start(0) else p.playWhenReady = true }
        changed() }
    fun seek(ms: Long) { x?.seekTo(ms.coerceIn(0, maxOf(0, duration - 1000))); changed() }
    fun stop() { Core.ui.removeCallbacks(retry); Core.ui.removeCallbacks(stable); x?.stop(); x?.clearMediaItems(); url = ""; error = ""; buffering = false }
    fun release() { stop(); x?.release(); x = null }

    class Track(val name: String, val on: Boolean, val pick: () -> Unit)
    fun tracks(type: Int): List<Track> { val p = x ?: return emptyList()
        return p.currentTracks.groups.filter { it.type == type }.flatMap { g -> (0 until g.length).filter { g.isTrackSupported(it, true) }.map { i ->
            val f = g.getTrackFormat(i); val lang = f.language?.takeIf { it != "und" }?.let { java.util.Locale.forLanguageTag(it).getDisplayLanguage(java.util.Locale.GERMAN) }
            Track(listOfNotNull(lang, f.label, codec(f)).filter { it.isNotBlank() }.distinct().joinToString(" · ").ifBlank { "Spur ${i + 1}" }, g.isTrackSelected(i)) {
                p.trackSelectionParameters = p.trackSelectionParameters.buildUpon().setTrackTypeDisabled(type, false).setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup, i)).build() } } } }
    fun subsOff() { x?.let { it.trackSelectionParameters = it.trackSelectionParameters.buildUpon().clearOverridesOfType(C.TRACK_TYPE_TEXT).setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build() } }

    companion object {
        /** nur fuer automatische Tests: nichts wirklich abspielen */
        var dry = false
        fun codec(f: Format?): String = when (f?.sampleMimeType) {
            MimeTypes.VIDEO_H264 -> "H.264"; MimeTypes.VIDEO_H265 -> "HEVC"; MimeTypes.VIDEO_MPEG2 -> "MPEG2"; MimeTypes.VIDEO_AV1 -> "AV1"; MimeTypes.VIDEO_DOLBY_VISION -> "Dolby Vision"; MimeTypes.VIDEO_VP9 -> "VP9"
            MimeTypes.AUDIO_AC3 -> "Dolby Digital"; MimeTypes.AUDIO_E_AC3 -> "Dolby Digital+"; MimeTypes.AUDIO_E_AC3_JOC -> "Dolby Atmos"; MimeTypes.AUDIO_AAC -> "AAC"; MimeTypes.AUDIO_MPEG_L2 -> "MP2"; MimeTypes.AUDIO_MPEG -> "MP3"; MimeTypes.AUDIO_DTS -> "DTS"; MimeTypes.AUDIO_DTS_HD -> "DTS-HD"
            null -> ""; else -> f.sampleMimeType!!.substringAfter("/").uppercase()
        }
    }
}
