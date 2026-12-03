package com.example.ui.screens

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.data.FursonaPresets
import com.example.data.ImageUrlHelper
import com.example.data.MyFursonaEntity
import com.example.ui.components.SonaAvatar
import com.example.ui.components.rememberMultiPhotoPicker
import com.example.ui.components.rememberSinglePhotoPicker
import com.example.ui.theme.DiscordBlurple
import com.example.ui.theme.SonaAccentPalette
import com.example.ui.theme.TelegramBlue
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EditSonaScreen(
    existingSonaId: String?,
    loadFursona: suspend (String) -> MyFursonaEntity?,
    importPhoto: suspend (Uri) -> Result<String>,
    onSave: (
        existingId: String?,
        name: String,
        species: String,
        pronouns: String,
        tagline: String,
        bio: String,
        traits: List<String>,
        telegramLink: String,
        discordLink: String,
        accentColorKey: String,
        avatarPath: String,
        galleryPaths: List<String>,
        avatarUrl: String,
        refImageUrls: List<String>,
    ) -> Unit,
    onFeedback: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val stringListSaver = remember {
        listSaver<List<String>, String>(
            save = { it },
            restore = { it.toList() },
        )
    }

    var name by rememberSaveable { mutableStateOf("") }
    var species by rememberSaveable { mutableStateOf("") }
    var pronouns by rememberSaveable { mutableStateOf("") }
    var tagline by rememberSaveable { mutableStateOf("") }
    var bio by rememberSaveable { mutableStateOf("") }
    var telegramLink by rememberSaveable { mutableStateOf("") }
    var discordLink by rememberSaveable { mutableStateOf("") }
    var accentKey by rememberSaveable { mutableStateOf("coral") }
    var traits by rememberSaveable(stateSaver = stringListSaver) { mutableStateOf(emptyList()) }
    var customTrait by rememberSaveable { mutableStateOf("") }
    var avatarPath by rememberSaveable { mutableStateOf("") }
    var galleryPaths by rememberSaveable(stateSaver = stringListSaver) { mutableStateOf(emptyList()) }
    var avatarUrl by rememberSaveable { mutableStateOf("") }
    var refImageUrls by rememberSaveable(stateSaver = stringListSaver) { mutableStateOf(emptyList()) }
    var newRefUrlInput by rememberSaveable { mutableStateOf("") }
    var nameError by remember { mutableStateOf(false) }
    var speciesError by remember { mutableStateOf(false) }
    var avatarUrlError by remember { mutableStateOf(false) }
    var refUrlError by remember { mutableStateOf(false) }
    var isImportingPhoto by remember { mutableStateOf(false) }
    var loaded by rememberSaveable { mutableStateOf(existingSonaId.isNullOrBlank()) }

    LaunchedEffect(existingSonaId) {
        if (!loaded && !existingSonaId.isNullOrBlank()) {
            loadFursona(existingSonaId)?.let { sona ->
                name = sona.name
                species = sona.species
                pronouns = sona.pronouns
                tagline = sona.tagline
                bio = sona.bio
                telegramLink = sona.telegramLink
                discordLink = sona.discordLink
                accentKey = sona.accentColorKey
                traits = sona.traitsList()
                avatarPath = sona.avatarPath
                galleryPaths = sona.galleryPaths()
                avatarUrl = sona.avatarUrl
                refImageUrls = sona.refImageUrls()
            }
            loaded = true
        }
    }

    val avatarPicker = rememberSinglePhotoPicker(
        onPhotoPicked = { uri ->
            scope.launch {
                isImportingPhoto = true
                importPhoto(uri).fold(
                    onSuccess = { savedPath ->
                        avatarPath = savedPath
                        if (savedPath !in galleryPaths) {
                            galleryPaths = listOf(savedPath) + galleryPaths
                        }
                        onFeedback("Profile picture updated.")
                    },
                    onFailure = { error ->
                        onFeedback(error.message ?: "Could not import selected profile picture.")
                    },
                )
                isImportingPhoto = false
            }
        },
        onPickerUnavailable = onFeedback,
    )

    val galleryPicker = rememberMultiPhotoPicker(
        maxItems = 6,
        onPhotosPicked = { uris ->
            scope.launch {
                isImportingPhoto = true
                val imported = mutableListOf<String>()
                var failedCount = 0
                uris.forEach { uri ->
                    importPhoto(uri).fold(
                        onSuccess = { imported.add(it) },
                        onFailure = { failedCount++ },
                    )
                }
                if (imported.isNotEmpty()) {
                    galleryPaths = (galleryPaths + imported).distinct()
                    if (avatarPath.isBlank()) {
                        avatarPath = imported.first()
                    }
                    onFeedback(
                        if (imported.size == 1) "Added 1 reference photo."
                        else "Added ${imported.size} reference photos."
                    )
                } else if (failedCount > 0) {
                    onFeedback("Could not import the selected image. Try another photo or format.")
                }
                isImportingPhoto = false
            }
        },
        onPickerUnavailable = onFeedback,
    )

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (existingSonaId.isNullOrBlank()) {
                            stringResource(R.string.edit_sona_create_title)
                        } else {
                            stringResource(R.string.edit_sona_edit_title)
                        }
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("edit_sona_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Navigate back",
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { innerPadding ->
        if (!loaded) return@Scaffold

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Avatar uploader + live identity preview
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(
                            1.5.dp,
                            SonaAccentPalette.resolve(accentKey).primary.copy(alpha = 0.6f),
                        ),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                            ) {
                                SonaAvatar(
                                    name = name.ifBlank { "Sona" },
                                    photoPath = avatarPath,
                                    accentKey = accentKey,
                                    photoUrl = avatarUrl,
                                    size = 80.dp,
                                    modifier = Modifier.clickable(enabled = !isImportingPhoto) {
                                        avatarPicker.launchPhotoPicker()
                                    },
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = name.ifBlank { "Your Fursona" },
                                        style = MaterialTheme.typography.titleLarge,
                                    )
                                    Text(
                                        text = listOf(species.ifBlank { "Species" }, pronouns)
                                            .filter { it.isNotBlank() }
                                            .joinToString(" • "),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        FilledTonalButton(
                                            onClick = { avatarPicker.launchPhotoPicker() },
                                            enabled = !isImportingPhoto,
                                            modifier = Modifier.testTag("upload_avatar_button"),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                        ) {
                                            if (isImportingPhoto) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(16.dp),
                                                    strokeWidth = 2.dp,
                                                )
                                            } else {
                                                Icon(
                                                    imageVector = Icons.Filled.AddPhotoAlternate,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(text = "Photos", maxLines = 1)
                                        }
                                        OutlinedButton(
                                            onClick = { avatarPicker.launchFileBrowser() },
                                            enabled = !isImportingPhoto,
                                            modifier = Modifier.testTag("upload_avatar_files_button"),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.FolderOpen,
                                                contentDescription = "Pick avatar from files",
                                                modifier = Modifier.size(18.dp),
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(text = "Files", maxLines = 1)
                                        }
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = avatarUrl,
                                onValueChange = {
                                    avatarUrl = it.take(ImageUrlHelper.MAX_URL_LENGTH)
                                    avatarUrlError = avatarUrl.isNotBlank() &&
                                        !ImageUrlHelper.isValidHttpsImageUrl(avatarUrl)
                                },
                                label = { Text(stringResource(R.string.field_avatar_url_label)) },
                                placeholder = { Text(stringResource(R.string.field_avatar_url_placeholder)) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.Link,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary,
                                    )
                                },
                                trailingIcon = if (avatarUrl.isNotEmpty()) {
                                    {
                                        IconButton(
                                            onClick = {
                                                avatarUrl = ""
                                                avatarUrlError = false
                                            },
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Close,
                                                contentDescription = "Clear profile picture link",
                                            )
                                        }
                                    }
                                } else null,
                                isError = avatarUrlError,
                                supportingText = {
                                    Text(
                                        text = if (avatarUrlError) {
                                            stringResource(R.string.error_invalid_image_url)
                                        } else {
                                            stringResource(R.string.field_avatar_url_helper)
                                        }
                                    )
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("sona_avatar_url_input"),
                            )
                        }
                    }
                }

                // Core Info Fields
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            value = name,
                            onValueChange = {
                                name = it.take(40)
                                nameError = false
                            },
                            label = { Text(stringResource(R.string.field_name_label)) },
                            placeholder = { Text(stringResource(R.string.field_name_placeholder)) },
                            isError = nameError,
                            supportingText = if (nameError) {
                                { Text(stringResource(R.string.error_name_required)) }
                            } else null,
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sona_name_input"),
                        )

                        OutlinedTextField(
                            value = species,
                            onValueChange = {
                                species = it.take(36)
                                speciesError = false
                            },
                            label = { Text(stringResource(R.string.field_species_label)) },
                            placeholder = { Text(stringResource(R.string.field_species_placeholder)) },
                            isError = speciesError,
                            supportingText = if (speciesError) {
                                { Text(stringResource(R.string.error_species_required)) }
                            } else null,
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sona_species_input"),
                        )

                        // Quick species picker chips
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(FursonaPresets.speciesSuggestions) { suggestion ->
                                FilterChip(
                                    selected = species.equals(suggestion, ignoreCase = true),
                                    onClick = {
                                        species = suggestion
                                        speciesError = false
                                    },
                                    label = { Text(suggestion) },
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            OutlinedTextField(
                                value = pronouns,
                                onValueChange = { pronouns = it.take(24) },
                                label = { Text(stringResource(R.string.field_pronouns_label)) },
                                placeholder = { Text(stringResource(R.string.field_pronouns_placeholder)) },
                                singleLine = true,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("sona_pronouns_input"),
                            )
                        }

                        OutlinedTextField(
                            value = tagline,
                            onValueChange = { tagline = it.take(90) },
                            label = { Text(stringResource(R.string.field_tagline_label)) },
                            placeholder = { Text(stringResource(R.string.field_tagline_placeholder)) },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sona_tagline_input"),
                        )

                        OutlinedTextField(
                            value = bio,
                            onValueChange = { bio = it.take(260) },
                            label = { Text(stringResource(R.string.field_bio_label)) },
                            placeholder = { Text(stringResource(R.string.field_bio_placeholder)) },
                            minLines = 3,
                            maxLines = 5,
                            supportingText = { Text("${bio.length}/260") },
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sona_bio_input"),
                        )
                    }
                }

                // Social Links (Telegram & Discord)
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = "Telegram & Discord Links",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        OutlinedTextField(
                            value = telegramLink,
                            onValueChange = { telegramLink = it.take(80) },
                            label = { Text(stringResource(R.string.field_telegram_label)) },
                            placeholder = { Text(stringResource(R.string.field_telegram_placeholder)) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Send,
                                    contentDescription = null,
                                    tint = TelegramBlue,
                                )
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sona_telegram_input"),
                        )
                        OutlinedTextField(
                            value = discordLink,
                            onValueChange = { discordLink = it.take(80) },
                            label = { Text(stringResource(R.string.field_discord_label)) },
                            placeholder = { Text(stringResource(R.string.field_discord_placeholder)) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Forum,
                                    contentDescription = null,
                                    tint = DiscordBlurple,
                                )
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sona_discord_input"),
                        )
                    }
                }

                // Badge Accent Color Selector
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = stringResource(R.string.field_accent_label),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(SonaAccentPalette.presets, key = { it.key }) { preset ->
                                val selected = preset.key == accentKey
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(CircleShape)
                                            .background(
                                                Brush.linearGradient(listOf(preset.primary, preset.secondary))
                                            )
                                            .border(
                                                width = if (selected) 3.dp else 1.dp,
                                                color = if (selected) Color.White else Color.White.copy(alpha = 0.25f),
                                                shape = CircleShape,
                                            )
                                            .clickable { accentKey = preset.key }
                                            .testTag("accent_swatch_${preset.key}"),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (selected) {
                                            Icon(
                                                imageVector = Icons.Filled.Check,
                                                contentDescription = "${preset.label} selected",
                                                tint = Color.White,
                                            )
                                        }
                                    }
                                    Text(
                                        text = preset.label.substringBefore(" "),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }

                // Traits & Con Badges
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "${stringResource(R.string.field_traits_label)} (${traits.size}/6)",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            (FursonaPresets.traitSuggestions + traits).distinct().forEach { trait ->
                                val selected = trait in traits
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        traits = if (selected) {
                                            traits - trait
                                        } else if (traits.size < 6) {
                                            traits + trait
                                        } else {
                                            traits
                                        }
                                    },
                                    label = { Text(trait) },
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            OutlinedTextField(
                                value = customTrait,
                                onValueChange = { customTrait = it.take(24) },
                                placeholder = { Text(stringResource(R.string.field_custom_trait_placeholder)) },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f),
                            )
                            FilledTonalButton(
                                onClick = {
                                    val cleaned = customTrait.trim()
                                    if (cleaned.isNotEmpty() && cleaned !in traits && traits.size < 6) {
                                        traits = traits + cleaned
                                        customTrait = ""
                                    }
                                },
                                enabled = customTrait.isNotBlank() && traits.size < 6,
                                modifier = Modifier.height(52.dp),
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = "Add trait")
                            }
                        }
                    }
                }

                // Gallery Ref Sheet Uploader inside editor
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.section_gallery),
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.weight(1f),
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                FilledTonalButton(
                                    onClick = { galleryPicker.launchPhotoPicker() },
                                    enabled = !isImportingPhoto,
                                    modifier = Modifier.testTag("editor_add_gallery_button"),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                ) {
                                    Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(text = "Photos", maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = { galleryPicker.launchFileBrowser() },
                                    enabled = !isImportingPhoto,
                                    modifier = Modifier.testTag("editor_add_gallery_files_button"),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.FolderOpen,
                                        contentDescription = "Add reference photos from files",
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(text = "Files", maxLines = 1)
                                }
                            }
                        }
                        val validGallery = galleryPaths.filter { File(it).exists() }
                        if (validGallery.isNotEmpty()) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                items(validGallery, key = { it }) { path ->
                                    val isCurrentAvatar = path == avatarPath
                                    Box(
                                        modifier = Modifier
                                            .size(96.dp)
                                            .clip(RoundedCornerShape(16.dp))
                                            .clickable {
                                                avatarPath = path
                                                onFeedback("Selected as profile picture.")
                                            },
                                    ) {
                                        AsyncImage(
                                            model = File(path),
                                            contentDescription = "Uploaded fursona photo",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                        if (isCurrentAvatar) {
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.TopStart)
                                                    .padding(5.dp)
                                                    .size(22.dp)
                                                    .clip(CircleShape)
                                                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.72f)),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.Star,
                                                    contentDescription = "Profile picture",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(14.dp),
                                                )
                                            }
                                        }
                                        IconButton(
                                            onClick = {
                                                galleryPaths = galleryPaths.filterNot { it == path }
                                                if (avatarPath == path) {
                                                    avatarPath = galleryPaths.firstOrNull().orEmpty()
                                                }
                                            },
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(4.dp)
                                                .size(28.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.68f)),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Close,
                                                contentDescription = "Remove photo",
                                                tint = Color.White,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        // Remote Reference Picture Links (Shared via NFC)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "${stringResource(R.string.section_ref_image_links)} (${refImageUrls.size}/${ImageUrlHelper.MAX_REF_URLS})",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            OutlinedTextField(
                                value = newRefUrlInput,
                                onValueChange = {
                                    newRefUrlInput = it.take(ImageUrlHelper.MAX_URL_LENGTH)
                                    refUrlError = false
                                },
                                placeholder = { Text(stringResource(R.string.field_ref_url_placeholder)) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.Link,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary,
                                    )
                                },
                                isError = refUrlError,
                                supportingText = if (refUrlError) {
                                    { Text(stringResource(R.string.error_invalid_image_url)) }
                                } else null,
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("sona_ref_url_input"),
                            )
                            FilledTonalButton(
                                onClick = {
                                    val candidate = newRefUrlInput.trim()
                                    if (!ImageUrlHelper.isValidHttpsImageUrl(candidate)) {
                                        refUrlError = true
                                    } else if (refImageUrls.size < ImageUrlHelper.MAX_REF_URLS) {
                                        if (candidate !in refImageUrls) {
                                            refImageUrls = refImageUrls + candidate
                                        }
                                        if (avatarUrl.isBlank()) {
                                            avatarUrl = candidate
                                            avatarUrlError = false
                                        }
                                        newRefUrlInput = ""
                                        refUrlError = false
                                    }
                                },
                                enabled = newRefUrlInput.isNotBlank() && refImageUrls.size < ImageUrlHelper.MAX_REF_URLS,
                                modifier = Modifier
                                    .height(54.dp)
                                    .testTag("add_ref_url_button"),
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.action_add_image_link))
                            }
                        }

                        if (refImageUrls.isNotEmpty()) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                items(refImageUrls, key = { it }) { url ->
                                    val isCurrentAvatarUrl = url == avatarUrl.trim()
                                    val request = remember(context, url) {
                                        ImageRequest.Builder(context)
                                            .data(url)
                                            .crossfade(true)
                                            .build()
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(96.dp)
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                            .clickable {
                                                avatarUrl = url
                                                avatarUrlError = false
                                                onFeedback("Selected link as NFC profile picture.")
                                            },
                                    ) {
                                        SubcomposeAsyncImage(
                                            model = request,
                                            contentDescription = "Linked reference image",
                                            contentScale = ContentScale.Crop,
                                            loading = {
                                                Box(
                                                    modifier = Modifier.fillMaxSize(),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    CircularProgressIndicator(
                                                        modifier = Modifier.size(22.dp),
                                                        strokeWidth = 2.dp,
                                                    )
                                                }
                                            },
                                            error = {
                                                Box(
                                                    modifier = Modifier.fillMaxSize(),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.BrokenImage,
                                                        contentDescription = "Failed to load image link",
                                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    )
                                                }
                                            },
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                        Surface(
                                            modifier = Modifier
                                                .align(Alignment.BottomStart)
                                                .padding(4.dp),
                                            shape = RoundedCornerShape(50),
                                            color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.72f),
                                        ) {
                                            Text(
                                                text = if (isCurrentAvatarUrl) "Avatar" else "NFC",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.White,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                refImageUrls = refImageUrls.filterNot { it == url }
                                            },
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(4.dp)
                                                .size(28.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.68f)),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Close,
                                                contentDescription = "Remove image link",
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

                // Save Button
                item {
                    Spacer(modifier = Modifier.height(4.dp))
                    Button(
                        onClick = {
                            val trimmedName = name.trim()
                            val trimmedSpecies = species.trim()
                            val trimmedAvatarUrl = avatarUrl.trim()
                            val pendingRef = newRefUrlInput.trim()

                            nameError = trimmedName.isEmpty()
                            speciesError = trimmedSpecies.isEmpty()
                            avatarUrlError = trimmedAvatarUrl.isNotEmpty() &&
                                !ImageUrlHelper.isValidHttpsImageUrl(trimmedAvatarUrl)
                            refUrlError = pendingRef.isNotEmpty() &&
                                !ImageUrlHelper.isValidHttpsImageUrl(pendingRef)

                            if (!nameError && !speciesError && !avatarUrlError && !refUrlError) {
                                val finalRefUrls = if (pendingRef.isNotEmpty()) {
                                    ImageUrlHelper.sanitizeUrlList(refImageUrls + pendingRef)
                                } else {
                                    ImageUrlHelper.sanitizeUrlList(refImageUrls)
                                }
                                onSave(
                                    existingSonaId,
                                    trimmedName,
                                    trimmedSpecies,
                                    pronouns,
                                    tagline,
                                    bio,
                                    traits,
                                    telegramLink,
                                    discordLink,
                                    accentKey,
                                    avatarPath,
                                    galleryPaths,
                                    trimmedAvatarUrl,
                                    finalRefUrls,
                                )
                            }
                        },
                        enabled = !isImportingPhoto,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("save_sona_button"),
                        shape = RoundedCornerShape(18.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.action_save),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                    Spacer(modifier = Modifier.height(24.dp))
                }
            }
        }
    }
}
