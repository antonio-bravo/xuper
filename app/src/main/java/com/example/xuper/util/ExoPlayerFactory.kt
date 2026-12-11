package com.example.xuper.util

import android.app.UiModeManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.LoadControl
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.upstream.DefaultAllocator
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy

/**
 * Factory optimizado para crear instancias de ExoPlayer
 * Gestiona configuración de memoria, buffering y track selection
 */
object ExoPlayerFactory {

    fun isTvDevice(context: Context): Boolean {
        val uiModeManager = context.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
        val isTvMode = uiModeManager?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION
        val hasLeanback = context.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
        return isTvMode || hasLeanback
    }

    fun getMaxVideoSize(allow4k: Boolean): Pair<Int, Int> {
        return if (allow4k) 3840 to 2160 else 1920 to 1080
    }

    fun formatVideoQualityLabel(width: Int, height: Int, bitrate: Int): String {
        val resLabel = when {
            height >= 2160 || width >= 3840 -> "${height.takeIf { it > 0 } ?: 2160}p (4K)"
            height > 0 -> "${height}p"
            width > 0 -> "${width}w"
            else -> "Auto"
        }
        return if (bitrate > 0) {
            val mbps = bitrate / 1_000_000.0
            if (mbps >= 1.0) {
                String.format(java.util.Locale.US, "%s · %.1f Mbps", resLabel, mbps)
            } else {
                val kbps = bitrate / 1_000
                "$resLabel · ${kbps} kbps"
            }
        } else {
            resLabel
        }
    }

    /**
     * Crear una instancia optimizada de ExoPlayer sin retener referencias estáticas de Context.
     */
    fun createPlayer(context: Context): ExoPlayer {
        return createOptimizedPlayer(context.applicationContext)
    }

    /**
     * Crear ExoPlayer con configuración optimizada
     */
    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    private fun createOptimizedPlayer(context: Context): ExoPlayer {
        val defaultLang = context.resources.configuration.locales[0].language
        val (maxWidth, maxHeight) = getMaxVideoSize(allow4k = isTvDevice(context))

        // Track Selector optimizado para streaming
        val trackSelector = DefaultTrackSelector(context).apply {
            parameters = buildUponParameters()
                // Preferir calidad adaptativa
                .setAllowVideoMixedMimeTypeAdaptiveness(true)
                .setAllowAudioMixedMimeTypeAdaptiveness(true)
                // Permitir hasta 4K en Android TV y limitar a 1080p en móviles para ahorrar memoria
                .setMaxVideoSize(maxWidth, maxHeight)
                // Priorizar audio en el idioma del sistema
                .setPreferredAudioLanguage(defaultLang)
                .build()
        }

        // Load Control optimizado para IPTV/Streaming
        val loadControl = createOptimizedLoadControl()

        // Data Source Factory con headers customizados
        val dataSourceFactory = DefaultHttpDataSource.Factory()
            .setUserAgent("VLC/3.0.18 LibVLC/3.0.18 (Android; Mobile)")
            .setConnectTimeoutMs(15_000) // 15 segundos
            .setReadTimeoutMs(30_000)    // 30 segundos
            .setAllowCrossProtocolRedirects(true)

        // Media Source Factory con mayor tolerancia a errores transitorios de CDN
        val mediaSourceFactory = DefaultMediaSourceFactory(context)
            .setDataSourceFactory(dataSourceFactory)
            .setLoadErrorHandlingPolicy(DefaultLoadErrorHandlingPolicy(5))

        // Construir ExoPlayer
        return ExoPlayer.Builder(context)
            .setTrackSelector(trackSelector)
            .setLoadControl(loadControl)
            .setMediaSourceFactory(mediaSourceFactory)
            // Optimizaciones de renderizado
            .setVideoScalingMode(C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING)
            .setHandleAudioBecomingNoisy(true) // Pausar si desconectan audífonos
            .setWakeMode(C.WAKE_MODE_NETWORK) // Mantener CPU despierta
            .build().apply {
                // Configuraciones adicionales
                playWhenReady = false
                repeatMode = Player.REPEAT_MODE_OFF
            }
    }

    /**
     * Load Control optimizado para streaming en vivo
     */
    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    private fun createOptimizedLoadControl(): LoadControl {
        return DefaultLoadControl.Builder()
            .setAllocator(
                DefaultAllocator(
                    true, // Usar C.DEFAULT_BUFFER_SEGMENT_SIZE
                    C.DEFAULT_BUFFER_SEGMENT_SIZE
                )
            )
            // Buffer amplio para evitar microcortes en HLS en directo manteniendo inicio rápido
            .setBufferDurationsMs(
                12_000,  // minBufferMs - Mantener al menos 12s en buffer
                35_000,  // maxBufferMs - Máximo en memoria
                1_500,   // bufferForPlaybackMs - Inicio rápido (1.5s)
                3_000    // bufferForPlaybackAfterRebufferMs - Recuperación estable tras rebuffer
            )
            // Priorizar playback sobre buffering
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()
    }
}

/**
 * Extensiones para ExoPlayer
 */
object ExoPlayerExtensions {

    /**
     * Verificar si el player está buffering
     */
    fun ExoPlayer.isBuffering(): Boolean {
        return playbackState == Player.STATE_BUFFERING
    }

    /**
     * Verificar si el player está listo
     */
    fun ExoPlayer.isReady(): Boolean {
        return playbackState == Player.STATE_READY
    }

    /**
     * Obtener estado como string legible
     */
    fun ExoPlayer.getStateString(): String {
        return when (playbackState) {
            Player.STATE_IDLE -> "Idle"
            Player.STATE_BUFFERING -> "Buffering"
            Player.STATE_READY -> "Ready"
            Player.STATE_ENDED -> "Ended"
            else -> "Unknown"
        }
    }

    /**
     * Obtener información de la pista actual
     */
    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    fun ExoPlayer.getCurrentTrackInfo(): String {
        val format = videoFormat ?: return "No video"
        return "${format.width}x${format.height} @ ${format.frameRate}fps"
    }

    /**
     * Obtener velocidad de download estimada
     */
    fun ExoPlayer.getEstimatedBandwidth(): Long {
        // Requiere acceso al BandwidthMeter del TrackSelector
        // Por ahora retornar 0
        return 0L
    }
}
