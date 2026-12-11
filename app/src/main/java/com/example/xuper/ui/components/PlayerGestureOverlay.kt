package com.example.xuper.ui.components

import android.app.Activity
import android.content.Context
import android.media.AudioManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

object PlayerGestureMath {
    fun isLeftSide(x: Float, totalWidthPx: Float): Boolean {
        if (totalWidthPx <= 0f) return true
        return x < totalWidthPx / 2f
    }

    fun adjustBrightness(current: Float, deltaY: Float, heightPx: Float): Float {
        if (heightPx <= 0f) return current.coerceIn(0.01f, 1f)
        val normalized = if (current <= 0f) 0.5f else current
        return (normalized - (deltaY / heightPx)).coerceIn(0.01f, 1f)
    }

    fun adjustVolumeFraction(currentFraction: Float, deltaY: Float, heightPx: Float): Float {
        if (heightPx <= 0f) return currentFraction.coerceIn(0f, 1f)
        return (currentFraction - (deltaY / heightPx)).coerceIn(0f, 1f)
    }

    fun computeDiscreteVolume(fraction: Float, maxVolume: Int): Int {
        if (maxVolume <= 0) return 0
        return (fraction.coerceIn(0f, 1f) * maxVolume).roundToInt().coerceIn(0, maxVolume)
    }
}

private enum class GestureHudKind {
    BRIGHTNESS,
    VOLUME
}

@Composable
fun PlayerGestureOverlay(
    isTouchLocked: Boolean,
    isControllerVisible: Boolean,
    onToggleTouchLock: () -> Unit,
    onToggleControls: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onLongPress: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }

    var widthPx by remember { mutableFloatStateOf(0f) }
    var heightPx by remember { mutableFloatStateOf(0f) }

    var hudKind by remember { mutableStateOf<GestureHudKind?>(null) }
    var hudPercent by remember { mutableIntStateOf(0) }
    var showUnlockButton by remember(isTouchLocked) { mutableStateOf(isTouchLocked) }

    var activeBrightness by remember { mutableFloatStateOf(0.5f) }
    var activeVolumeFraction by remember { mutableFloatStateOf(0.5f) }
    var draggingLeft by remember { mutableStateOf(true) }

    LaunchedEffect(hudKind, hudPercent) {
        if (hudKind != null) {
            kotlinx.coroutines.delay(1100)
            hudKind = null
        }
    }

    LaunchedEffect(isTouchLocked, showUnlockButton) {
        if (isTouchLocked && showUnlockButton) {
            kotlinx.coroutines.delay(2600)
            showUnlockButton = false
        }
    }

    // Dejar libre la barra superior y los controles inferiores cuando el controlador está visible
    val topReserved = if (!isTouchLocked && isControllerVisible) 64.dp else 0.dp
    val bottomReserved = if (!isTouchLocked && isControllerVisible) 96.dp else 0.dp

    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = topReserved, bottom = bottomReserved)
                .onSizeChanged { size ->
                    widthPx = size.width.toFloat()
                    heightPx = size.height.toFloat()
                }
                .pointerInput(isTouchLocked) {
                    detectTapGestures(
                        onTap = {
                            if (isTouchLocked) {
                                showUnlockButton = !showUnlockButton
                            } else {
                                onToggleControls()
                            }
                        },
                        onDoubleTap = {
                            if (isTouchLocked) {
                                showUnlockButton = true
                            } else {
                                onTogglePlayPause()
                            }
                        },
                        onLongPress = {
                            if (isTouchLocked) {
                                showUnlockButton = true
                            } else {
                                onLongPress?.invoke()
                            }
                        }
                    )
                }
                .then(
                    if (isTouchLocked) {
                        Modifier
                    } else {
                        Modifier.pointerInput(audioManager, activity) {
                            detectVerticalDragGestures(
                                onDragStart = { offset ->
                                    draggingLeft = PlayerGestureMath.isLeftSide(offset.x, widthPx)
                                    if (draggingLeft) {
                                        val windowBrightness = activity?.window?.attributes?.screenBrightness ?: -1f
                                        activeBrightness = if (windowBrightness in 0.01f..1f) windowBrightness else 0.5f
                                    } else if (audioManager != null) {
                                        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                                        val curVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                                        activeVolumeFraction = curVol.toFloat() / maxVol.toFloat()
                                    }
                                },
                                onVerticalDrag = { _, dragAmount ->
                                    if (draggingLeft) {
                                        activeBrightness = PlayerGestureMath.adjustBrightness(
                                            current = activeBrightness,
                                            deltaY = dragAmount,
                                            heightPx = heightPx
                                        )
                                        activity?.window?.let { win ->
                                            val lp = win.attributes
                                            lp.screenBrightness = activeBrightness
                                            win.attributes = lp
                                        }
                                        hudKind = GestureHudKind.BRIGHTNESS
                                        hudPercent = (activeBrightness * 100f).roundToInt().coerceIn(1, 100)
                                    } else if (audioManager != null) {
                                        activeVolumeFraction = PlayerGestureMath.adjustVolumeFraction(
                                            currentFraction = activeVolumeFraction,
                                            deltaY = dragAmount,
                                            heightPx = heightPx
                                        )
                                        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                                        val targetVol = PlayerGestureMath.computeDiscreteVolume(activeVolumeFraction, maxVol)
                                        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, 0)
                                        hudKind = GestureHudKind.VOLUME
                                        hudPercent = (activeVolumeFraction * 100f).roundToInt().coerceIn(0, 100)
                                    }
                                }
                            )
                        }
                    }
                )
        )

        // HUD flotante de brillo o volumen
        AnimatedVisibility(
            visible = hudKind != null && !isTouchLocked,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = Color.Black.copy(alpha = 0.78f),
                contentColor = Color.White
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = if (hudKind == GestureHudKind.BRIGHTNESS) {
                            Icons.Default.Brightness6
                        } else {
                            Icons.AutoMirrored.Filled.VolumeUp
                        },
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column(horizontalAlignment = Alignment.Start) {
                        Text(
                            text = if (hudKind == GestureHudKind.BRIGHTNESS) "Brillo" else "Volumen",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.8f)
                        )
                        Text(
                            text = "$hudPercent%",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Botón flotante de desbloqueo cuando el bloqueo táctil está activo
        AnimatedVisibility(
            visible = isTouchLocked && showUnlockButton,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(16.dp)
        ) {
            Surface(
                onClick = onToggleTouchLock,
                shape = MaterialTheme.shapes.medium,
                color = Color.Black.copy(alpha = 0.82f),
                contentColor = Color.White
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Default.LockOpen, contentDescription = "Desbloquear pantalla", modifier = Modifier.size(18.dp))
                    Text("Desbloquear", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                }
            }
        }

        if (isTouchLocked && !showUnlockButton) {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = Color.Black.copy(alpha = 0.45f),
                contentColor = Color.White,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(16.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = "Pantalla bloqueada",
                    modifier = Modifier.padding(6.dp).size(14.dp)
                )
            }
        }
    }
}
