package com.chrittershomelab.aquarium.admin

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

/**
 * Two-screen strictly read-only Admin Tank Explorer flow:
 * 1) Searchable directory of all users' tanks (public and private)
 * 2) Tank detail view with species list and chronological water parameter log
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminTankExplorerScreen(
    serverUrl: String,
    apiKey: String,
    onClose: () -> Unit
) {
    val apiClient = remember { AdminTankApiClient() }
    val scope = rememberCoroutineScope()

    var tanks by remember { mutableStateOf<List<AdminTankSummary>>(emptyList()) }
    var isLoadingList by remember { mutableStateOf(true) }
    var listError by remember { mutableStateOf<String?>(null) }

    var searchQuery by remember { mutableStateOf("") }
    var visibilityFilter by remember { mutableStateOf(AdminVisibilityFilter.ALL) }

    var selectedTankSummary by remember { mutableStateOf<AdminTankSummary?>(null) }
    var selectedTankDetail by remember { mutableStateOf<AdminTankDetail?>(null) }
    var isLoadingDetail by remember { mutableStateOf(false) }
    var detailError by remember { mutableStateOf<String?>(null) }

    fun loadDirectory() {
        scope.launch {
            isLoadingList = true
            listError = null
            apiClient.fetchAllTanks(serverUrl, apiKey)
                .onSuccess { list ->
                    tanks = list
                }
                .onFailure { err ->
                    listError = err.message ?: "Failed to load tanks."
                }
            isLoadingList = false
        }
    }

    fun loadDetail(summary: AdminTankSummary) {
        selectedTankSummary = summary
        selectedTankDetail = null
        detailError = null
        scope.launch {
            isLoadingDetail = true
            apiClient.fetchTankDetail(serverUrl, apiKey, summary.compositeId)
                .onSuccess { detail ->
                    selectedTankDetail = detail
                }
                .onFailure { err ->
                    detailError = err.message ?: "Failed to load tank details."
                }
            isLoadingDetail = false
        }
    }

    LaunchedEffect(serverUrl, apiKey) {
        loadDirectory()
    }

    val activeSummary = selectedTankSummary
    if (activeSummary != null) {
        AdminTankDetailScreen(
            fallbackTitle = activeSummary.name,
            detail = selectedTankDetail,
            isLoading = isLoadingDetail,
            errorMessage = detailError,
            onBack = {
                selectedTankSummary = null
                selectedTankDetail = null
                detailError = null
            },
            onRefresh = { loadDetail(activeSummary) }
        )
    } else {
        AdminTankDirectoryScreen(
            tanks = tanks,
            isLoading = isLoadingList,
            errorMessage = listError,
            searchQuery = searchQuery,
            onSearchQueryChange = { searchQuery = it },
            visibilityFilter = visibilityFilter,
            onVisibilityFilterChange = { visibilityFilter = it },
            onSelectTank = { loadDetail(it) },
            onRefresh = { loadDirectory() },
            onClose = onClose
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun AdminTankDirectoryScreen(
    tanks: List<AdminTankSummary>,
    isLoading: Boolean,
    errorMessage: String?,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    visibilityFilter: AdminVisibilityFilter,
    onVisibilityFilterChange: (AdminVisibilityFilter) -> Unit,
    onSelectTank: (AdminTankSummary) -> Unit,
    onRefresh: () -> Unit,
    onClose: () -> Unit
) {
    val filteredTanks = remember(tanks, searchQuery, visibilityFilter) {
        val query = searchQuery.trim().lowercase()
        tanks.filter { tank ->
            val matchesVisibility = when (visibilityFilter) {
                AdminVisibilityFilter.ALL -> true
                AdminVisibilityFilter.PUBLIC -> tank.isPublicShowcase
                AdminVisibilityFilter.PRIVATE -> !tank.isPublicShowcase
            }
            if (!matchesVisibility) return@filter false
            if (query.isEmpty()) return@filter true
            val ownerMatches = tank.ownerName.lowercase().contains(query) ||
                tank.ownerId.toString().contains(query)
            val tankMatches = tank.name.lowercase().contains(query) ||
                tank.waterType.lowercase().contains(query)
            val speciesMatches = tank.speciesNames.any { it.lowercase().contains(query) }
            ownerMatches || tankMatches || speciesMatches
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Admin: User Tanks",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Read-only directory",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to Settings"
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onRefresh) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Refresh tanks"
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text("Search owner, tank name, or species...") },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null
                    )
                }
            )

            Spacer(modifier = Modifier.height(8.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FilterChip(
                    selected = visibilityFilter == AdminVisibilityFilter.ALL,
                    onClick = { onVisibilityFilterChange(AdminVisibilityFilter.ALL) },
                    label = { Text("All (${tanks.size})") }
                )
                FilterChip(
                    selected = visibilityFilter == AdminVisibilityFilter.PUBLIC,
                    onClick = { onVisibilityFilterChange(AdminVisibilityFilter.PUBLIC) },
                    label = { Text("Public (${tanks.count { it.isPublicShowcase }})") }
                )
                FilterChip(
                    selected = visibilityFilter == AdminVisibilityFilter.PRIVATE,
                    onClick = { onVisibilityFilterChange(AdminVisibilityFilter.PRIVATE) },
                    label = { Text("Private (${tanks.count { !it.isPublicShowcase }})") }
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            when {
                isLoading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }
                errorMessage != null -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = errorMessage,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
                filteredTanks.isEmpty() -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No matching tanks found.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
                else -> {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(filteredTanks, key = { it.compositeId }) { tank ->
                            AdminTankSummaryCard(
                                tank = tank,
                                onClick = { onSelectTank(tank) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdminTankSummaryCard(
    tank: AdminTankSummary,
    onClick: () -> Unit
) {
    val sizeText = tank.size.ifBlank {
        tank.gallons?.let { g ->
            if (g % 1.0 == 0.0) "${g.toInt()} gal" else "$g gal"
        } ?: "Size unset"
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = tank.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                VisibilityBadge(isPublic = tank.isPublicShowcase)
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Owner: ${tank.ownerName} (#${tank.ownerId})",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = sizeText,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = tank.waterType,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "${tank.speciesCount} species",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "${tank.waterLogCount} logs",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun AdminTankDetailScreen(
    fallbackTitle: String,
    detail: AdminTankDetail?,
    isLoading: Boolean,
    errorMessage: String?,
    onBack: () -> Unit,
    onRefresh: () -> Unit
) {
    val dateFormatter = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = detail?.name ?: fallbackTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Read-only tank detail",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to tank list"
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onRefresh) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Refresh tank detail"
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        when {
            isLoading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            }
            errorMessage != null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = errorMessage,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
            detail != null -> {
                val sizeText = detail.size.ifBlank {
                    detail.gallons?.let { g ->
                        if (g % 1.0 == 0.0) "${g.toInt()} gal" else "$g gal"
                    } ?: "Size unset"
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                            )
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Owner: ${detail.ownerName} (#${detail.ownerId})",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium
                                    )
                                    VisibilityBadge(isPublic = detail.isPublicShowcase)
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Text(
                                        text = "ID: ${detail.id}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = sizeText,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = detail.waterType,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    item {
                        Text(
                            text = "Species (${detail.species.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    if (detail.species.isEmpty()) {
                        item {
                            Text(
                                text = "No species recorded in this tank.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        items(detail.species, key = { "${it.id}_${it.name}" }) { sp ->
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                tonalElevation = 1.dp
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = sp.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium
                                        )
                                        val sub = buildString {
                                            append(sp.type)
                                            if (!sp.scientificName.isNullOrBlank()) {
                                                append(" • ")
                                                append(sp.scientificName)
                                            }
                                        }
                                        Text(
                                            text = sub,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontStyle = if (!sp.scientificName.isNullOrBlank()) FontStyle.Italic else FontStyle.Normal,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    AssistChip(
                                        onClick = {},
                                        enabled = false,
                                        label = { Text("x${sp.count}") }
                                    )
                                }
                            }
                        }
                    }

                    item {
                        Spacer(modifier = Modifier.height(4.dp))
                        HorizontalDivider()
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Water Parameter Log (${detail.waterLogs.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    if (detail.waterLogs.isEmpty()) {
                        item {
                            Text(
                                text = "No water parameter logs recorded for this tank.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        items(detail.waterLogs, key = { "${it.id}_${it.timestampMillis}" }) { log ->
                            AdminWaterLogCard(log = log, dateFormatter = dateFormatter)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdminWaterLogCard(
    log: AdminWaterLogEntry,
    dateFormatter: DateFormat
) {
    val dateText = if (log.timestampMillis > 0L) {
        dateFormatter.format(Date(log.timestampMillis))
    } else {
        "Unknown date"
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = dateText,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                ParamChip("pH", log.ph)
                ParamChip("Temp", log.tempF, " °F")
                ParamChip("NH3", log.ammoniaPpm, " ppm")
                ParamChip("NO2", log.nitritePpm, " ppm")
                ParamChip("NO3", log.nitratePpm, " ppm")
                ParamChip("GH", log.ghDgh, " dGH")
                ParamChip("KH", log.khDkh, " dKH")
                ParamChip("TDS", log.tdsPpm, " ppm")
                ParamChip("PO4", log.phosphatePpm, " ppm")
            }
            if (log.notes.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = log.notes,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ParamChip(label: String, value: Double?, suffix: String = "") {
    if (value == null) return
    val formatted = if (value % 1.0 == 0.0) value.toInt().toString() else value.toString()
    Text(
        text = "$label: $formatted$suffix",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurface
    )
}

@Composable
private fun VisibilityBadge(isPublic: Boolean) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = if (isPublic) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHighest
        }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (isPublic) Icons.Default.Public else Icons.Default.Lock,
                contentDescription = null,
                modifier = Modifier.height(12.dp),
                tint = if (isPublic) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
            Text(
                text = if (isPublic) "Public" else "Private",
                style = MaterialTheme.typography.labelSmall,
                color = if (isPublic) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
    }
}
