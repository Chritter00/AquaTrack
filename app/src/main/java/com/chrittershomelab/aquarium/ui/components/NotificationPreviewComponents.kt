package com.chrittershomelab.aquarium.ui.components

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.chrittershomelab.aquarium.R
import com.chrittershomelab.aquarium.reminders.ConfigurableNotificationStyle
import com.chrittershomelab.aquarium.reminders.ReminderNotificationHelper
import com.chrittershomelab.aquarium.ui.theme.AquaTrackTheme

// AquaTrack dark shade palette matching Android 16/17 notification surfaces
private val NotifPreviewDeepBg = Color(0xFF06181A)
private val NotifPreviewBg = Color(0xFF142021)
private val NotifPreviewInnerSurface = Color(0xFF0E282A)
private val NotifPreviewInnerBorder = Color(0xFF1D4548)
private val NotifPreviewMint = Color(0xFF2EF2A1)
private val NotifPreviewAmber = Color(0xFFF4B740)
private val NotifPreviewTextPrimary = Color(0xFFEBF7F6)
private val NotifPreviewTextMuted = Color(0xFF8EB2B0)
private val NotifHairline = Color.White.copy(alpha = 0.10f)

private val SnoozeCycleLabels = listOf(null, "+15m", "+1h", "+1d")

/**
 * Shared compact metric representation for both notification templates and
 * in-app Settings previews. Units belong in [label] (e.g. "NO₃ (ppm)") so
 * values stay short and never overflow on narrow screens.
 */
data class NotificationMetricPreview(
    val label: String,
    val value: String,
    val isWarning: Boolean = false
)

/**
 * Shared task preview template reused across configurable and fixed notification
 * style cards in Settings so previews stay aligned with real posted notifications.
 */
data class TaskPreviewData(
    val id: String,
    val title: String,
    val subtitle: String,
    val channelId: String,
    val metrics: List<NotificationMetricPreview>,
    val progressSteps: List<String> = emptyList(),
    val bigText: String,
    val snoozeActionLabel: String = "+15m",
    val completeActionLabel: String = "Done",
    val initialProgressStep: Int = 2
)

enum class NotificationPreviewMode {
    PROGRESS_LIVE_UPDATE,
    METRIC_STYLE,
    ACTIONABLE
}

/**
 * Presets aligned with [ReminderNotificationHelper] and the AquaTrack Notification Lab.
 */
object AquaTrackNotificationPreviews {
    val waterChange = TaskPreviewData(
        id = "water_change",
        title = "Water Change",
        subtitle = "35% WC • Nitrate (NO₃)-scaled",
        channelId = ReminderNotificationHelper.CHANNEL_WATER_CHANGE_ID,
        metrics = listOf(
            NotificationMetricPreview(label = "NO₃ (ppm)", value = "35", isWarning = true),
            NotificationMetricPreview(label = "Temp (°F)", value = "76"),
            NotificationMetricPreview(label = "pH", value = "6.8")
        ),
        progressSteps = listOf("Drain 35%", "Refill", "Dose Prime", "Verify"),
        bigText = "Estimated 14 gal swap based on your last Nitrate (NO₃) reading of 35 ppm.",
        snoozeActionLabel = "+15m",
        completeActionLabel = "Done",
        initialProgressStep = 2
    )

    val waterTest = TaskPreviewData(
        id = "water_test",
        title = "Water Test",
        subtitle = "NH₃, NO₂, NO₃ check",
        channelId = ReminderNotificationHelper.CHANNEL_WATER_TEST_ID,
        metrics = listOf(
            NotificationMetricPreview(label = "NH₃ (ppm)", value = "0"),
            NotificationMetricPreview(label = "NO₂ (ppm)", value = "0"),
            NotificationMetricPreview(label = "NO₃ (ppm)", value = "35", isWarning = true)
        ),
        progressSteps = listOf("Sample", "Reagents", "Read", "Log"),
        bigText = "Run your API Master Test Kit check for NH₃, NO₂, and NO₃ levels.",
        snoozeActionLabel = "+15m",
        completeActionLabel = "Done",
        initialProgressStep = 2
    )

    val fertilizerDose = TaskPreviewData(
        id = "fert_dose",
        title = "Add Potassium",
        subtitle = "Fertilizer Dose • Every 3 days",
        channelId = ReminderNotificationHelper.CHANNEL_FERT_DOSE_ID,
        metrics = listOf(
            NotificationMetricPreview(label = "Dose (mL)", value = "4"),
            NotificationMetricPreview(label = "K⁺ (ppm)", value = "12"),
            NotificationMetricPreview(label = "Light (h)", value = "6.5")
        ),
        bigText = "Dose 4 mL liquid Potassium (K) after lights ramp up.",
        snoozeActionLabel = "+1d",
        completeActionLabel = "Done"
    )

    val feedFilterPlants = TaskPreviewData(
        id = "feed_filter_plants",
        title = "Daily Feed Fish",
        subtitle = "Feed Fish • Every day",
        channelId = ReminderNotificationHelper.CHANNEL_FEEDING_ID,
        metrics = listOf(
            NotificationMetricPreview(label = "Meals", value = "1 / 2"),
            NotificationMetricPreview(label = "Temp (°F)", value = "76"),
            NotificationMetricPreview(label = "Filter", value = "On")
        ),
        bigText = "Morning pinch of community flakes and sinking pellets. Check bottom feeders are active.",
        snoozeActionLabel = "+15m",
        completeActionLabel = "Done"
    )
}

/**
 * Purely local interactive state for a single in-app notification preview card.
 * Never mutates tank data, logs, or alarms.
 */
@Stable
class NotificationPreviewState(
    initialExpanded: Boolean = true,
    private val initialProgressStep: Int = 2
) {
    var expanded by mutableStateOf(initialExpanded)
    var progressStep by mutableIntStateOf(initialProgressStep.coerceIn(1, 4))
    var completed by mutableStateOf(false)
    var snoozeIndex by mutableIntStateOf(0)
    var replyOpen by mutableStateOf(false)
    var noteDraft by mutableStateOf("")
    var savedNote by mutableStateOf<String?>(null)

    val snoozeLabel: String?
        get() = SnoozeCycleLabels.getOrNull(snoozeIndex)

    val hasResettableChange: Boolean
        get() = completed || snoozeIndex != 0 || savedNote != null

    fun toggleExpanded() {
        expanded = !expanded
    }

    fun setStep(step: Int) {
        progressStep = step.coerceIn(1, 4)
        if (completed && step < 4) {
            completed = false
        }
    }

    fun advanceStep(): Int {
        val next = if (progressStep >= 4) 1 else progressStep + 1
        setStep(next)
        return next
    }

    fun toggleCompleted(): Boolean {
        completed = !completed
        if (completed) {
            snoozeIndex = 0
        }
        return completed
    }

    fun cycleSnooze(): String? {
        snoozeIndex = (snoozeIndex + 1) % SnoozeCycleLabels.size
        if (snoozeIndex != 0) {
            completed = false
        }
        return snoozeLabel
    }

    fun toggleReply() {
        replyOpen = !replyOpen
    }

    fun submitNote(): String? {
        val trimmed = noteDraft.trim()
        if (trimmed.isEmpty()) return null
        savedNote = trimmed
        noteDraft = ""
        replyOpen = false
        return trimmed
    }

    fun reset() {
        completed = false
        snoozeIndex = 0
        replyOpen = false
        noteDraft = ""
        savedNote = null
        progressStep = initialProgressStep.coerceIn(1, 4)
    }
}

@Composable
fun rememberNotificationPreviewState(
    initialExpanded: Boolean = true,
    initialProgressStep: Int = 2
): NotificationPreviewState = remember {
    NotificationPreviewState(
        initialExpanded = initialExpanded,
        initialProgressStep = initialProgressStep
    )
}

@Composable
fun NotificationStylePickerCard(
    task: TaskPreviewData,
    selectedStyle: ConfigurableNotificationStyle,
    onSelectStyle: (ConfigurableNotificationStyle) -> Unit,
    onSimulatedFeedback: (String) -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = task.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            ConfigurableNotificationStyle.entries.forEach { style ->
                val isSelected = selectedStyle == style
                val previewMode = when (style) {
                    ConfigurableNotificationStyle.PROGRESS_LIVE_UPDATE -> NotificationPreviewMode.PROGRESS_LIVE_UPDATE
                    ConfigurableNotificationStyle.METRIC_STYLE -> NotificationPreviewMode.METRIC_STYLE
                }
                val styleTag = when (style) {
                    ConfigurableNotificationStyle.PROGRESS_LIVE_UPDATE -> "Live Stepper"
                    ConfigurableNotificationStyle.METRIC_STYLE -> "Compact Metrics"
                }
                val fallbackNote = when {
                    !isSelected -> null
                    style == ConfigurableNotificationStyle.PROGRESS_LIVE_UPDATE && Build.VERSION.SDK_INT < 36 ->
                        "Uses a standard progress bar on this Android version."
                    style == ConfigurableNotificationStyle.METRIC_STYLE && Build.VERSION.SDK_INT < 37 ->
                        "Uses an expanded summary layout on this Android version."
                    else -> null
                }

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onSelectStyle(style) },
                    shape = RoundedCornerShape(14.dp),
                    color = if (isSelected) {
                        NotifPreviewMint.copy(alpha = 0.08f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
                    border = BorderStroke(
                        width = if (isSelected) 1.5.dp else 1.dp,
                        color = if (isSelected) {
                            NotifPreviewMint
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        }
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(end = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            RadioButton(
                                selected = isSelected,
                                onClick = { onSelectStyle(style) },
                                modifier = Modifier.size(28.dp)
                            )
                            Text(
                                text = style.displayLabel,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = NotifPreviewTextPrimary,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                            OsFallbackChip(label = styleTag)
                        }

                        if (fallbackNote != null) {
                            Text(
                                text = fallbackNote,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                                modifier = Modifier.padding(start = 4.dp)
                            )
                        }

                        InteractiveNotificationPreviewCard(
                            task = task,
                            mode = previewMode,
                            onSimulatedFeedback = onSimulatedFeedback
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun InteractiveNotificationPreviewCard(
    task: TaskPreviewData,
    mode: NotificationPreviewMode,
    modifier: Modifier = Modifier,
    initialExpanded: Boolean = true,
    onSimulatedFeedback: (String) -> Unit = {}
) {
    val state = rememberNotificationPreviewState(
        initialExpanded = initialExpanded,
        initialProgressStep = task.initialProgressStep
    )
    val haptics = LocalHapticFeedback.current
    val chevronRotation by animateFloatAsState(
        targetValue = if (state.expanded) 180f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "chevronRotation"
    )

    val pct = state.progressStep * 25
    val currentStepLabel = task.progressSteps.getOrNull(state.progressStep - 1) ?: "Step ${state.progressStep}"

    val subtitleText = when {
        state.completed -> "Completed"
        state.snoozeLabel != null -> "Snoozed ${state.snoozeLabel} • ${task.subtitle}"
        mode == NotificationPreviewMode.PROGRESS_LIVE_UPDATE -> "$currentStepLabel • Step ${state.progressStep}/4 ($pct%)"
        else -> task.subtitle
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = spring(stiffness = Spring.StiffnessMediumLow)),
        shape = RoundedCornerShape(22.dp),
        color = NotifPreviewBg,
        border = BorderStroke(
            width = 1.dp,
            color = Color.White.copy(alpha = 0.08f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 12.dp, top = 12.dp, bottom = if (state.expanded) 6.dp else 12.dp)
        ) {
            // Native Android shade header: AquaTrack app icon + "AquaTrack • now" + bold title + chevron
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                AquaTrackShadeIcon(
                    modifier = Modifier.padding(top = 2.dp)
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    Text(
                        text = "AquaTrack • now",
                        fontSize = 11.5.sp,
                        color = NotifPreviewTextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = task.title,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (state.completed) {
                                NotifPreviewTextPrimary.copy(alpha = 0.6f)
                            } else {
                                NotifPreviewTextPrimary
                            },
                            textDecoration = if (state.completed) TextDecoration.LineThrough else TextDecoration.None,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (state.hasResettableChange) {
                            Text(
                                text = "Reset",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = NotifPreviewMint,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable {
                                        state.reset()
                                        onSimulatedFeedback("Preview reset")
                                    }
                                    .padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }
                    }

                    Text(
                        text = subtitleText,
                        fontSize = 12.sp,
                        color = if (state.completed) NotifPreviewMint else NotifPreviewTextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.08f))
                        .clickable { state.toggleExpanded() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ExpandMore,
                        contentDescription = if (state.expanded) "Collapse preview" else "Expand preview",
                        tint = NotifPreviewTextPrimary,
                        modifier = Modifier
                            .size(18.dp)
                            .graphicsLayer { rotationZ = chevronRotation }
                    )
                }
            }

            // Expanded native body & flat action row
            AnimatedVisibility(
                visible = state.expanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Style-specific content directly on the open notification surface
                    when (mode) {
                        NotificationPreviewMode.PROGRESS_LIVE_UPDATE -> {
                            InteractiveProgressSegments(
                                steps = task.progressSteps,
                                currentStep = state.progressStep,
                                modifier = Modifier.padding(start = 46.dp, end = 4.dp),
                                onSelectStep = { step ->
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    state.setStep(step)
                                }
                            )
                        }

                        NotificationPreviewMode.METRIC_STYLE -> {
                            NativeMetricStrip(
                                metrics = task.metrics,
                                modifier = Modifier.padding(start = 46.dp, end = 4.dp, top = 2.dp, bottom = 2.dp)
                            )
                        }

                        NotificationPreviewMode.ACTIONABLE -> {
                            Text(
                                text = task.bigText,
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                                color = NotifPreviewTextPrimary.copy(alpha = 0.85f),
                                modifier = Modifier.padding(start = 46.dp, end = 4.dp)
                            )
                        }
                    }

                    // Saved inline note display
                    state.savedNote?.let { note ->
                        Text(
                            text = "Note: $note",
                            fontSize = 11.5.sp,
                            color = NotifPreviewMint,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = 46.dp, end = 4.dp)
                        )
                    }

                    // Subtle top hairline + native flat text-only action buttons
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 46.dp, top = 2.dp)
                            .height(1.dp)
                            .background(NotifHairline)
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 42.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (mode == NotificationPreviewMode.PROGRESS_LIVE_UPDATE) {
                            NativeActionButton(
                                label = "Next Step",
                                color = NotifPreviewMint,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    val nextStep = state.advanceStep()
                                    val nextLabel = task.progressSteps.getOrNull(nextStep - 1) ?: "Step $nextStep"
                                    onSimulatedFeedback("Simulated: $nextLabel (${nextStep * 25}%)")
                                }
                            )
                            ActionHairline()
                        }

                        NativeActionButton(
                            label = if (state.completed) "Undo" else task.completeActionLabel,
                            color = if (mode == NotificationPreviewMode.PROGRESS_LIVE_UPDATE && !state.completed) {
                                NotifPreviewTextPrimary
                            } else {
                                NotifPreviewMint
                            },
                            modifier = Modifier.weight(1f),
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                val nowCompleted = state.toggleCompleted()
                                onSimulatedFeedback(
                                    if (nowCompleted) "Simulated: Marked complete" else "Simulated: Reopened"
                                )
                            }
                        )
                        ActionHairline()
                        NativeActionButton(
                            label = state.snoozeLabel ?: task.snoozeActionLabel,
                            color = if (state.snoozeLabel != null) NotifPreviewMint else NotifPreviewTextPrimary,
                            modifier = Modifier.weight(0.85f),
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                val nextSnooze = state.cycleSnooze()
                                onSimulatedFeedback(
                                    if (nextSnooze != null) "Simulated: Snoozed $nextSnooze" else "Simulated: Snooze cleared"
                                )
                            }
                        )
                        if (mode != NotificationPreviewMode.PROGRESS_LIVE_UPDATE) {
                            ActionHairline()
                            NativeActionButton(
                                label = "+ Note",
                                color = if (state.replyOpen) NotifPreviewMint else NotifPreviewTextPrimary,
                                modifier = Modifier.weight(0.85f),
                                onClick = { state.toggleReply() }
                            )
                        }
                    }

                    // Inline RemoteInput-style text field (for Actionable & MetricStyle cards)
                    AnimatedVisibility(
                        visible = state.replyOpen,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 46.dp, top = 2.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(NotifPreviewDeepBg)
                                    .border(1.dp, NotifPreviewInnerBorder, RoundedCornerShape(999.dp))
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                if (state.noteDraft.isEmpty()) {
                                    Text(
                                        text = "Add quick note...",
                                        fontSize = 11.5.sp,
                                        color = NotifPreviewTextMuted.copy(alpha = 0.7f),
                                        maxLines = 1
                                    )
                                }
                                BasicTextField(
                                    value = state.noteDraft,
                                    onValueChange = { state.noteDraft = it },
                                    singleLine = true,
                                    textStyle = TextStyle(
                                        color = NotifPreviewTextPrimary,
                                        fontSize = 11.5.sp
                                    ),
                                    cursorBrush = SolidColor(NotifPreviewMint),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                    keyboardActions = KeyboardActions(
                                        onSend = {
                                            state.submitNote()?.let { saved ->
                                                onSimulatedFeedback("Simulated: Saved note \"$saved\"")
                                            }
                                        }
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            Surface(
                                shape = CircleShape,
                                color = if (state.noteDraft.isNotBlank()) NotifPreviewMint else NotifPreviewInnerSurface,
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .clickable(enabled = state.noteDraft.isNotBlank()) {
                                        state.submitNote()?.let { saved ->
                                            onSimulatedFeedback("Simulated: Saved note \"$saved\"")
                                        }
                                    }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Send,
                                        contentDescription = "Save simulated note",
                                        tint = if (state.noteDraft.isNotBlank()) NotifPreviewDeepBg else NotifPreviewTextMuted,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InteractiveProgressSegments(
    steps: List<String>,
    currentStep: Int,
    onSelectStep: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        steps.forEachIndexed { index, label ->
            val stepNumber = index + 1
            val isCompleted = stepNumber <= currentStep
            val isActive = stepNumber == currentStep
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { onSelectStep(stepNumber) }
                    .padding(vertical = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(
                            if (isCompleted) NotifPreviewMint else NotifPreviewInnerBorder
                        )
                )
                Text(
                    text = label,
                    fontSize = 9.5.sp,
                    fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (isActive) NotifPreviewMint else NotifPreviewTextMuted,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Native Android 17 MetricStyle strip rendered directly on the open notification surface
 * (no bordered card boxes around individual metrics).
 */
@Composable
private fun NativeMetricStrip(
    metrics: List<NotificationMetricPreview>,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        metrics.forEach { metric ->
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.Start,
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                Text(
                    text = metric.label,
                    fontSize = 10.5.sp,
                    color = NotifPreviewTextMuted,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = metric.value,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (metric.isWarning) NotifPreviewAmber else NotifPreviewTextPrimary,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun NativeActionButton(
    label: String,
    color: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = color,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ActionHairline() {
    Box(
        modifier = Modifier
            .width(1.dp)
            .height(14.dp)
            .background(NotifHairline)
    )
}

@Composable
private fun OsFallbackChip(label: String) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = NotifPreviewInnerSurface,
        border = BorderStroke(1.dp, NotifPreviewInnerBorder)
    ) {
        Text(
            text = label,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Medium,
            color = NotifPreviewTextMuted,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.5.dp)
        )
    }
}

/**
 * Circular AquaTrack app icon matching the system notification shade.
 * Uses the real launcher drawable at runtime and falls back cleanly in Compose previews.
 */
@Composable
private fun AquaTrackShadeIcon(
    modifier: Modifier = Modifier
) {
    val isInPreview = LocalInspectionMode.current
    val context = LocalContext.current

    val appIconBitmap = remember(isInPreview, context) {
        if (isInPreview) {
            null
        } else {
            runCatching {
                context.packageManager
                    .getApplicationIcon(context.applicationInfo)
                    .toBitmap(width = 112, height = 112)
                    .asImageBitmap()
            }.getOrNull()
        }
    }

    Box(
        modifier = modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(Color(0xFF0A2426)),
        contentAlignment = Alignment.Center
    ) {
        when {
            appIconBitmap != null -> {
                Image(
                    bitmap = appIconBitmap,
                    contentDescription = "AquaTrack",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(34.dp)
                )
            }
            else -> {
                Image(
                    painter = painterResource(id = R.mipmap.ic_launcher_foreground),
                    contentDescription = "AquaTrack",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(34.dp)
                )
            }
        }
    }
}

@Preview(name = "Water Change Style Picker", widthDp = 390)
@Composable
private fun WaterChangeStylePickerPreview() {
    AquaTrackTheme {
        NotificationStylePickerCard(
            task = AquaTrackNotificationPreviews.waterChange,
            selectedStyle = ConfigurableNotificationStyle.PROGRESS_LIVE_UPDATE,
            onSelectStyle = {},
            onSimulatedFeedback = {}
        )
    }
}

@Preview(name = "Water Test Metric Preview", widthDp = 390)
@Composable
private fun WaterTestMetricPreview() {
    AquaTrackTheme {
        InteractiveNotificationPreviewCard(
            task = AquaTrackNotificationPreviews.waterTest,
            mode = NotificationPreviewMode.METRIC_STYLE
        )
    }
}
