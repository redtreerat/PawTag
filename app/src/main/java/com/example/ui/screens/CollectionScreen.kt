package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.TaggedFursonaEntity
import com.example.ui.CollectionFilter
import com.example.ui.PawTagUiState
import com.example.ui.components.SonaAvatar
import com.example.ui.theme.DiscordBlurple
import com.example.ui.theme.SonaAccentPalette
import com.example.ui.theme.TelegramBlue
import java.text.DateFormat
import java.util.Date

@Composable
fun CollectionScreen(
    uiState: PawTagUiState,
    isExpandedWidth: Boolean,
    onSearchQueryChange: (String) -> Unit,
    onSelectFilter: (CollectionFilter) -> Unit,
    onSelectSpecies: (String?) -> Unit,
    onToggleFavorite: (TaggedFursonaEntity) -> Unit,
    onOpenTaggedDetail: (String) -> Unit,
    onGoToNfc: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val allTagged = uiState.taggedFursonas
    val filtered = uiState.filteredTagged

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        if (allTagged.isEmpty()) {
            EmptyCollectionState(
                onGoToNfc = onGoToNfc,
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxSize()
                    .padding(20.dp),
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = if (isExpandedWidth) 960.dp else 680.dp)
                    .fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Header
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = stringResource(R.string.collection_title),
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = "Every fursona you have booped and collected",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                // Stats Row
                item {
                    val uniqueSpecies = allTagged.map { it.species.lowercase() }.distinct().size
                    val favCount = allTagged.count { it.isFavorite }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CollectionStatPill(
                            label = stringResource(R.string.stat_tagged),
                            value = allTagged.size.toString(),
                            modifier = Modifier.weight(1f),
                        )
                        CollectionStatPill(
                            label = stringResource(R.string.stat_species),
                            value = uniqueSpecies.toString(),
                            modifier = Modifier.weight(1f),
                        )
                        CollectionStatPill(
                            label = stringResource(R.string.stat_favorites),
                            value = favCount.toString(),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                // Search bar
                item {
                    OutlinedTextField(
                        value = uiState.searchQuery,
                        onValueChange = onSearchQueryChange,
                        placeholder = { Text(stringResource(R.string.collection_search_placeholder)) },
                        leadingIcon = {
                            Icon(Icons.Filled.Search, contentDescription = null)
                        },
                        trailingIcon = if (uiState.searchQuery.isNotEmpty()) {
                            {
                                IconButton(onClick = { onSearchQueryChange("") }) {
                                    Icon(Icons.Filled.Close, contentDescription = "Clear search")
                                }
                            }
                        } else null,
                        singleLine = true,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("collection_search_input"),
                    )
                }

                // Filter Chips (All, Favorites, Dynamic Species)
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            FilterChip(
                                selected = uiState.collectionFilter == CollectionFilter.ALL &&
                                    uiState.selectedSpeciesFilter == null,
                                onClick = {
                                    onSelectFilter(CollectionFilter.ALL)
                                    onSelectSpecies(null)
                                },
                                label = { Text(stringResource(R.string.collection_filter_all)) },
                                modifier = Modifier.testTag("filter_all_chip"),
                            )
                        }
                        item {
                            FilterChip(
                                selected = uiState.collectionFilter == CollectionFilter.FAVORITES,
                                onClick = {
                                    val next = if (uiState.collectionFilter == CollectionFilter.FAVORITES) {
                                        CollectionFilter.ALL
                                    } else {
                                        CollectionFilter.FAVORITES
                                    }
                                    onSelectFilter(next)
                                },
                                label = { Text(stringResource(R.string.collection_filter_favorites)) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.Favorite,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                },
                                modifier = Modifier.testTag("filter_favorites_chip"),
                            )
                        }
                        items(uiState.availableSpecies) { species ->
                            FilterChip(
                                selected = uiState.selectedSpeciesFilter.equals(species, ignoreCase = true),
                                onClick = { onSelectSpecies(species) },
                                label = { Text(species) },
                            )
                        }
                    }
                }

                if (filtered.isEmpty()) {
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(22.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                        ) {
                            Text(
                                text = stringResource(R.string.collection_no_matches),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(28.dp),
                            )
                        }
                    }
                } else if (isExpandedWidth) {
                    val rows = filtered.chunked(2)
                    items(rows, key = { row -> row.joinToString("_") { it.id } }) { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            pair.forEach { tagged ->
                                TaggedFursonaCard(
                                    tagged = tagged,
                                    onClick = { onOpenTaggedDetail(tagged.id) },
                                    onToggleFavorite = { onToggleFavorite(tagged) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (pair.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                } else {
                    items(filtered, key = { it.id }) { tagged ->
                        TaggedFursonaCard(
                            tagged = tagged,
                            onClick = { onOpenTaggedDetail(tagged.id) },
                            onToggleFavorite = { onToggleFavorite(tagged) },
                        )
                    }
                }

                item { Spacer(modifier = Modifier.height(16.dp)) }
            }
        }
    }
}

@Composable
private fun CollectionStatPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun TaggedFursonaCard(
    tagged: TaggedFursonaEntity,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = SonaAccentPalette.resolve(tagged.accentColorKey)
    val dateLabel = DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(tagged.lastTaggedAt))

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
            .testTag("tagged_card_${tagged.id}"),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, accent.primary.copy(alpha = 0.45f)),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Top accent ribbon
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .background(Brush.horizontalGradient(listOf(accent.primary, accent.secondary)))
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SonaAvatar(
                    name = tagged.name,
                    photoPath = tagged.localPhotoPath,
                    accentKey = tagged.accentColorKey,
                    photoUrl = tagged.avatarUrl,
                    preferLocal = true,
                    size = 60.dp,
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = tagged.name,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (tagged.tagCount > 1) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = accent.secondary.copy(alpha = 0.2f),
                            ) {
                                Text(
                                    text = "${tagged.tagCount}x",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accent.secondary,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }

                    Text(
                        text = listOf(tagged.species, tagged.pronouns)
                            .filter { it.isNotBlank() }
                            .joinToString(" • "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = accent.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )

                    if (tagged.tagline.isNotBlank()) {
                        Text(
                            text = tagged.tagline,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(top = 2.dp),
                    ) {
                        if (tagged.telegramLink.isNotBlank()) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Has Telegram link",
                                tint = TelegramBlue,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                        if (tagged.discordLink.isNotBlank()) {
                            Icon(
                                imageVector = Icons.Filled.Forum,
                                contentDescription = "Has Discord link",
                                tint = DiscordBlurple,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                        Text(
                            text = "Tagged $dateLabel",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier.testTag("favorite_toggle_${tagged.id}"),
                ) {
                    Icon(
                        imageVector = if (tagged.isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        contentDescription = if (tagged.isFavorite) "Remove from favorites" else "Add to favorites",
                        tint = if (tagged.isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyCollectionState(
    onGoToNfc: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(30.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_empty_collection_1796237643818),
                    contentDescription = "Two fursona friends tapping phones with NFC",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp),
                )
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = stringResource(R.string.collection_empty_title),
                        style = MaterialTheme.typography.headlineMedium,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = stringResource(R.string.collection_empty_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Button(
                        onClick = onGoToNfc,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("empty_collection_nfc_button"),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Icon(Icons.Filled.Nfc, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.action_go_to_nfc))
                    }
                }
            }
        }
    }
}
