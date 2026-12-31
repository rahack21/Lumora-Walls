package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.BundledCatalog
import com.example.data.GeneratedWallpaperRecord
import com.example.data.ResolutionTier
import com.example.data.WallpaperCategory
import com.example.data.WallpaperItem
import com.example.data.WallpaperSource
import com.example.ui.DailyGenUiState
import com.example.ui.components.ShimmerBox
import com.example.ui.components.WallpaperGridCard
import com.example.ui.theme.GlacialCyan
import com.example.ui.theme.ProAmber
import com.example.ui.theme.SuccessEmerald

@Composable
fun DailyStudioScreen(
    selectedCategory: WallpaperCategory,
    selectedResolution: ResolutionTier,
    generatedRecords: List<GeneratedWallpaperRecord>,
    favoriteIds: Set<String>,
    generationState: DailyGenUiState,
    columns: Int,
    onSelectCategory: (WallpaperCategory) -> Unit,
    onSelectResolution: (ResolutionTier) -> Unit,
    onGenerateDailyFive: () -> Unit,
    onCancelGeneration: () -> Unit,
    onDismissBanner: () -> Unit,
    onOpenWallpaper: (WallpaperItem) -> Unit,
    onToggleFavorite: (WallpaperItem) -> Unit,
    onDeleteRecord: (GeneratedWallpaperRecord) -> Unit,
    modifier: Modifier = Modifier,
) {
    val today = BundledCatalog.todayKey()
    val isBusy = generationState is DailyGenUiState.Planning || generationState is DailyGenUiState.Generating
    val categories = WallpaperCategory.generatableCategories

    val recordsSorted = generatedRecords.sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }

    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 104.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(span = { GridItemSpan(columns) }) {
            Column(modifier = Modifier.padding(top = 6.dp)) {
                Text(
                    text = stringResource(R.string.studio_title),
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.studio_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Category picker cards showing today's X/5 quota status
        items(categories, key = { "studio_cat_${it.id}" }) { cat ->
            val todayCount = generatedRecords.count {
                it.category.equals(cat.id, ignoreCase = true) && it.dateKey == today
            }
            val selected = cat == selectedCategory
            CategoryQuotaCard(
                category = cat,
                todayCount = todayCount,
                selected = selected,
                onClick = { onSelectCategory(cat) },
            )
        }

        // Quality selector & primary Generate 5 CTA
        item(span = { GridItemSpan(columns) }) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant,
                        RoundedCornerShape(22.dp),
                    ),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${selectedCategory.label} Daily Drop",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = selectedCategory.tagline,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Text(
                                text = today,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            )
                        }
                    }

                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        ResolutionTier.entries.forEachIndexed { idx, tier ->
                            SegmentedButton(
                                selected = selectedResolution == tier,
                                onClick = { onSelectResolution(tier) },
                                shape = SegmentedButtonDefaults.itemShape(idx, ResolutionTier.entries.size),
                                enabled = !isBusy,
                                modifier = Modifier.testTag("studio_res_${tier.wireValue.lowercase()}"),
                            ) {
                                Text("${tier.label} (${tier.pixelLabel})")
                            }
                        }
                    }

                    Button(
                        onClick = onGenerateDailyFive,
                        enabled = !isBusy,
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("studio_generate_five_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isBusy) "Generating…" else stringResource(R.string.studio_generate_five),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        )
                    }
                }
            }
        }

        // Live Generation Progress / Success / Error Banner
        item(span = { GridItemSpan(columns) }) {
            AnimatedVisibility(visible = generationState !is DailyGenUiState.Idle) {
                when (val state = generationState) {
                    is DailyGenUiState.Planning -> GenerationStatusCard(
                        title = stringResource(R.string.studio_planning_prompts),
                        subtitle = "Preparing 5 fresh ${state.category.label} concepts for $today…",
                        progress = null,
                        isError = false,
                        isSuccess = false,
                        onCancel = onCancelGeneration,
                        onRetry = null,
                        onDismiss = null,
                    )
                    is DailyGenUiState.Generating -> GenerationStatusCard(
                        title = stringResource(R.string.studio_generating_progress, state.completed + 1, state.total),
                        subtitle = state.currentTitle,
                        progress = state.completed.toFloat() / state.total.coerceAtLeast(1).toFloat(),
                        isError = false,
                        isSuccess = false,
                        onCancel = onCancelGeneration,
                        onRetry = null,
                        onDismiss = null,
                    )
                    is DailyGenUiState.Success -> GenerationStatusCard(
                        title = "Added ${state.count} new ${state.category.label} wallpapers",
                        subtitle = "Saved to your device vault and synced with Firestore.",
                        progress = 1f,
                        isError = false,
                        isSuccess = true,
                        onCancel = null,
                        onRetry = null,
                        onDismiss = onDismissBanner,
                    )
                    is DailyGenUiState.Error -> GenerationStatusCard(
                        title = "Generation failed",
                        subtitle = state.message,
                        progress = null,
                        isError = true,
                        isSuccess = false,
                        onCancel = null,
                        onRetry = onGenerateDailyFive,
                        onDismiss = onDismissBanner,
                    )
                    DailyGenUiState.Idle -> Unit
                }
            }
        }

        // Animated shimmer placeholders while generating
        if (generationState is DailyGenUiState.Generating) {
            val remaining = (generationState.total - generationState.completed).coerceAtLeast(1)
            items(remaining, key = { "shimmer_slot_$it" }) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ShimmerBox(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(9f / 14f),
                    )
                }
            }
        }

        // Vault section header
        item(span = { GridItemSpan(columns) }) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Generated Vault",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "${recordsSorted.size} saved",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (recordsSorted.isEmpty() && !isBusy) {
            item(span = { GridItemSpan(columns) }) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = GlacialCyan,
                            modifier = Modifier.size(36.dp),
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = stringResource(R.string.studio_empty_history),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        } else {
            items(recordsSorted, key = { it.id.ifBlank { it.localFileName } }) { record ->
                val item = WallpaperItem(
                    id = record.id.ifBlank { record.localFileName.removeSuffix(".jpg") },
                    title = record.title,
                    category = WallpaperCategory.fromId(record.category),
                    resolution = ResolutionTier.fromWire(record.resolution),
                    tags = record.tags,
                    source = WallpaperSource.LocalFile(record.localFileName),
                    dateKey = record.dateKey,
                    isDailyDrop = record.dateKey == today,
                    prompt = record.prompt,
                )
                Box {
                    WallpaperGridCard(
                        item = item,
                        isFavorited = favoriteIds.contains(item.id),
                        onClick = { onOpenWallpaper(item) },
                        onToggleFavorite = { onToggleFavorite(item) },
                        aspectRatio = 9f / 14.5f,
                    )
                    IconButton(
                        onClick = { onDeleteRecord(record) },
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(2.dp)
                            .testTag("delete_gen_${item.id}"),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.55f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = stringResource(R.string.action_delete),
                                tint = Color.White,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryQuotaCard(
    category: WallpaperCategory,
    todayCount: Int,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val complete = todayCount >= 5
    val bgBrush = if (selected) {
        Brush.linearGradient(
            listOf(
                MaterialTheme.colorScheme.primaryContainer,
                MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
            )
        )
    } else {
        Brush.linearGradient(
            listOf(
                MaterialTheme.colorScheme.surfaceContainerLow,
                MaterialTheme.colorScheme.surfaceContainer,
            )
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(bgBrush)
            .border(
                width = if (selected) 1.5.dp else 0.75.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(18.dp),
            )
            .clickable(onClick = onClick)
            .padding(14.dp)
            .testTag("studio_cat_${category.id.lowercase()}"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = category.icon,
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
            Surface(
                color = if (complete) SuccessEmerald.copy(alpha = 0.18f) else ProAmber.copy(alpha = 0.15f),
                shape = RoundedCornerShape(8.dp),
            ) {
                Text(
                    text = "$todayCount/5",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (complete) SuccessEmerald else ProAmber,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                )
            }
        }
        Text(
            text = category.label,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        LinearProgressIndicator(
            progress = { (todayCount.toFloat() / 5f).coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(4.dp)),
            color = if (complete) SuccessEmerald else MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        )
    }
}

@Composable
private fun GenerationStatusCard(
    title: String,
    subtitle: String,
    progress: Float?,
    isError: Boolean,
    isSuccess: Boolean,
    onCancel: (() -> Unit)?,
    onRetry: (() -> Unit)?,
    onDismiss: (() -> Unit)?,
) {
    val containerColor = when {
        isError -> MaterialTheme.colorScheme.errorContainer
        isSuccess -> SuccessEmerald.copy(alpha = 0.16f)
        else -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
    }
    val contentColor = when {
        isError -> MaterialTheme.colorScheme.onErrorContainer
        isSuccess -> MaterialTheme.colorScheme.onBackground
        else -> MaterialTheme.colorScheme.onPrimaryContainer
    }
    val icon = when {
        isError -> Icons.Rounded.ErrorOutline
        isSuccess -> Icons.Rounded.CheckCircle
        else -> Icons.Rounded.AutoAwesome
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = containerColor,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (isSuccess) SuccessEmerald else contentColor,
                    modifier = Modifier.size(20.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        color = contentColor,
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = contentColor.copy(alpha = 0.85f),
                    )
                }
                if (onDismiss != null) {
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.action_close),
                            tint = contentColor,
                        )
                    }
                }
            }

            if (progress == null && !isError && !isSuccess) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(4.dp)),
                )
            } else if (progress != null && !isSuccess) {
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(4.dp)),
                )
            }

            if (onCancel != null || onRetry != null) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.align(Alignment.End),
                ) {
                    if (onCancel != null) {
                        OutlinedButton(
                            onClick = onCancel,
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Text("Cancel")
                        }
                    }
                    if (onRetry != null) {
                        Button(
                            onClick = onRetry,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("studio_retry_button"),
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.studio_retry))
                        }
                    }
                }
            }
        }
    }
}
