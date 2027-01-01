package com.chrittershomelab.aquarium.admin

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SetMeal
import androidx.compose.material.icons.filled.Water
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.chrittershomelab.aquarium.data.remote.SpeciesPhotoRepository
import com.chrittershomelab.aquarium.ui.theme.StatusCautionAccent
import com.chrittershomelab.aquarium.ui.theme.StatusCautionBg
import com.chrittershomelab.aquarium.ui.theme.StatusCautionText
import com.chrittershomelab.aquarium.ui.theme.StatusDangerAccent
import com.chrittershomelab.aquarium.ui.theme.StatusDangerBg
import com.chrittershomelab.aquarium.ui.theme.StatusDangerText
import com.chrittershomelab.aquarium.ui.theme.StatusModerateAccent
import com.chrittershomelab.aquarium.ui.theme.StatusModerateBg
import com.chrittershomelab.aquarium.ui.theme.StatusModerateText
import com.chrittershomelab.aquarium.ui.theme.StatusNeutralBg
import com.chrittershomelab.aquarium.ui.theme.StatusNeutralText
import com.chrittershomelab.aquarium.ui.theme.StatusOptimalAccent
import com.chrittershomelab.aquarium.ui.theme.StatusOptimalBg
import com.chrittershomelab.aquarium.ui.theme.StatusOptimalText
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.round

/**
 * Two-screen strictly read-only Admin Tank Explorer flow:
 * 1) Searchable, sortable directory of all users' tanks (public and private)
 * 2) Tank detail view with hero photo banner, species thumbnails & filter chips,
 *    mini trend charts, and color-coded water parameter log cards.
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
    var sortOrder by remember { mutableStateOf(AdminSortOrder.RECENTLY_UPDATED) }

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

    val closeDetail: () -> Unit = {
        selectedTankSummary = null
        selectedTankDetail = null
        detailError = null
    }

    BackHandler(enabled = true) {
        if (selectedTankSummary != null) {
            closeDetail()
        } else {
            onClose()
        }
    }

    val activeSummary = selectedTankSummary
    if (activeSummary != null) {
        AdminTankDetailScreen(
            serverUrl = serverUrl,
            fallbackTitle = activeSummary.name,
            detail = selectedTankDetail,
            isLoading = isLoadingDetail,
            errorMessage = detailError,
            onBack = closeDetail,
            onRefresh = { loadDetail(activeSummary) }
        )
    } else {
        AdminTankDirectoryScreen(
            serverUrl = serverUrl,
            tanks = tanks,
            isLoading = isLoadingList,
            errorMessage = listError,
            searchQuery = searchQuery,
            onSearchQueryChange = { searchQuery = it },
            visibilityFilter = visibilityFilter,
            onVisibilityFilterChange = { visibilityFilter = it },
            sortOrder = sortOrder,
            onSortOrderChange = { sortOrder = it },
            onSelectTank = { loadDetail(it) },
            onRefresh = { loadDirectory() },
            onClose = onClose
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun AdminTankDirectoryScreen(
    serverUrl: String,
    tanks: List<AdminTankSummary>,
    isLoading: Boolean,
    errorMessage: String?,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    visibilityFilter: AdminVisibilityFilter,
    onVisibilityFilterChange: (AdminVisibilityFilter) -> Unit,
    sortOrder: AdminSortOrder,
    onSortOrderChange: (AdminSortOrder) -> Unit,
    onSelectTank: (AdminTankSummary) -> Unit,
    onRefresh: () -> Unit,
    onClose: () -> Unit
) {
    var sortMenuExpanded by remember { mutableStateOf(false) }

    val filteredTanks = remember(tanks, searchQuery, visibilityFilter, sortOrder) {
        val query = searchQuery.trim().lowercase()
        val matched = tanks.filter { tank ->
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

        when (sortOrder) {
            AdminSortOrder.RECENTLY_UPDATED ->
                matched.sortedWith(compareByDescending<AdminTankSummary> { it.updatedAt }.thenBy { it.name.lowercase() })
            AdminSortOrder.MOST_SPECIES ->
                matched.sortedWith(compareByDescending<AdminTankSummary> { it.speciesCount }.thenBy { it.name.lowercase() })
            AdminSortOrder.MOST_LOGS ->
                matched.sortedWith(compareByDescending<AdminTankSummary> { it.waterLogCount }.thenBy { it.name.lowercase() })
            AdminSortOrder.OWNER_AZ ->
                matched.sortedWith(compareBy<AdminTankSummary> { it.ownerName.lowercase() }.thenBy { it.name.lowercase() })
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
                            text = "Read-only directory · ${tanks.size} tank${if (tanks.size == 1) "" else "s"}",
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
                    Box {
                        IconButton(onClick = { sortMenuExpanded = true }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Sort,
                                contentDescription = "Sort tanks"
                            )
                        }
                        DropdownMenu(
                            expanded = sortMenuExpanded,
                            onDismissRequest = { sortMenuExpanded = false }
                        ) {
                            AdminSortOrder.entries.forEach { option ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = option.label,
                                            fontWeight = if (option == sortOrder) FontWeight.SemiBold else FontWeight.Normal,
                                            color = if (option == sortOrder) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                        )
                                    },
                                    onClick = {
                                        onSortOrderChange(option)
                                        sortMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }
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
                },
                shape = RoundedCornerShape(12.dp)
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FlowRow(
                    modifier = Modifier.weight(1f),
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
            }

            Text(
                text = "Sorted by: ${sortOrder.label}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp, bottom = 8.dp)
            )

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
                                serverUrl = serverUrl,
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
    serverUrl: String,
    tank: AdminTankSummary,
    onClick: () -> Unit
) {
    val sizeText = tank.size.ifBlank {
        tank.gallons?.let { "${formatAdminNumber(it)} gal" } ?: "Size unset"
    }
    val photoModel = remember(serverUrl, tank.photoUrl) {
        resolveAdminMediaUrl(serverUrl, tank.photoUrl)
    }
    val breakdownText = remember(tank.speciesCount, tank.fishCount, tank.plantCount, tank.invertCount) {
        buildList {
            add("${tank.speciesCount} species")
            if (tank.fishCount > 0) add("${tank.fishCount} fish")
            if (tank.plantCount > 0) add("${tank.plantCount} plant${if (tank.plantCount == 1) "" else "s"}")
            if (tank.invertCount > 0) add("${tank.invertCount} invert${if (tank.invertCount == 1) "" else "s"}")
        }.joinToString(" · ")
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
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Optional tank photo thumbnail with clean fallback
            Box(
                modifier = Modifier
                    .size(58.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Water,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                    modifier = Modifier.size(26.dp)
                )
                if (!photoModel.isNullOrBlank()) {
                    AsyncImage(
                        model = photoModel,
                        contentDescription = tank.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = tank.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    VisibilityBadge(isPublic = tank.isPublicShowcase)
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = "${tank.ownerName} (#${tank.ownerId}) · $sizeText · ${tank.waterType}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(5.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    itemVerticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = breakdownText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LastTestedBadge(
                        waterLogCount = tank.waterLogCount,
                        lastTestedAt = tank.lastTestedAt
                    )
                }
            }
        }
    }
}

@Composable
private fun LastTestedBadge(
    waterLogCount: Int,
    lastTestedAt: Long?
) {
    val label: String
    val bg: Color
    val fg: Color
    if (waterLogCount <= 0 || lastTestedAt == null || lastTestedAt <= 0L) {
        label = "No logs yet"
        bg = StatusCautionBg
        fg = StatusCautionText
    } else {
        val days = ((System.currentTimeMillis() - lastTestedAt).coerceAtLeast(0L) / 86_400_000L).toInt()
        label = when {
            days <= 0 -> "Last tested: Today"
            days == 1 -> "Last tested: 1d ago"
            else -> "Last tested: ${days}d ago"
        }
        bg = StatusModerateBg
        fg = StatusModerateText
    }
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = bg
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun AdminTankDetailScreen(
    serverUrl: String,
    fallbackTitle: String,
    detail: AdminTankDetail?,
    isLoading: Boolean,
    errorMessage: String?,
    onBack: () -> Unit,
    onRefresh: () -> Unit
) {
    val context = LocalContext.current
    val dateFormatter = remember {
        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, Locale.getDefault())
    }
    var speciesFilter by remember(detail?.compositeId) { mutableStateOf(AdminSpeciesFilter.ALL) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = detail?.name ?: fallbackTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Read-only tank inspection",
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
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = errorMessage,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        OutlinedButton(onClick = onRefresh) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Retry")
                        }
                    }
                }
            }
            detail != null -> {
                val sizeText = detail.size.ifBlank {
                    detail.gallons?.let { "${formatAdminNumber(it)} gal" } ?: "Size unset"
                }
                val heroUrl = remember(serverUrl, detail.photoUrl) {
                    resolveAdminMediaUrl(serverUrl, detail.photoUrl)
                }
                val fishCount = remember(detail.species) { detail.species.count { it.type.equals("Fish", true) } }
                val plantCount = remember(detail.species) { detail.species.count { it.type.equals("Plant", true) } }
                val invertCount = remember(detail.species) { detail.species.count { it.type.equals("Invert", true) } }
                val filteredSpecies = remember(detail.species, speciesFilter) {
                    when (speciesFilter) {
                        AdminSpeciesFilter.ALL -> detail.species
                        AdminSpeciesFilter.FISH -> detail.species.filter { it.type.equals("Fish", true) }
                        AdminSpeciesFilter.PLANT -> detail.species.filter { it.type.equals("Plant", true) }
                        AdminSpeciesFilter.INVERT -> detail.species.filter { it.type.equals("Invert", true) }
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Hero photo banner matching AquaTrack tank card aesthetic
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                            )
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(176.dp)
                                    .background(
                                        Brush.linearGradient(
                                            colors = listOf(
                                                Color(0xFF07151A),
                                                Color(0xFF113440),
                                                Color(0xFF0A4F42)
                                            )
                                        )
                                    )
                            ) {
                                if (!heroUrl.isNullOrBlank()) {
                                    AsyncImage(
                                        model = heroUrl,
                                        contentDescription = detail.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.Water,
                                        contentDescription = null,
                                        tint = Color.White.copy(alpha = 0.16f),
                                        modifier = Modifier
                                            .size(84.dp)
                                            .align(Alignment.Center)
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.verticalGradient(
                                                colors = listOf(
                                                    Color.Black.copy(alpha = 0.10f),
                                                    Color(0xFF07151A).copy(alpha = 0.88f)
                                                )
                                            )
                                        )
                                )
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(12.dp)
                                ) {
                                    VisibilityBadge(isPublic = detail.isPublicShowcase)
                                }
                                Column(
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(14.dp)
                                ) {
                                    Text(
                                        text = detail.name,
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFFF2FBFC)
                                    )
                                    Spacer(modifier = Modifier.height(3.dp))
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Text(
                                            text = "Owner: ${detail.ownerName} (#${detail.ownerId})",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = Color(0xFFC8E1E6)
                                        )
                                        Text(
                                            text = sizeText,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = Color(0xFFC8E1E6)
                                        )
                                        Text(
                                            text = detail.waterType,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = Color(0xFFC8E1E6)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Species header + category filter chips
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Species (${detail.species.size})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (detail.species.isNotEmpty()) {
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    val chips = listOf(
                                        AdminSpeciesFilter.ALL to detail.species.size,
                                        AdminSpeciesFilter.FISH to fishCount,
                                        AdminSpeciesFilter.PLANT to plantCount,
                                        AdminSpeciesFilter.INVERT to invertCount
                                    )
                                    items(chips) { (filter, count) ->
                                        FilterChip(
                                            selected = speciesFilter == filter,
                                            onClick = { speciesFilter = filter },
                                            label = { Text("${filter.label} ($count)") }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (filteredSpecies.isEmpty()) {
                        item {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow
                            ) {
                                Text(
                                    text = if (detail.species.isEmpty()) {
                                        "No species recorded in this tank."
                                    } else {
                                        "No ${speciesFilter.label.lowercase()} species in this tank."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                        }
                    } else {
                        items(filteredSpecies, key = { "${it.id}_${it.name}" }) { sp ->
                            val localPhotoFile = remember(sp.imageKey) {
                                SpeciesPhotoRepository.resolveLocalPhotoFile(context, sp.imageKey)
                            }
                            val imageModel: Any? = remember(localPhotoFile, serverUrl, sp.photoUrl) {
                                localPhotoFile ?: resolveAdminMediaUrl(serverUrl, sp.photoUrl)
                            }
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                tonalElevation = 1.dp
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = when {
                                                sp.type.equals("Plant", true) -> Icons.Default.Eco
                                                sp.type.equals("Fish", true) -> Icons.Default.SetMeal
                                                else -> Icons.Default.WaterDrop
                                            },
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                            modifier = Modifier.size(20.dp)
                                        )
                                        if (imageModel != null) {
                                            AsyncImage(
                                                model = imageModel,
                                                contentDescription = sp.name,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = sp.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val sub = buildString {
                                            append(sp.type)
                                            if (!sp.scientificName.isNullOrBlank()) {
                                                append(" · ")
                                                append(sp.scientificName)
                                            }
                                        }
                                        Text(
                                            text = sub,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontStyle = if (!sp.scientificName.isNullOrBlank()) FontStyle.Italic else FontStyle.Normal,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    AssistChip(
                                        onClick = {},
                                        enabled = false,
                                        label = { Text("x${sp.count}") }
                                    )
                                }
                            }
                        }
                    }

                    // Water Parameter Logs section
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
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                                )
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(20.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.WaterDrop,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                                        modifier = Modifier.size(30.dp)
                                    )
                                    Text(
                                        text = "No water logs yet",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "When this owner logs water tests in AquaTrack, trends and parameter cards will appear here.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    } else {
                        if (detail.waterLogs.size >= 2) {
                            item {
                                AdminTrendsMiniChartRow(logs = detail.waterLogs)
                            }
                        }
                        items(detail.waterLogs, key = { "${it.id}_${it.timestampMillis}" }) { log ->
                            AdminWaterLogCard(log = log, dateFormatter = dateFormatter)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminTrendsMiniChartRow(logs: List<AdminWaterLogEntry>) {
    val chronological = remember(logs) { logs.sortedBy { it.timestampMillis } }
    val phValues = remember(chronological) { chronological.mapNotNull { it.ph } }
    val tempValues = remember(chronological) { chronological.mapNotNull { it.tempF } }
    val no3Values = remember(chronological) { chronological.mapNotNull { it.nitratePpm } }

    if (phValues.size < 2 && tempValues.size < 2 && no3Values.size < 2) return

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "Trends",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (phValues.size >= 2) {
                MiniTrendCard(
                    title = "pH",
                    latestValue = formatAdminNumber(phValues.last()),
                    values = phValues,
                    accent = StatusOptimalAccent,
                    modifier = Modifier.weight(1f)
                )
            }
            if (tempValues.size >= 2) {
                MiniTrendCard(
                    title = "Temp",
                    latestValue = "${formatAdminNumber(tempValues.last())}°",
                    values = tempValues,
                    accent = StatusModerateAccent,
                    modifier = Modifier.weight(1f)
                )
            }
            if (no3Values.size >= 2) {
                MiniTrendCard(
                    title = "NO3",
                    latestValue = formatAdminNumber(no3Values.last()),
                    values = no3Values,
                    accent = StatusCautionAccent,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun MiniTrendCard(
    title: String,
    latestValue: String,
    values: List<Double>,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = latestValue,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = accent
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp)
            ) {
                val min = values.minOrNull() ?: return@Canvas
                val max = values.maxOrNull() ?: return@Canvas
                val range = (max - min).takeIf { abs(it) > 1e-6 } ?: 1.0
                val pad = 3.dp.toPx()
                val usableW = (size.width - pad * 2f).coerceAtLeast(1f)
                val usableH = (size.height - pad * 2f).coerceAtLeast(1f)
                val path = Path()
                var lastPoint = Offset.Zero
                values.forEachIndexed { index, v ->
                    val x = pad + (index.toFloat() / (values.size - 1).coerceAtLeast(1)) * usableW
                    val normY = ((v - min) / range).toFloat()
                    val y = size.height - pad - normY * usableH
                    if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    lastPoint = Offset(x, y)
                }
                drawPath(
                    path = path,
                    color = accent,
                    style = Stroke(
                        width = 2.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
                drawCircle(
                    color = accent,
                    radius = 3.dp.toPx(),
                    center = lastPoint
                )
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
        shape = RoundedCornerShape(12.dp),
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
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                log.ph?.let { StatusParamPill("pH", formatAdminNumber(it), phStatus(it)) }
                log.tempF?.let { StatusParamPill("Temp", "${formatAdminNumber(it)}°F", tempStatus(it)) }
                log.ammoniaPpm?.let { StatusParamPill("NH3", "${formatAdminNumber(it)} ppm", nh3No2Status(it)) }
                log.nitritePpm?.let { StatusParamPill("NO2", "${formatAdminNumber(it)} ppm", nh3No2Status(it)) }
                log.nitratePpm?.let { StatusParamPill("NO3", "${formatAdminNumber(it)} ppm", no3Status(it)) }
                log.ghDgh?.let { StatusParamPill("GH", "${formatAdminNumber(it)} dGH", ParamStatus.NEUTRAL) }
                log.khDkh?.let { StatusParamPill("KH", "${formatAdminNumber(it)} dKH", ParamStatus.NEUTRAL) }
                log.tdsPpm?.let { StatusParamPill("TDS", "${formatAdminNumber(it)} ppm", ParamStatus.NEUTRAL) }
                log.phosphatePpm?.let { StatusParamPill("PO4", "${formatAdminNumber(it)} ppm", ParamStatus.NEUTRAL) }
            }
            if (log.notes.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = log.notes,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private enum class ParamStatus(val label: String, val bg: Color, val fg: Color, val accent: Color) {
    SAFE("Safe", StatusOptimalBg, StatusOptimalText, StatusOptimalAccent),
    IN_RANGE("In Range", StatusOptimalBg, StatusOptimalText, StatusOptimalAccent),
    BORDERLINE("Borderline", StatusCautionBg, StatusCautionText, StatusCautionAccent),
    HIGH("High", StatusDangerBg, StatusDangerText, StatusDangerAccent),
    NEUTRAL("", StatusNeutralBg, StatusNeutralText, StatusNeutralText)
}

private fun phStatus(ph: Double): ParamStatus = when {
    ph in 6.5..7.8 -> ParamStatus.IN_RANGE
    ph in 6.0..8.2 -> ParamStatus.BORDERLINE
    else -> ParamStatus.HIGH
}

private fun tempStatus(tempF: Double): ParamStatus = when {
    tempF in 72.0..80.0 -> ParamStatus.IN_RANGE
    tempF in 66.0..84.0 -> ParamStatus.BORDERLINE
    else -> ParamStatus.HIGH
}

private fun nh3No2Status(ppm: Double): ParamStatus = when {
    ppm <= 0.0 -> ParamStatus.SAFE
    ppm <= 0.25 -> ParamStatus.BORDERLINE
    else -> ParamStatus.HIGH
}

private fun no3Status(ppm: Double): ParamStatus = when {
    ppm <= 20.0 -> ParamStatus.SAFE
    ppm <= 40.0 -> ParamStatus.BORDERLINE
    else -> ParamStatus.HIGH
}

@Composable
private fun StatusParamPill(
    label: String,
    valueText: String,
    status: ParamStatus
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = status.bg
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "$label:",
                style = MaterialTheme.typography.labelSmall,
                color = status.fg.copy(alpha = 0.85f)
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = status.fg
            )
            if (status.label.isNotEmpty() && status != ParamStatus.SAFE && status != ParamStatus.IN_RANGE) {
                Text(
                    text = "· ${status.label}",
                    style = MaterialTheme.typography.labelSmall,
                    color = status.accent
                )
            }
        }
    }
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
                modifier = Modifier.size(12.dp),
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

private fun formatAdminNumber(value: Double): String {
    val rounded = round(value * 10.0) / 10.0
    val normalized = if (rounded == -0.0) 0.0 else rounded
    return if (normalized % 1.0 == 0.0) {
        normalized.toInt().toString()
    } else {
        String.format(Locale.US, "%.1f", normalized)
    }
}

private fun resolveAdminMediaUrl(baseUrl: String, relativeOrAbsolute: String?): String? {
    val raw = relativeOrAbsolute?.trim().orEmpty()
    if (raw.isEmpty()) return null
    if (raw.startsWith("http://", ignoreCase = true) || raw.startsWith("https://", ignoreCase = true)) {
        return raw
    }
    val base = baseUrl.trim().trimEnd('/')
    if (base.isEmpty()) return null
    return if (raw.startsWith("/")) "$base$raw" else "$base/$raw"
}
