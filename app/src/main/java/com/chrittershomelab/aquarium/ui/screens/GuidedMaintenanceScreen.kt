package com.chrittershomelab.aquarium.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chrittershomelab.aquarium.data.local.entity.MaintenanceReminderEntity
import com.chrittershomelab.aquarium.data.local.entity.TankEntity
import com.chrittershomelab.aquarium.data.local.entity.TankFiltrationEntity
import com.chrittershomelab.aquarium.data.local.entity.TankStockWithSpecies
import com.chrittershomelab.aquarium.data.local.entity.WaterLogEntity
import com.chrittershomelab.aquarium.domain.GuidedMaintenanceCalculator
import com.chrittershomelab.aquarium.domain.TankParameterCalculator
import com.chrittershomelab.aquarium.domain.TemperatureUnit
import com.chrittershomelab.aquarium.domain.WaterChangePlan
import com.chrittershomelab.aquarium.domain.WaterChemistryLabels
import com.chrittershomelab.aquarium.domain.model.FilterType
import com.chrittershomelab.aquarium.domain.model.ReminderType
import com.chrittershomelab.aquarium.reminders.GuidedMaintenanceStepStore
import com.chrittershomelab.aquarium.reminders.ReminderNotificationHelper
import com.chrittershomelab.aquarium.ui.components.StatusBadge
import com.chrittershomelab.aquarium.ui.theme.AquaTrackThemeTokens
import com.chrittershomelab.aquarium.ui.theme.LocalTemperatureUnit
import kotlinx.coroutines.delay
import java.util.Locale

private const val TOTAL_GUIDED_STEPS = 4
private const val WATER_TEST_TIMER_SECONDS = 5 * 60

@Composable
fun GuidedMaintenanceScreen(
    reminderId: Long,
    tankId: Long,
    initialStepIndex: Int,
    reminder: MaintenanceReminderEntity?,
    tank: TankEntity?,
    filtrations: List<TankFiltrationEntity> = emptyList(),
    stockItems: List<TankStockWithSpecies>,
    latestWaterLog: WaterLogEntity?,
    isExperiencedKeeper: Boolean,
    onBack: () -> Unit,
    onLaunchWaterTestGuide: (tankId: Long) -> Unit,
    onCompleteWaterChange: (reminder: MaintenanceReminderEntity?, resolvedPercent: Int, tankGallons: Double) -> Unit,
    onOpenWaterTestLog: (tankId: Long, reminder: MaintenanceReminderEntity?) -> Unit,
    contentPadding: PaddingValues = PaddingValues(0.dp)
) {
    val context = LocalContext.current
    val temperatureUnit = LocalTemperatureUnit.current
    val clampedInitial = initialStepIndex.coerceIn(0, TOTAL_GUIDED_STEPS - 1)

    // Seed shared store on first entry if deep-linked with a specific stepIndex
    LaunchedEffect(reminderId, clampedInitial) {
        if (reminderId > 0L) {
            val current = GuidedMaintenanceStepStore.getStepIndex(context, reminderId, clampedInitial)
            if (current != clampedInitial && initialStepIndex >= 0) {
                GuidedMaintenanceStepStore.setStepIndex(context, reminderId, clampedInitial)
            }
        }
    }

    val syncedStepIndex by remember(context, reminderId, clampedInitial) {
        GuidedMaintenanceStepStore.observeStepIndex(context, reminderId, clampedInitial)
    }.collectAsStateWithLifecycle(initialValue = clampedInitial)

    val effectiveType = reminder?.type ?: ReminderType.WATER_CHANGE
    val isWaterTest = effectiveType == ReminderType.WATER_TEST
    val screenTitle = if (isWaterTest) "Water Test Guide" else "Water Change Guide"
    val tankName = tank?.name ?: "Aquarium"
    val tankGallons = tank?.gallons ?: 0.0

    val parameterRecommendations = remember(stockItems) {
        TankParameterCalculator.calculate(stockItems)
    }

    val waterChangePlan = remember(
        reminder,
        tankGallons,
        latestWaterLog,
        parameterRecommendations,
        temperatureUnit
    ) {
        val effectiveReminder = reminder ?: MaintenanceReminderEntity(
            id = reminderId,
            tankId = tankId,
            title = screenTitle,
            type = ReminderType.WATER_CHANGE,
            intervalDays = 7,
            nextDueMillis = System.currentTimeMillis(),
            adjustForNitrates = false
        )
        GuidedMaintenanceCalculator.resolveWaterChangePlan(
            reminder = effectiveReminder,
            tankGallons = tankGallons,
            latestNitratePpm = latestWaterLog?.nitratePpm,
            maxNitratePpm = parameterRecommendations.maxNitratePpm,
            targetTempRange = parameterRecommendations.temperature,
            temperatureUnit = temperatureUnit
        )
    }

    fun updateStep(newStepIndex: Int) {
        val clamped = newStepIndex.coerceIn(0, TOTAL_GUIDED_STEPS - 1)
        if (reminderId > 0L) {
            GuidedMaintenanceStepStore.setStepIndex(context, reminderId, clamped)
            val activeNotif = GuidedMaintenanceStepStore.getActiveNotification(context, reminderId)
            if (activeNotif != null) {
                val notifType = runCatching { ReminderType.valueOf(activeNotif.typeName) }
                    .getOrDefault(effectiveType)
                ReminderNotificationHelper.updateProgressNotification(
                    context = context,
                    reminderId = reminderId,
                    notificationId = activeNotif.notificationId,
                    type = notifType,
                    title = activeNotif.title,
                    tankId = activeNotif.tankId,
                    step = clamped + 1,
                    targetPct = if (notifType == ReminderType.WATER_CHANGE) {
                        waterChangePlan.resolvedPercent
                    } else {
                        activeNotif.targetPct
                    },
                    isTest = activeNotif.isTest,
                    drainedGallons = if (notifType == ReminderType.WATER_CHANGE && waterChangePlan.tankGallons > 0.0) {
                        waterChangePlan.drainedGallons
                    } else {
                        activeNotif.drainedGallons
                    },
                    no3Scaled = if (notifType == ReminderType.WATER_CHANGE) {
                        waterChangePlan.isNo3ScaledApplied
                    } else {
                        activeNotif.no3Scaled
                    }
                )
            }
        }
    }

    // Water Test 5-minute countdown timer state
    var remainingSeconds by rememberSaveable(reminderId) { mutableIntStateOf(WATER_TEST_TIMER_SECONDS) }
    var isTimerRunning by rememberSaveable(reminderId) { mutableStateOf(false) }

    LaunchedEffect(isTimerRunning, remainingSeconds) {
        if (isTimerRunning && remainingSeconds > 0) {
            delay(1_000L)
            remainingSeconds = (remainingSeconds - 1).coerceAtLeast(0)
            if (remainingSeconds == 0) {
                isTimerRunning = false
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Surface(color = MaterialTheme.colorScheme.background) {
                Column(
                    modifier = Modifier
                        .padding(top = contentPadding.calculateTopPadding())
                        .statusBarsPadding()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IconButton(onClick = onBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back to Care"
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = screenTitle,
                                style = MaterialTheme.typography.titleLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = tankName,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
                        ) {
                            Text(
                                text = "Step ${syncedStepIndex + 1} of $TOTAL_GUIDED_STEPS",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }

                    // Segmented 4-step progress bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .padding(bottom = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        repeat(TOTAL_GUIDED_STEPS) { index ->
                            val isActive = index <= syncedStepIndex
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(
                                        if (isActive) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                        }
                                    )
                            )
                        }
                    }

                    HorizontalDivider(
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                    )
                }
            }
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                tonalElevation = 2.dp
            ) {
                Column(
                    modifier = Modifier
                        .padding(bottom = contentPadding.calculateBottomPadding())
                        .navigationBarsPadding()
                ) {
                    HorizontalDivider(
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { updateStep(syncedStepIndex - 1) },
                            enabled = syncedStepIndex > 0,
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(vertical = 12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Previous")
                        }

                        if (syncedStepIndex < TOTAL_GUIDED_STEPS - 1) {
                            Button(
                                onClick = { updateStep(syncedStepIndex + 1) },
                                modifier = Modifier.weight(1.35f),
                                contentPadding = PaddingValues(vertical = 12.dp)
                            ) {
                                Text("Next Step")
                                Spacer(Modifier.width(6.dp))
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        } else {
                            Button(
                                onClick = {
                                    if (isWaterTest) {
                                        onOpenWaterTestLog(tankId, reminder)
                                    } else {
                                        onCompleteWaterChange(
                                            reminder,
                                            waterChangePlan.resolvedPercent,
                                            waterChangePlan.tankGallons
                                        )
                                    }
                                },
                                modifier = Modifier.weight(1.6f),
                                contentPadding = PaddingValues(vertical = 12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (isWaterTest) "Log Results" else "Mark Complete & Log WC",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        AnimatedContent(
            targetState = syncedStepIndex,
            transitionSpec = {
                if (targetState >= initialState) {
                    (slideInHorizontally { it / 4 } + fadeIn()) togetherWith
                        (slideOutHorizontally { -it / 4 } + fadeOut())
                } else {
                    (slideInHorizontally { -it / 4 } + fadeIn()) togetherWith
                        (slideOutHorizontally { it / 4 } + fadeOut())
                }
            },
            label = "GuidedMaintenanceStepTransition",
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) { stepIndex ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (isWaterTest) {
                    WaterTestStepContent(
                        stepIndex = stepIndex,
                        tankName = tankName,
                        isExperiencedKeeper = isExperiencedKeeper,
                        remainingSeconds = remainingSeconds,
                        isTimerRunning = isTimerRunning,
                        onToggleTimer = {
                            if (remainingSeconds == 0) {
                                remainingSeconds = WATER_TEST_TIMER_SECONDS
                            }
                            isTimerRunning = !isTimerRunning
                        },
                        onResetTimer = {
                            isTimerRunning = false
                            remainingSeconds = WATER_TEST_TIMER_SECONDS
                        }
                    )
                } else {
                    WaterChangeStepContent(
                        stepIndex = stepIndex,
                        tankName = tankName,
                        filtrations = filtrations,
                        plan = waterChangePlan,
                        temperatureUnit = temperatureUnit,
                        isExperiencedKeeper = isExperiencedKeeper,
                        onLaunchWaterTestGuide = { onLaunchWaterTestGuide(tankId) }
                    )
                }
            }
        }
    }
}

private fun hasCanisterFilter(filtrations: List<TankFiltrationEntity>): Boolean =
    filtrations.any { filtration ->
        filtration.enabled && (
            filtration.filterType == FilterType.CANISTER ||
                filtration.label.contains("canister", ignoreCase = true)
            )
    }

@Composable
private fun WaterChangeStepContent(
    stepIndex: Int,
    tankName: String,
    filtrations: List<TankFiltrationEntity>,
    plan: WaterChangePlan,
    temperatureUnit: TemperatureUnit,
    isExperiencedKeeper: Boolean,
    onLaunchWaterTestGuide: () -> Unit
) {
    val statuses = AquaTrackThemeTokens.statusColors
    val drainedLabel = GuidedMaintenanceCalculator.formatGallons(plan.drainedGallons)
    val tankGalLabel = GuidedMaintenanceCalculator.formatGallons(plan.tankGallons)
    val isCanisterTank = remember(filtrations) { hasCanisterFilter(filtrations) }

    when (stepIndex) {
        0 -> {
            val openingSentence = if (isCanisterTank) {
                "First, unplug your heater so it doesn't crack if exposed to air. Your canister filter can stay plugged in and running."
            } else {
                "First, unplug your heater and hang-on-back filter so they don't run dry or crack."
            }
            StepHeaderCard(
                icon = Icons.Rounded.WaterDrop,
                stepTitle = "Drain ${plan.resolvedPercent}%",
                subtitle = "$drainedLabel of $tankGalLabel from $tankName",
                bodyText = if (isExperiencedKeeper) {
                    if (isCanisterTank) {
                        "Unplug heater if exposed. Siphon $drainedLabel (${plan.resolvedPercent}%) and vacuum surface detritus."
                    } else {
                        "Unplug heater/filter if exposed. Siphon $drainedLabel (${plan.resolvedPercent}%) and vacuum surface detritus."
                    }
                } else {
                    "$openingSentence Use your gravel vacuum to siphon out $drainedLabel (${plan.resolvedPercent}% of your tank) into a clean bucket or drain hose. Gently hover over the substrate to pick up waste without uprooting plants."
                }
            )

            // NO3-scaling / volume details card
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Target Volume",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (plan.isNo3ScaledApplied) {
                            StatusBadge(
                                text = "${WaterChemistryLabels.NITRATE}-scaled",
                                palette = if (plan.isNitrateElevated) statuses.caution else statuses.optimal
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MetricTile(
                            label = "Change %",
                            value = "${plan.resolvedPercent}%",
                            detail = "Range: ${plan.configuredRange.format()}",
                            modifier = Modifier.weight(1f)
                        )
                        MetricTile(
                            label = "Drain Volume",
                            value = drainedLabel,
                            detail = "Tank: $tankGalLabel",
                            modifier = Modifier.weight(1f)
                        )
                    }

                    plan.nitrateStatusMessage?.let { msg ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = when {
                                plan.isMissingNitrateReading -> statuses.caution.container
                                plan.isNitrateElevated -> statuses.caution.container
                                else -> statuses.optimal.container
                            },
                            border = BorderStroke(
                                1.dp,
                                if (plan.isMissingNitrateReading || plan.isNitrateElevated) {
                                    statuses.caution.accent.copy(alpha = 0.4f)
                                } else {
                                    statuses.optimal.accent.copy(alpha = 0.4f)
                                }
                            )
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = msg,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (plan.isMissingNitrateReading || plan.isNitrateElevated) {
                                        statuses.caution.content
                                    } else {
                                        statuses.optimal.content
                                    }
                                )
                                if (plan.isMissingNitrateReading) {
                                    TextButton(
                                        onClick = onLaunchWaterTestGuide,
                                        contentPadding = PaddingValues(0.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Science,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text("Open Water Test Guide")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (!isExperiencedKeeper) {
                SafetyTipCard(
                    tip = "Never use buckets that have held soap or cleaning chemicals. Keep a dedicated fish-only bucket and towel handy."
                )
            }
        }

        1 -> {
            val fullDose = GuidedMaintenanceCalculator.formatPrimeMl(plan.fullTankPrimeMl)
            val bucketDose = GuidedMaintenanceCalculator.formatPrimeMl(plan.bucketPrimeMl)

            StepHeaderCard(
                icon = Icons.Rounded.Science,
                stepTitle = "Dechlorinate",
                subtitle = "Seachem Prime dosing (5 mL per 50 gal)",
                bodyText = if (isExperiencedKeeper) {
                    "Dose Prime before refilling. Full-tank: $fullDose. Bucket/new-water: $bucketDose."
                } else {
                    "Tap water contains chlorine and chloramines that harm fish gills and your beneficial filter bacteria. Add Seachem Prime right before refilling using either method below:"
                }
            )

            // Full-tank refill method (recommended)
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Full-Tank Refill Method",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        StatusBadge(text = "Recommended", palette = statuses.optimal)
                    }
                    Text(
                        text = fullDose,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Based on full tank volume ($tankGalLabel ÷ 50 × 5 mL). Add directly to the tank right before refilling with a hose or Python.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // New-water / bucket method
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "New-Water / Bucket Method",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = bucketDose,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Based on replacement volume ($drainedLabel at ${plan.resolvedPercent}% WC ÷ 50 × 5 mL). Split across buckets as you fill.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (plan.isNo3ScaledApplied) {
                        Text(
                            text = "Dynamically scaled for your ${WaterChemistryLabels.NITRATE}-adjusted water change volume.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            SafetyTipCard(
                tip = "Good to know: Seachem Prime is safe up to 5× the standard dose in emergencies, so rounding up slightly won't harm your fish."
            )
        }

        2 -> {
            val targetTemp = plan.targetTemperatureLabel ?: "Check species target"
            StepHeaderCard(
                icon = Icons.Rounded.Thermostat,
                stepTitle = "Refill & Match Temp",
                subtitle = "Target temperature: $targetTemp",
                bodyText = if (isExperiencedKeeper) {
                    "Match tap water to $targetTemp (${temperatureUnit.shortLabel}). Refill gently to avoid disturbing substrate."
                } else {
                    "Adjust your tap water until it feels similar in temperature to the tank—aim for $targetTemp. Pour new water slowly over a clean plate, decor, or your hand so you don't kick up substrate or startle your fish."
                }
            )

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Thermostat,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Target Water Temperature",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = targetTemp,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "From $tankName water parameters",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (!isExperiencedKeeper) {
                SafetyTipCard(
                    tip = "If you have sensitive shrimp or tropical fish, staying within 1–2°F of tank temperature helps prevent shock."
                )
            }
        }

        else -> {
            StepHeaderCard(
                icon = Icons.Rounded.CheckCircle,
                stepTitle = "Verify & Finish",
                subtitle = "Ready to log ${plan.resolvedPercent}% ($drainedLabel) water change",
                bodyText = if (isExperiencedKeeper) {
                    if (isCanisterTank) {
                        "Plug heater back in, confirm flow and temp, wipe glass. Tap below to mark complete & log."
                    } else {
                        "Plug heater/filter back in, confirm flow and temp, wipe glass. Tap below to mark complete & log."
                    }
                } else {
                    if (isCanisterTank) {
                        "Plug your heater back in, make sure water is flowing smoothly, and double-check that the water line is topped off. Wipe down any drips on the front glass and take a quick look at your fish to verify they're calm and active."
                    } else {
                        "Plug your heater and filter back in, make sure water is flowing smoothly, and double-check that the water line is topped off. Wipe down any drips on the front glass and take a quick look at your fish to verify they're calm and active."
                    }
                }
            )

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Summary to Log",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MetricTile(
                            label = "Water Changed",
                            value = "${plan.resolvedPercent}%",
                            detail = drainedLabel,
                            modifier = Modifier.weight(1f)
                        )
                        MetricTile(
                            label = "Prime Dose",
                            value = GuidedMaintenanceCalculator.formatPrimeMl(plan.fullTankPrimeMl),
                            detail = "Full-tank method",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WaterTestStepContent(
    stepIndex: Int,
    tankName: String,
    isExperiencedKeeper: Boolean,
    remainingSeconds: Int,
    isTimerRunning: Boolean,
    onToggleTimer: () -> Unit,
    onResetTimer: () -> Unit
) {
    when (stepIndex) {
        0 -> {
            StepHeaderCard(
                icon = Icons.Rounded.WaterDrop,
                stepTitle = "Collect Water Sample",
                subtitle = "Fill test tubes from $tankName",
                bodyText = if (isExperiencedKeeper) {
                    "Rinse tubes with tank water, fill each to the 5 mL line from mid-water column away from filter return."
                } else {
                    "Rinse your clean glass test tubes with a splash of tank water first so there's no leftover residue. Fill each tube to the 5 mL line from the middle of the tank—avoid skimming directly off the surface or right next to the filter output."
                }
            )
            if (!isExperiencedKeeper) {
                SafetyTipCard(
                    tip = "Check your thermometer while collecting the sample so you can log the current temperature with your results."
                )
            }
        }

        1 -> {
            StepHeaderCard(
                icon = Icons.Rounded.Science,
                stepTitle = "Add Reagents",
                subtitle = "Follow drop counts and shake carefully",
                bodyText = if (isExperiencedKeeper) {
                    "Hold dropper bottles strictly vertical, add exact drop counts, cap and invert/shake per kit instructions (shake Nitrate #2 vigorously for 30s)."
                } else {
                    "Hold each reagent bottle straight up and down (vertical) so every drop is the right size. Add the exact number of drops listed in your test kit booklet. For Nitrate tests, shake Bottle #2 vigorously for 30 seconds before adding, then shake the capped tube for 1 full minute."
                }
            )
            if (!isExperiencedKeeper) {
                SafetyTipCard(
                    tip = "Wash your hands after handling reagents and keep bottles tightly capped away from children and pets."
                )
            }
        }

        2 -> {
            val minutes = remainingSeconds / 60
            val seconds = remainingSeconds % 60
            val formattedTime = String.format(Locale.US, "%d:%02d", minutes, seconds)

            StepHeaderCard(
                icon = Icons.Rounded.Timer,
                stepTitle = "Wait 5 Minutes",
                subtitle = "Let colors develop fully before reading",
                bodyText = if (isExperiencedKeeper) {
                    "Wait for full color development (5:00) before comparing against chart under bright neutral light."
                } else {
                    "Some test reagents (especially Ammonia, Nitrite, and Nitrate) take a full 5 minutes to show the true color. Use the timer below, then read your tubes in bright, neutral lighting."
                }
            )

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(
                    1.dp,
                    if (isTimerRunning) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    }
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = if (remainingSeconds == 0) "Time's up — read results!" else "Development Timer",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (remainingSeconds == 0) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                    Text(
                        text = formattedTime,
                        fontSize = 52.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        color = if (remainingSeconds == 0) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        }
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilledTonalButton(onClick = onToggleTimer) {
                            Icon(
                                imageVector = if (isTimerRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                when {
                                    isTimerRunning -> "Pause"
                                    remainingSeconds == 0 -> "Restart"
                                    remainingSeconds < WATER_TEST_TIMER_SECONDS -> "Resume"
                                    else -> "Start"
                                }
                            )
                        }
                        OutlinedButton(onClick = onResetTimer) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Reset")
                        }
                    }
                }
            }
        }

        else -> {
            StepHeaderCard(
                icon = Icons.Rounded.CheckCircle,
                stepTitle = "Log Results",
                subtitle = "Record readings for $tankName",
                bodyText = if (isExperiencedKeeper) {
                    "Compare tubes against chart on white card. Tap Log Results to save parameters."
                } else {
                    "Hold each tube against the white area next to the color chart (without pressing it flat against the card) in bright light. Tap \"Log Results\" below to open your water test form and save today's numbers—AquaTrack will use your new Nitrate reading to help scale future water changes."
                }
            )
            if (!isExperiencedKeeper) {
                SafetyTipCard(
                    tip = "Rinse your test tubes thoroughly with tap water right after logging so stains don't affect your next reading."
                )
            }
        }
    }
}

@Composable
private fun StepHeaderCard(
    icon: ImageVector,
    stepTitle: String,
    subtitle: String,
    bodyText: String
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stepTitle,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Text(
                text = bodyText,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                lineHeight = 24.sp
            )
        }
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    detail: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SafetyTipCard(tip: String) {
    val statuses = AquaTrackThemeTokens.statusColors
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = statuses.caution.container.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, statuses.caution.accent.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = statuses.caution.accent,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = tip,
                style = MaterialTheme.typography.bodySmall,
                color = statuses.caution.content,
                lineHeight = 19.sp
            )
        }
    }
}
