package com.chrittershomelab.aquarium.ui.components

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.chrittershomelab.aquarium.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.time.LocalTime
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Lightweight event bus for cross-screen Easter egg effects (fish food drop, milestone bubbles).
 * Purely in-memory UI state; never persisted to Room or included in backups/sync.
 */
object EasterEggEventBus {
    private val _bubbleEvent = MutableStateFlow<BubbleMilestoneEvent?>(null)
    val bubbleEvent: StateFlow<BubbleMilestoneEvent?> = _bubbleEvent.asStateFlow()

    private val _foodDropTrigger = MutableStateFlow(0L)
    val foodDropTrigger: StateFlow<Long> = _foodDropTrigger.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val deadZoneWarningKeys = mutableSetOf<String>()

    fun triggerMilestoneBubbles(message: String? = null) {
        _bubbleEvent.value = BubbleMilestoneEvent(id = System.nanoTime(), message = message)
    }

    fun clearBubbleEvent(id: Long) {
        if (_bubbleEvent.value?.id == id) {
            _bubbleEvent.value = null
        }
    }

    fun triggerFoodDrop() {
        _foodDropTrigger.value = System.nanoTime()
    }

    fun clearFoodDrop(id: Long) {
        if (_foodDropTrigger.value == id) {
            _foodDropTrigger.value = 0L
        }
    }

    fun postToast(message: String) {
        _toastMessage.value = message
    }

    fun consumeToast() {
        _toastMessage.value = null
    }

    /**
     * One-shot in-memory guard for the ecological dead zone warning so it doesn't spam
     * on recompositions or repeated visits within the same app session.
     */
    fun postDeadZoneWarningOnce(key: String) {
        if (deadZoneWarningKeys.add(key)) {
            _toastMessage.value = DEAD_ZONE_WARNING_MESSAGE
        }
    }

    const val DEAD_ZONE_WARNING_MESSAGE =
        "Warning: Approaching ecological dead zone. Water change advised."
    const val WELCOME_ABOARD_MESSAGE =
        "Welcome aboard, Captain. All systems online."
}

data class BubbleMilestoneEvent(
    val id: Long,
    val message: String? = null
)

/**
 * Safe audio helpers for Easter eggs.
 * Always guarded by the user's sound/alert preference and resilient to missing/unavailable audio.
 */
object EasterEggAudio {
    fun playFishFoodShaking(context: Context, enabled: Boolean) {
        if (!enabled) return
        val appContext = context.applicationContext
        runCatching {
            val player = MediaPlayer.create(appContext, R.raw.fish_food_shaking) ?: return
            player.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            player.setVolume(0.7f, 0.7f)
            player.setOnCompletionListener { mp ->
                runCatching { mp.release() }
            }
            player.setOnErrorListener { mp, _, _ ->
                runCatching { mp.release() }
                true
            }
            player.start()
        }
    }

    /**
     * Synthesizes a very soft, short glass-tap "tink" sound in memory so no extra audio asset is needed.
     */
    suspend fun playGlassTap(enabled: Boolean) {
        if (!enabled) return
        withContext(Dispatchers.Default) {
            runCatching {
                val sampleRate = 22050
                val durationSamples = (sampleRate * 0.065).toInt()
                val samples = ShortArray(durationSamples)
                for (i in 0 until durationSamples) {
                    val t = i.toDouble() / sampleRate
                    val env = exp(-t * 58.0)
                    val tone = sin(2.0 * PI * 1480.0 * t) * 0.6 + sin(2.0 * PI * 2760.0 * t) * 0.25
                    samples[i] = (tone * env * Short.MAX_VALUE * 0.16).toInt().toShort()
                }
                val bufferSize = samples.size * 2
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(bufferSize)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                track.write(samples, 0, samples.size)
                track.play()
                delay(110L)
                runCatching {
                    track.stop()
                    track.release()
                }
            }
        }
    }
}

/**
 * Returns true when local device time is between 00:00 and 03:59 inclusive.
 */
fun isMoonlightHourNow(): Boolean {
    val hour = LocalTime.now().hour
    return hour in 0..3
}

/**
 * Subtle deep-blue "moonlight LED" ambient tint mimicking an aquarium night light.
 * Non-interactive and low alpha to preserve WCAG-safe text legibility.
 */
@Composable
fun MoonlightAmbientOverlay(
    active: Boolean,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = active,
        enter = fadeIn(tween(600)),
        exit = fadeOut(tween(500)),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF1A43BF).copy(alpha = 0.20f),
                            Color(0xFF0A1E5E).copy(alpha = 0.14f),
                            Color(0xFF030B24).copy(alpha = 0.22f)
                        )
                    )
                )
        )
    }
}

/**
 * Lightweight radial water-ripple animation rendered at the tap coordinates.
 */
@Composable
fun GlassRippleOverlay(
    triggerId: Long,
    origin: Offset,
    modifier: Modifier = Modifier
) {
    val progress = remember { Animatable(0f) }

    LaunchedEffect(triggerId) {
        if (triggerId == 0L) return@LaunchedEffect
        progress.snapTo(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 900, easing = FastOutSlowInEasing)
        )
    }

    if (triggerId != 0L && progress.value > 0f && progress.value < 1f) {
        val p = progress.value
        Canvas(modifier = modifier.fillMaxSize()) {
            val baseColor = Color(0xFF5CD6E8)
            val rings = listOf(0f, 0.18f, 0.36f)
            rings.forEachIndexed { idx, delayOffset ->
                val ringP = ((p - delayOffset) / (1f - delayOffset)).coerceIn(0f, 1f)
                if (ringP > 0f) {
                    val radius = 14f + ringP * (180f + idx * 32f)
                    val alpha = (1f - ringP) * (0.48f - idx * 0.10f)
                    drawCircle(
                        color = baseColor.copy(alpha = alpha.coerceAtLeast(0f)),
                        radius = radius,
                        center = origin,
                        style = Stroke(width = (3.5f - idx * 0.8f) * (1f - ringP * 0.4f))
                    )
                }
            }
        }
    }
}

/**
 * Falling pinch of fish-flake particles with a small sprite fish swimming up to eat them.
 * Triggered by 7 consecutive taps on the AquaTrack logo within 3 seconds.
 */
@Composable
fun FishFoodDropOverlay(
    triggerId: Long,
    onFinished: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    if (triggerId == 0L) return

    val progress = remember(triggerId) { Animatable(0f) }
    val flakes = remember(triggerId) {
        val rng = Random(triggerId)
        List(16) { idx ->
            FlakeParticle(
                startXFraction = 0.24f + rng.nextFloat() * 0.52f,
                drift = (rng.nextFloat() - 0.5f) * 0.16f,
                speed = 0.65f + rng.nextFloat() * 0.55f,
                delay = (idx * 0.028f) + rng.nextFloat() * 0.05f,
                size = 3.5f + rng.nextFloat() * 4f,
                rotation = rng.nextFloat() * 360f,
                color = when (idx % 3) {
                    0 -> Color(0xFFD97706)
                    1 -> Color(0xFFB45309)
                    else -> Color(0xFF92400E)
                }
            )
        }
    }

    LaunchedEffect(triggerId) {
        progress.snapTo(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 3200, easing = LinearEasing)
        )
        onFinished(triggerId)
    }

    val p = progress.value
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        // Fish swims from bottom-right up toward the food cloud and fades out at the end.
        val fishAlpha = when {
            p < 0.12f -> p / 0.12f
            p > 0.82f -> (1f - p) / 0.18f
            else -> 1f
        }.coerceIn(0f, 1f)

        val fishT = ((p - 0.08f) / 0.72f).coerceIn(0f, 1f)
        val fishX = w * (0.92f - fishT * 0.56f + sin(fishT * PI * 3.0).toFloat() * 0.06f)
        val fishY = h * (0.78f - fishT * 0.42f + cos(fishT * PI * 2.5).toFloat() * 0.03f)

        // Draw falling flakes (disappear once fish reaches close range)
        flakes.forEach { flake ->
            val fp = ((p - flake.delay) / (flake.speed * 0.85f)).coerceIn(0f, 1f)
            if (fp in 0.001f..0.99f) {
                val fx = w * (flake.startXFraction + sin(fp * PI * 2.2 + flake.rotation).toFloat() * flake.drift * 0.5f)
                val fy = h * (0.04f + fp * 0.58f)
                val dx = fx - fishX
                val dy = fy - fishY
                val eaten = p > 0.25f && (dx * dx + dy * dy) < (64f * 64f)
                if (!eaten) {
                    val alpha = (1f - (fp * fp) * 0.65f).coerceIn(0f, 1f)
                    rotate(degrees = flake.rotation + fp * 140f, pivot = Offset(fx, fy)) {
                        drawRoundRect(
                            color = flake.color.copy(alpha = alpha),
                            topLeft = Offset(fx - flake.size, fy - flake.size * 0.55f),
                            size = androidx.compose.ui.geometry.Size(flake.size * 2f, flake.size * 1.1f),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(2f, 2f)
                        )
                    }
                }
            }
        }

        // Draw friendly little sprite fish
        if (fishAlpha > 0.02f) {
            val fishColor = Color(0xFF2EE6B8).copy(alpha = fishAlpha * 0.92f)
            val finColor = Color(0xFF5CD6E8).copy(alpha = fishAlpha * 0.82f)
            val bodyW = 28f
            val bodyH = 16f
            val tailWag = sin(p * PI * 18.0).toFloat() * 5f

            val tailPath = Path().apply {
                moveTo(fishX + bodyW * 0.65f, fishY)
                lineTo(fishX + bodyW * 1.35f, fishY - 12f + tailWag)
                lineTo(fishX + bodyW * 1.35f, fishY + 12f + tailWag)
                close()
            }
            drawPath(path = tailPath, color = finColor)

            drawOval(
                color = fishColor,
                topLeft = Offset(fishX - bodyW, fishY - bodyH),
                size = androidx.compose.ui.geometry.Size(bodyW * 2f, bodyH * 2f)
            )
            // Eye
            drawCircle(
                color = Color(0xFF07151A).copy(alpha = fishAlpha),
                radius = 3.2f,
                center = Offset(fishX - bodyW * 0.45f, fishY - bodyH * 0.2f)
            )
            drawCircle(
                color = Color.White.copy(alpha = fishAlpha * 0.85f),
                radius = 1.2f,
                center = Offset(fishX - bodyW * 0.50f, fishY - bodyH * 0.28f)
            )
        }
    }
}

private data class FlakeParticle(
    val startXFraction: Float,
    val drift: Float,
    val speed: Float,
    val delay: Float,
    val size: Float,
    val rotation: Float,
    val color: Color
)

/**
 * Lightweight rising-bubble celebration overlay (1.8 seconds, non-blocking).
 */
@Composable
fun MilestoneBubblesOverlay(
    event: BubbleMilestoneEvent?,
    onFinished: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    if (event == null) return

    val progress = remember(event.id) { Animatable(0f) }
    val bubbles = remember(event.id) {
        val rng = Random(event.id)
        List(24) { idx ->
            BubbleParticle(
                xFraction = 0.08f + rng.nextFloat() * 0.84f,
                speed = 0.65f + rng.nextFloat() * 0.45f,
                delay = rng.nextFloat() * 0.28f,
                radius = 6f + rng.nextFloat() * 14f,
                wobble = 10f + rng.nextFloat() * 18f,
                phase = idx * 0.7f
            )
        }
    }

    LaunchedEffect(event.id) {
        progress.snapTo(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 1900, easing = LinearEasing)
        )
        onFinished(event.id)
    }

    val p = progress.value
    Box(modifier = modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            bubbles.forEach { b ->
                val bp = ((p - b.delay) / (b.speed * 0.85f)).coerceIn(0f, 1f)
                if (bp in 0.001f..0.99f) {
                    val cx = w * b.xFraction + sin(bp * PI * 3.0 + b.phase).toFloat() * b.wobble
                    val cy = h * (1.04f - bp * 1.12f)
                    val alpha = when {
                        bp < 0.1f -> bp / 0.1f
                        bp > 0.8f -> (1f - bp) / 0.2f
                        else -> 1f
                    }.coerceIn(0f, 1f)
                    drawCircle(
                        color = Color(0xFF5CD6E8).copy(alpha = alpha * 0.18f),
                        radius = b.radius,
                        center = Offset(cx, cy)
                    )
                    drawCircle(
                        color = Color(0xFFB5F2FF).copy(alpha = alpha * 0.55f),
                        radius = b.radius,
                        center = Offset(cx, cy),
                        style = Stroke(width = 1.6f)
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = alpha * 0.65f),
                        radius = b.radius * 0.24f,
                        center = Offset(cx - b.radius * 0.3f, cy - b.radius * 0.3f)
                    )
                }
            }
        }

        if (!event.message.isNullOrBlank()) {
            AnimatedVisibility(
                visible = p in 0.05f..0.90f,
                enter = fadeIn(tween(220)) + slideInVertically { it / 2 },
                exit = fadeOut(tween(250)) + slideOutVertically { it / 2 },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 96.dp, start = 24.dp, end = 24.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color(0xFF0B4A3D).copy(alpha = 0.94f),
                    border = BorderStroke(1.dp, Color(0xFF2EE6B8).copy(alpha = 0.7f)),
                    shadowElevation = 6.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Waves,
                            contentDescription = null,
                            tint = Color(0xFF5CD6E8),
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = event.message,
                            style = MaterialTheme.typography.labelLarge,
                            color = Color(0xFFC8FFF0),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

private data class BubbleParticle(
    val xFraction: Float,
    val speed: Float,
    val delay: Float,
    val radius: Float,
    val wobble: Float,
    val phase: Float
)

/**
 * Brief splash burst used inside the GitHub Changelog sheet when toggling the "Developer's Tank" badge.
 */
@Composable
fun ChangelogSplashOverlay(
    triggerId: Long,
    modifier: Modifier = Modifier
) {
    if (triggerId == 0L) return
    val progress = remember(triggerId) { Animatable(0f) }

    LaunchedEffect(triggerId) {
        progress.snapTo(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 850, easing = FastOutSlowInEasing)
        )
    }

    val p = progress.value
    if (p > 0f && p < 1f) {
        Canvas(modifier = modifier) {
            val origin = Offset(size.width * 0.25f, 36f)
            val count = 12
            for (i in 0 until count) {
                val angle = (i.toDouble() / count) * 2.0 * PI
                val dist = p * 95f + (i % 3) * 14f * p
                val x = origin.x + cos(angle).toFloat() * dist
                val y = origin.y + sin(angle).toFloat() * dist * 0.65f + (p * p * 34f)
                val alpha = (1f - p) * 0.85f
                drawCircle(
                    color = if (i % 2 == 0) Color(0xFF5CD6E8).copy(alpha = alpha) else Color(0xFF2EE6B8).copy(alpha = alpha),
                    radius = (5.5f - (i % 3)) * (1f - p * 0.45f),
                    center = Offset(x, y)
                )
            }
        }
    }
}

/**
 * UI-layer only Easter eggs for the Species Search bar.
 * Never persisted to Room, exported to JSON, or synced.
 */
enum class SearchEasterEggType {
    NEMO,
    DORY,
    LEVIATHAN,
    KRAKEN,
    ZELDA,
    PEEPER,
    REAPER,
    CUDDLEFISH,
    CHRISTOPHER,
    MELISSA
}

fun matchSearchEasterEgg(query: String): SearchEasterEggType? {
    return when (query.trim().lowercase()) {
        "nemo" -> SearchEasterEggType.NEMO
        "dory" -> SearchEasterEggType.DORY
        "leviathan" -> SearchEasterEggType.LEVIATHAN
        "kraken" -> SearchEasterEggType.KRAKEN
        "zelda" -> SearchEasterEggType.ZELDA
        "peeper" -> SearchEasterEggType.PEEPER
        "reaper" -> SearchEasterEggType.REAPER
        "cuddlefish" -> SearchEasterEggType.CUDDLEFISH
        "christopher", "chritter" -> SearchEasterEggType.CHRISTOPHER
        "melissa", "mel" -> SearchEasterEggType.MELISSA
        else -> null
    }
}

@Composable
fun SearchEasterEggCard(
    type: SearchEasterEggType,
    onDismiss: () -> Unit,
    onJumpToSpecies: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    when (type) {
        SearchEasterEggType.NEMO -> MovieFishEasterEggCard(
            nickname = "Nemo",
            scientificName = "Amphiprion ocellaris",
            commonName = "Ocellaris Clownfish",
            onDismiss = onDismiss,
            onJump = { onJumpToSpecies("Amphiprion ocellaris") },
            modifier = modifier
        )

        SearchEasterEggType.DORY -> MovieFishEasterEggCard(
            nickname = "Dory",
            scientificName = "Paracanthurus hepatus",
            commonName = "Blue Tang",
            onDismiss = onDismiss,
            onJump = { onJumpToSpecies("Paracanthurus hepatus") },
            modifier = modifier
        )

        SearchEasterEggType.LEVIATHAN,
        SearchEasterEggType.KRAKEN -> MythicalCreatureEasterEggCard(
            creatureName = if (type == SearchEasterEggType.LEVIATHAN) "Leviathan" else "Kraken",
            onDismiss = onDismiss,
            modifier = modifier
        )

        SearchEasterEggType.ZELDA -> ZeldaEasterEggCard(
            onDismiss = onDismiss,
            modifier = modifier
        )

        SearchEasterEggType.PEEPER -> PeeperEasterEggCard(
            onDismiss = onDismiss,
            modifier = modifier
        )

        SearchEasterEggType.REAPER -> ReaperEasterEggCard(
            onDismiss = onDismiss,
            modifier = modifier
        )

        SearchEasterEggType.CUDDLEFISH -> CuddlefishEasterEggCard(
            onDismiss = onDismiss,
            modifier = modifier
        )

        SearchEasterEggType.CHRISTOPHER -> ChristopherEasterEggCard(
            onDismiss = onDismiss,
            modifier = modifier
        )

        SearchEasterEggType.MELISSA -> MelissaEasterEggCard(
            onDismiss = onDismiss,
            modifier = modifier
        )
    }
}

@Composable
private fun MovieFishEasterEggCard(
    nickname: String,
    scientificName: String,
    commonName: String,
    onDismiss: () -> Unit,
    onJump: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF0F3545)),
        border = BorderStroke(1.dp, Color(0xFF5CD6E8).copy(alpha = 0.65f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = Color(0xFF5CD6E8),
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Looking for \"$nickname\"?",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFE6F4F6)
                    )
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Dismiss",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Text(
                text = "$commonName ($scientificName)",
                style = MaterialTheme.typography.bodyMedium,
                fontStyle = FontStyle.Italic,
                color = Color(0xFFB5F2FF)
            )
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color(0xFF4F3308).copy(alpha = 0.85f),
                border = BorderStroke(1.dp, Color(0xFFFFB74D).copy(alpha = 0.6f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = Color(0xFFFFB74D),
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Not suitable for a 5-gallon bowl",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFFFFE6B8)
                    )
                }
            }
            Button(
                onClick = onJump,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF114B56),
                    contentColor = Color(0xFFB5F2FF)
                )
            ) {
                Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Jump to $scientificName",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun MythicalCreatureEasterEggCard(
    creatureName: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .zIndex(2f),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF36121A)),
        border = BorderStroke(1.dp, Color(0xFFFF6B78).copy(alpha = 0.7f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "$creatureName (Mythical Pelagic)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFFFD6DA)
                    )
                    Text(
                        text = "Estimated adult size: \"Yes\"",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFFFB4BC)
                    )
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Dismiss",
                        tint = Color(0xFFFFB4BC),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Text(
                text = "Projected Bioload: 999,999% — Requires an ocean",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = Color(0xFFFF6B78)
            )

            // Bioload bar container intentionally lets the glowing bar overflow past the right edge.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color(0xFF1F0A0F))
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth(1f)
                        .height(14.dp)
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawRoundRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(
                                    Color(0xFFF59E0B),
                                    Color(0xFFEF4444),
                                    Color(0xFFFF3366)
                                )
                            ),
                            topLeft = Offset.Zero,
                            size = androidx.compose.ui.geometry.Size(size.width * 1.14f, size.height),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(999f, 999f)
                        )
                    }
                }
            }
            Text(
                text = "UI preview only • Not added to local database or sync.",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFFFFB4BC).copy(alpha = 0.78f)
            )
        }
    }
}

@Composable
private fun ZeldaEasterEggCard(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1E3228)),
        border = BorderStroke(1.dp, Color(0xFF8AE68A).copy(alpha = 0.65f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Pets,
                        contentDescription = null,
                        tint = Color(0xFF8AE68A),
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Zelda",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFE6F4F6)
                    )
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Dismiss",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Text(
                text = "Canis lupus familiaris • Land Pit Bull",
                style = MaterialTheme.typography.bodyMedium,
                fontStyle = FontStyle.Italic,
                color = Color(0xFFB7F8B7)
            )
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = Color(0xFF591821).copy(alpha = 0.85f),
                border = BorderStroke(1.dp, Color(0xFFFF6B78).copy(alpha = 0.5f))
            ) {
                Text(
                    text = "0% aquatic compatibility",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFFFFD6DA),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
            Text(
                text = "Extremely good girl, terrible swimmer. Prefers couches, belly rubs, and supervising tank maintenance from dry land.",
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFFB7F8B7)
            )
            Text(
                text = "UI preview only • Not added to local database or sync.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
            )
        }
    }
}

@Composable
private fun PeeperEasterEggCard(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF0F3545)),
        border = BorderStroke(1.dp, Color(0xFF2EE6B8).copy(alpha = 0.65f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Waves,
                        contentDescription = null,
                        tint = Color(0xFF2EE6B8),
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Peeper (Peeptracis ocularis)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFE6F4F6)
                    )
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Dismiss",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Text(
                text = "High filtration recommended; keep away from Aurora debris.",
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFFB5F2FF)
            )
            Text(
                text = "UI preview only • Not added to local database or sync.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
            )
        }
    }
}

@Composable
private fun ReaperEasterEggCard(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .zIndex(2f),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF36121A)),
        border = BorderStroke(1.dp, Color(0xFFFF6B78).copy(alpha = 0.75f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = Color(0xFFFF6B78),
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "PDA Proximity Warning",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFFFD6DA)
                    )
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Dismiss",
                        tint = Color(0xFFFFB4BC),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Text(
                text = "Detecting multiple leviathan-class lifeforms in the region. Are you certain whatever you're doing is worth it?",
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFFFFD6DA)
            )
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = Color(0xFF591821).copy(alpha = 0.9f),
                border = BorderStroke(1.dp, Color(0xFFFF6B78).copy(alpha = 0.55f))
            ) {
                Text(
                    text = "Suggested minimum tank size: 99,999 Gallons",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFFFFB4BC),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
            Text(
                text = "UI preview only • Not added to local database or sync.",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFFFFB4BC).copy(alpha = 0.78f)
            )
        }
    }
}

@Composable
private fun CuddlefishEasterEggCard(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF103843)),
        border = BorderStroke(1.dp, Color(0xFF5CD6E8).copy(alpha = 0.7f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = Color(0xFF5CD6E8),
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Cuddlefish",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFE6F4F6)
                    )
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Dismiss",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = Color(0xFF0A4F42).copy(alpha = 0.9f),
                border = BorderStroke(1.dp, Color(0xFF2EE6B8).copy(alpha = 0.6f))
            ) {
                Text(
                    text = "100% Friendliness",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFFA6FFE4),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
            Text(
                text = "Plays fetch, loves belly rubs, and will patiently follow your Seamoth forever.",
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFFB5F2FF)
            )
            Button(
                onClick = onDismiss,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF114B56),
                    contentColor = Color(0xFFB5F2FF)
                )
            ) {
                Text(
                    text = "Say farewell",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = "UI preview only • Not added to local database or sync.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
            )
        }
    }
}

@Composable
private fun ChristopherEasterEggCard(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF0F3545)),
        border = BorderStroke(1.dp, Color(0xFF5CD6E8).copy(alpha = 0.7f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = Color(0xFF5CD6E8),
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Christopher (The Developer)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFE6F4F6)
                    )
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Dismiss",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Text(
                text = "Homo sapiens • Lead Bug Creator & Tank Tinkerer",
                style = MaterialTheme.typography.bodyMedium,
                fontStyle = FontStyle.Italic,
                color = Color(0xFFB5F2FF)
            )
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = Color(0xFF114B56).copy(alpha = 0.9f),
                border = BorderStroke(1.dp, Color(0xFF5CD6E8).copy(alpha = 0.6f))
            ) {
                Text(
                    text = "Dev Easter Egg",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFFB5F2FF),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
            Text(
                text = "I built this entire app for you to track your fish, and yet here you are searching for the developer. What a weirdo.",
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFFE6F4F6)
            )
            Text(
                text = "UI preview only • Not added to local database or sync.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
            )
        }
    }
}

@Composable
private fun MelissaEasterEggCard(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF16382E)),
        border = BorderStroke(1.dp, Color(0xFF2EE6B8).copy(alpha = 0.65f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Waves,
                        contentDescription = null,
                        tint = Color(0xFF2EE6B8),
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Melissa",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFE6F4F6)
                    )
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Dismiss",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Text(
                text = "Homo sapiens • Apprentice Aquarist & Environmental Advocate",
                style = MaterialTheme.typography.bodyMedium,
                fontStyle = FontStyle.Italic,
                color = Color(0xFFA6FFE4)
            )
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = Color(0xFF0A4F42).copy(alpha = 0.9f),
                border = BorderStroke(1.dp, Color(0xFF2EE6B8).copy(alpha = 0.6f))
            ) {
                Text(
                    text = "UI-Only",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFFA6FFE4),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
            Text(
                text = "She is still learning under my supervision—and if you're reading this, you should care about the environment and actually do your pet research before buying fish!",
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFFE6F4F6)
            )
            Text(
                text = "UI preview only • Not added to local database or sync.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
            )
        }
    }
}

/**
 * Helper to track rapid consecutive taps (e.g., 3 taps in 600ms, 5 taps in 3s, 7 taps in 3s).
 */
class RapidTapDetector(
    private val requiredTaps: Int,
    private val windowMillis: Long
) {
    private val timestamps = ArrayDeque<Long>()

    fun registerTap(nowMillis: Long = System.currentTimeMillis()): Boolean {
        while (timestamps.isNotEmpty() && nowMillis - timestamps.first() > windowMillis) {
            timestamps.removeFirst()
        }
        timestamps.addLast(nowMillis)
        if (timestamps.size >= requiredTaps) {
            timestamps.clear()
            return true
        }
        return false
    }
}

/**
 * Remembers a rotating cheeky bioload label for tanks exceeding 200%.
 * Returns the cheeky text when active, or null to show the normal label.
 */
@Composable
fun rememberBioloadOverreactionLabel(
    netBioloadPercent: Float,
    tapTrigger: Int
): String? {
    val messages = remember {
        listOf(
            "Hope you brought a shop-vac",
            "Call FishBase immediately"
        )
    }
    var activeMessage by remember { mutableStateOf<String?>(null) }
    var messageIndex by remember { mutableLongStateOf(0L) }

    LaunchedEffect(netBioloadPercent > 200f, tapTrigger) {
        if (netBioloadPercent > 200f) {
            activeMessage = messages[(messageIndex % messages.size).toInt()]
            messageIndex++
            delay(3000L)
            activeMessage = null
        } else {
            activeMessage = null
        }
    }

    return activeMessage
}
