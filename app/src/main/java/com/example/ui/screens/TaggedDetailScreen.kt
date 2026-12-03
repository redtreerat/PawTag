package com.example.ui.screens

import android.net.Uri
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.data.TaggedFursonaEntity
import com.example.ui.components.SonaBadgeCard
import com.example.ui.components.copyToClipboard
import com.example.ui.components.rememberSinglePhotoPicker
import kotlinx.coroutines.flow.Flow
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaggedDetailScreen(
    taggedId: String,
    taggedFlow: Flow<TaggedFursonaEntity?>,
    onToggleFavorite: (TaggedFursonaEntity) -> Unit,
    onSaveNote: (String, String) -> Unit,
    onAttachPhoto: (String, Uri) -> Unit,
    onDelete: (TaggedFursonaEntity) -> Unit,
    onFeedback: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val tagged by taggedFlow.collectAsStateWithLifecycle(initialValue = null)
    var noteDraft by remember { mutableStateOf("") }
    var initializedNote by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var lightboxRefUrl by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(tagged?.id) {
        val item = tagged
        if (item != null && !initializedNote) {
            noteDraft = item.meetNote
            initializedNote = true
        }
    }

    val photoPicker = rememberSinglePhotoPicker(
        onPhotoPicked = { uri ->
            if (taggedId.isNotBlank()) {
                onAttachPhoto(taggedId, uri)
            }
        },
        onPickerUnavailable = onFeedback,
    )

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(tagged?.name ?: stringResource(R.string.tagged_detail_title)) },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("tagged_detail_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Navigate back",
                        )
                    }
                },
                actions = {
                    tagged?.let { item ->
                        IconButton(
                            onClick = { onToggleFavorite(item) },
                            modifier = Modifier.testTag("tagged_detail_favorite_button"),
                        ) {
                            Icon(
                                imageVector = if (item.isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                contentDescription = if (item.isFavorite) "Unfavorite" else "Favorite",
                                tint = if (item.isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(
                            onClick = { confirmDelete = true },
                            modifier = Modifier.testTag("tagged_detail_delete_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Delete,
                                contentDescription = stringResource(R.string.action_delete),
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { innerPadding ->
        val item = tagged
        if (item == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Tagged fursona not found.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            return@Scaffold
        }

        val sourceLabel = when (item.sourceMethod) {
            TaggedFursonaEntity.SOURCE_NFC_PHONE -> "Phone NFC Tap"
            TaggedFursonaEntity.SOURCE_NFC_TAG -> "NFC Badge Tag"
            else -> "PawTag Link"
        }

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
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                item {
                    SonaBadgeCard(
                        name = item.name,
                        species = item.species,
                        pronouns = item.pronouns,
                        tagline = item.tagline,
                        bio = item.bio,
                        traits = item.traitsList(),
                        telegramLink = item.telegramLink,
                        discordLink = item.discordLink,
                        accentKey = item.accentColorKey,
                        photoPath = item.localPhotoPath,
                        photoUrl = item.avatarUrl,
                        preferLocalPhoto = true,
                        badgeStatusLabel = sourceLabel,
                        onFeedback = onFeedback,
                    )
                }

                // Reference Pictures downloaded from the NFC link
                val refImageUrls = item.refImageUrls()
                if (refImageUrls.isNotEmpty()) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(22.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            ),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.section_tagged_ref_pictures),
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Text(
                                    text = stringResource(R.string.tagged_ref_pictures_subtitle),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    items(refImageUrls, key = { it }) { url ->
                                        val request = remember(context, url) {
                                            ImageRequest.Builder(context)
                                                .data(url)
                                                .crossfade(true)
                                                .build()
                                        }
                                        Box(
                                            modifier = Modifier
                                                .size(136.dp)
                                                .clip(RoundedCornerShape(18.dp))
                                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                                .clickable { lightboxRefUrl = url },
                                        ) {
                                            SubcomposeAsyncImage(
                                                model = request,
                                                contentDescription = "${item.name} reference picture",
                                                contentScale = ContentScale.Crop,
                                                loading = {
                                                    Box(
                                                        modifier = Modifier.fillMaxSize(),
                                                        contentAlignment = Alignment.Center,
                                                    ) {
                                                        CircularProgressIndicator(
                                                            modifier = Modifier.size(24.dp),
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
                                                            contentDescription = "Could not load reference picture",
                                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        )
                                                    }
                                                },
                                                modifier = Modifier.fillMaxSize(),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Attach photo of their fursuit or badge from Photo Picker or Files
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = { photoPicker.launchPhotoPicker() },
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .testTag("attach_tagged_photo_button"),
                            shape = RoundedCornerShape(16.dp),
                        ) {
                            Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (item.localPhotoPath.isBlank()) {
                                    stringResource(R.string.action_attach_photo)
                                } else {
                                    stringResource(R.string.action_change_photo)
                                }
                            )
                        }
                        OutlinedButton(
                            onClick = { photoPicker.launchFileBrowser() },
                            modifier = Modifier
                                .height(50.dp)
                                .testTag("attach_tagged_files_button"),
                            shape = RoundedCornerShape(16.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.FolderOpen,
                                contentDescription = "Pick photo from files",
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }

                // Meet Notes Card
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.section_meet_notes),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            OutlinedTextField(
                                value = noteDraft,
                                onValueChange = { noteDraft = it.take(300) },
                                placeholder = { Text(stringResource(R.string.field_meet_notes_placeholder)) },
                                minLines = 2,
                                maxLines = 4,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("meet_note_input"),
                            )
                            FilledTonalButton(
                                onClick = { onSaveNote(item.id, noteDraft) },
                                enabled = noteDraft.trim() != item.meetNote.trim(),
                                modifier = Modifier
                                    .align(Alignment.End)
                                    .testTag("save_meet_note_button"),
                            ) {
                                Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.action_save_note))
                            }
                        }
                    }
                }

                // Tag History Metadata
                item {
                    val firstDate = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                        .format(Date(item.firstTaggedAt))
                    val lastDate = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                        .format(Date(item.lastTaggedAt))
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Nfc,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Tagged ${item.tagCount} time${if (item.tagCount == 1) "" else "s"} via $sourceLabel",
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                Text(
                                    text = "First met: $firstDate",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (item.tagCount > 1) {
                                    Text(
                                        text = "Last tagged: $lastDate",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }

                item { Spacer(modifier = Modifier.height(20.dp)) }
            }
        }

        if (confirmDelete) {
            AlertDialog(
                onDismissRequest = { confirmDelete = false },
                title = { Text(stringResource(R.string.confirm_delete_tagged_title)) },
                text = { Text(stringResource(R.string.confirm_delete_tagged_body, item.name)) },
                confirmButton = {
                    TextButton(
                        onClick = {
                            confirmDelete = false
                            onDelete(item)
                        },
                    ) {
                        Text(
                            text = stringResource(R.string.action_delete),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                },
                dismissButton = {
                    TextButton(onClick = { confirmDelete = false }) {
                        Text(stringResource(R.string.action_cancel))
                    }
                },
            )
        }

        lightboxRefUrl?.let { url ->
            Dialog(
                onDismissRequest = { lightboxRefUrl = null },
                properties = DialogProperties(usePlatformDefaultWidth = false),
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "${item.name}'s Reference",
                                style = MaterialTheme.typography.titleLarge,
                            )
                            IconButton(onClick = { lightboxRefUrl = null }) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Close reference picture",
                                )
                            }
                        }
                        val request = remember(context, url) {
                            ImageRequest.Builder(context)
                                .data(url)
                                .crossfade(true)
                                .build()
                        }
                        SubcomposeAsyncImage(
                            model = request,
                            contentDescription = "${item.name} full reference picture",
                            contentScale = ContentScale.Fit,
                            loading = {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    CircularProgressIndicator()
                                }
                            },
                            error = {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.BrokenImage,
                                        contentDescription = "Failed to download reference picture",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(40.dp),
                                    )
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(20.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerLowest),
                        )
                        FilledTonalButton(
                            onClick = {
                                copyToClipboard(context, "Reference Image Link", url)
                                onFeedback("Copied reference image link.")
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(text = "Copy Image Link")
                        }
                    }
                }
            }
        }
    }
}
