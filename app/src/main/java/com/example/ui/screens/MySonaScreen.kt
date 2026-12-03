package com.example.ui.screens

import android.content.Intent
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Contactless
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.data.MyFursonaEntity
import com.example.nfc.PawTagPayloadCodec
import com.example.ui.PawTagUiState
import com.example.ui.components.SonaBadgeCard
import com.example.ui.components.copyToClipboard
import com.example.ui.components.rememberMultiPhotoPicker
import com.example.ui.theme.SonaAccentPalette
import java.io.File

private sealed interface SonaLightboxItem {
    data class LocalFile(val path: String) : SonaLightboxItem
    data class RemoteUrl(val url: String) : SonaLightboxItem
}

@Composable
fun MySonaScreen(
    uiState: PawTagUiState,
    accountLabel: String,
    onRequestCloudSync: () -> Unit,
    onOpenAppearance: () -> Unit,
    onSignOut: () -> Unit,
    onCreateSona: () -> Unit,
    onEditSona: (String) -> Unit,
    onSelectActiveSona: (String) -> Unit,
    onDeleteSona: (MyFursonaEntity) -> Unit,
    onAddGalleryPhotos: (String, List<android.net.Uri>) -> Unit,
    onSetAvatarFromGallery: (String, String) -> Unit,
    onRemoveGalleryPhoto: (String, String) -> Unit,
    onGoToNfcBroadcast: () -> Unit,
    onGoToNfcWrite: () -> Unit,
    onFeedback: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val active = uiState.activeFursona
    var lightboxItem by remember { mutableStateOf<SonaLightboxItem?>(null) }
    var deleteCandidate by remember { mutableStateOf<MyFursonaEntity?>(null) }
    var confirmSignOut by remember { mutableStateOf(false) }
    var pendingGallerySonaId by rememberSaveable { mutableStateOf<String?>(null) }

    val multiPhotoPicker = rememberMultiPhotoPicker(
        maxItems = 6,
        onPhotosPicked = { uris ->
            val targetId = pendingGallerySonaId ?: uiState.activeFursona?.id
            pendingGallerySonaId = null
            if (uris.isNotEmpty() && !targetId.isNullOrBlank()) {
                onAddGalleryPhotos(targetId, uris)
            }
        },
        onPickerUnavailable = onFeedback,
    )

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        if (uiState.isLoading && active == null) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
        } else if (active == null) {
            Column(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxSize()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CloudAccountBar(
                    isCloudSynced = uiState.isCloudSynced,
                    accountLabel = accountLabel,
                    onCloudSyncClick = onRequestCloudSync,
                    onOpenAppearanceClick = onOpenAppearance,
                    onSignOutClick = { confirmSignOut = true },
                )
                EmptyMySonaState(
                    onCreateSona = onCreateSona,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Storage & Optional Cloud Sync Bar
                item {
                    CloudAccountBar(
                        isCloudSynced = uiState.isCloudSynced,
                        accountLabel = accountLabel,
                        onCloudSyncClick = onRequestCloudSync,
                        onOpenAppearanceClick = onOpenAppearance,
                        onSignOutClick = { confirmSignOut = true },
                    )
                }

                // Header Row
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.my_sona_title),
                                style = MaterialTheme.typography.headlineLarge,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            Text(
                                text = if (uiState.isCloudSynced) {
                                    "Your active cloud-synced NFC badge"
                                } else {
                                    "Your active NFC fursona badge"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        FilledTonalButton(
                            onClick = onCreateSona,
                            modifier = Modifier.testTag("add_new_sona_button"),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(text = stringResource(R.string.action_new_sona))
                        }
                    }
                }

                // Multi-fursona switcher if user has > 1 fursona
                if (uiState.myFursonas.size > 1) {
                    item {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(uiState.myFursonas, key = { it.id }) { sona ->
                                val selected = sona.id == active.id
                                FilterChip(
                                    selected = selected,
                                    onClick = { onSelectActiveSona(sona.id) },
                                    label = { Text(sona.name) },
                                    leadingIcon = if (selected) {
                                        {
                                            Icon(
                                                imageVector = Icons.Filled.CheckCircle,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                    } else {
                                        {
                                            Icon(
                                                imageVector = Icons.Filled.Pets,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                    },
                                    modifier = Modifier.testTag("sona_switch_chip_${sona.id}"),
                                )
                            }
                        }
                    }
                }

                // Main Fursona Convention Badge Card
                item {
                    SonaBadgeCard(
                        name = active.name,
                        species = active.species,
                        pronouns = active.pronouns,
                        tagline = active.tagline,
                        bio = active.bio,
                        traits = active.traitsList(),
                        telegramLink = active.telegramLink,
                        discordLink = active.discordLink,
                        accentKey = active.accentColorKey,
                        photoPath = active.avatarPath,
                        photoUrl = active.avatarUrl,
                        badgeStatusLabel = stringResource(R.string.badge_active),
                        onFeedback = onFeedback,
                        modifier = Modifier.testTag("active_sona_badge_card"),
                    )
                }

                // Primary NFC & Share Actions Row
                item {
                    val accent = SonaAccentPalette.resolve(active.accentColorKey)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = onGoToNfcBroadcast,
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp)
                                .testTag("quick_nfc_share_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = accent.primary),
                            shape = RoundedCornerShape(16.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Contactless,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(text = stringResource(R.string.action_share_nfc))
                        }

                        FilledTonalButton(
                            onClick = onGoToNfcWrite,
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp)
                                .testTag("quick_nfc_write_button"),
                            shape = RoundedCornerShape(16.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Nfc,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(text = stringResource(R.string.action_write_tag))
                        }
                    }
                }

                // Secondary Edit / Share Link / Delete Row
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = { onEditSona(active.id) },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("edit_sona_button"),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Edit,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(text = stringResource(R.string.action_edit))
                        }

                        OutlinedButton(
                            onClick = {
                                val deepLink = PawTagPayloadCodec.encodeToDeepLink(active)
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(
                                        Intent.EXTRA_TEXT,
                                        "Tag my fursona ${active.name} (${active.species}) on PawTag!\n$deepLink",
                                    )
                                }
                                context.startActivity(Intent.createChooser(shareIntent, "Share Fursona Card"))
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("share_sona_link_button"),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Share,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(text = stringResource(R.string.action_share_link))
                        }

                        IconButton(
                            onClick = { deleteCandidate = active },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("delete_sona_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Delete,
                                contentDescription = stringResource(R.string.action_delete),
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }

                // Uploaded Photos & Linked Ref Sheets Section
                item {
                    val gallery = active.galleryPaths().filter { File(it).exists() }
                    val remoteRefs = active.refImageUrls()
                    val totalCount = gallery.size + remoteRefs.size
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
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
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.section_gallery),
                                        style = MaterialTheme.typography.titleLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = when {
                                            totalCount == 0 -> "No ref sheets uploaded or linked yet"
                                            remoteRefs.isNotEmpty() && gallery.isNotEmpty() ->
                                                "${remoteRefs.size} NFC link${if (remoteRefs.size == 1) "" else "s"} • ${gallery.size} local photo${if (gallery.size == 1) "" else "s"}"
                                            remoteRefs.isNotEmpty() ->
                                                "${remoteRefs.size} NFC image link${if (remoteRefs.size == 1) "" else "s"}"
                                            else ->
                                                "${gallery.size} uploaded photo${if (gallery.size == 1) "" else "s"}"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    FilledTonalButton(
                                        onClick = {
                                            pendingGallerySonaId = active.id
                                            multiPhotoPicker.launchPhotoPicker()
                                        },
                                        modifier = Modifier.testTag("add_gallery_photos_button"),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.AddPhotoAlternate,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(text = "Photos", maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            pendingGallerySonaId = active.id
                                            multiPhotoPicker.launchFileBrowser()
                                        },
                                        modifier = Modifier.testTag("add_gallery_files_button"),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.FolderOpen,
                                            contentDescription = "Add photos from files",
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(text = "Files", maxLines = 1)
                                    }
                                }
                            }

                            if (totalCount == 0) {
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(18.dp))
                                        .clickable {
                                            pendingGallerySonaId = active.id
                                            multiPhotoPicker.launchPhotoPicker()
                                        },
                                    shape = RoundedCornerShape(18.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(24.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.AddPhotoAlternate,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier.size(34.dp),
                                        )
                                        Text(
                                            text = stringResource(R.string.gallery_empty_hint),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center,
                                        )
                                    }
                                }
                            } else {
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    items(remoteRefs, key = { "url:$it" }) { imageUrl ->
                                        val request = remember(context, imageUrl) {
                                            ImageRequest.Builder(context)
                                                .data(imageUrl)
                                                .crossfade(true)
                                                .build()
                                        }
                                        Box(
                                            modifier = Modifier
                                                .size(136.dp)
                                                .clip(RoundedCornerShape(18.dp))
                                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                                .clickable { lightboxItem = SonaLightboxItem.RemoteUrl(imageUrl) },
                                        ) {
                                            SubcomposeAsyncImage(
                                                model = request,
                                                contentDescription = "${active.name} linked reference photo",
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
                                                            contentDescription = "Failed to download reference photo",
                                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        )
                                                    }
                                                },
                                                modifier = Modifier.fillMaxSize(),
                                            )
                                            Surface(
                                                modifier = Modifier
                                                    .align(Alignment.TopStart)
                                                    .padding(8.dp),
                                                shape = RoundedCornerShape(50),
                                                color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.72f),
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Link,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.secondary,
                                                        modifier = Modifier.size(12.dp),
                                                    )
                                                    Text(
                                                        text = "NFC Link",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = Color.White,
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    items(gallery, key = { "file:$it" }) { photoPath ->
                                        val isCurrentAvatar = photoPath == active.avatarPath && active.avatarUrl.isBlank()
                                        Box(
                                            modifier = Modifier
                                                .size(136.dp)
                                                .clip(RoundedCornerShape(18.dp))
                                                .clickable { lightboxItem = SonaLightboxItem.LocalFile(photoPath) },
                                        ) {
                                            AsyncImage(
                                                model = File(photoPath),
                                                contentDescription = "${active.name} fursona photo",
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize(),
                                            )
                                            if (isCurrentAvatar) {
                                                Surface(
                                                    modifier = Modifier
                                                        .align(Alignment.TopStart)
                                                        .padding(8.dp),
                                                    shape = RoundedCornerShape(50),
                                                    color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.72f),
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Filled.Star,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.primary,
                                                            modifier = Modifier.size(12.dp),
                                                        )
                                                        Text(
                                                            text = "Avatar",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = Color.White,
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
                }

                item { Spacer(modifier = Modifier.height(16.dp)) }
            }
        }
    }

    // Lightbox dialog for inspecting local or NFC-linked photos
    lightboxItem?.let { item ->
        if (active != null) {
            Dialog(
                onDismissRequest = { lightboxItem = null },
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
                                text = "${active.name}'s Photo",
                                style = MaterialTheme.typography.titleLarge,
                            )
                            IconButton(onClick = { lightboxItem = null }) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Close photo preview",
                                )
                            }
                        }
                        val model: Any = when (item) {
                            is SonaLightboxItem.LocalFile -> File(item.path)
                            is SonaLightboxItem.RemoteUrl -> ImageRequest.Builder(context)
                                .data(item.url)
                                .crossfade(true)
                                .build()
                        }
                        SubcomposeAsyncImage(
                            model = model,
                            contentDescription = "${active.name} full photo",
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
                                        contentDescription = "Could not load photo",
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
                        when (item) {
                            is SonaLightboxItem.LocalFile -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    FilledTonalButton(
                                        onClick = {
                                            onSetAvatarFromGallery(active.id, item.path)
                                            lightboxItem = null
                                        },
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Icon(Icons.Filled.Star, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(text = stringResource(R.string.action_set_as_avatar))
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            onRemoveGalleryPhoto(active.id, item.path)
                                            lightboxItem = null
                                        },
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            contentColor = MaterialTheme.colorScheme.error,
                                        ),
                                    ) {
                                        Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(text = stringResource(R.string.action_delete))
                                    }
                                }
                            }
                            is SonaLightboxItem.RemoteUrl -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    FilledTonalButton(
                                        onClick = {
                                            copyToClipboard(context, "Image Link", item.url)
                                            onFeedback("Copied image link.")
                                        },
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(text = "Copy Link")
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            lightboxItem = null
                                            onEditSona(active.id)
                                        },
                                    ) {
                                        Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(text = stringResource(R.string.action_edit))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Delete fursona confirmation dialog
    deleteCandidate?.let { sona ->
        AlertDialog(
            onDismissRequest = { deleteCandidate = null },
            title = { Text(stringResource(R.string.confirm_delete_sona_title)) },
            text = { Text(stringResource(R.string.confirm_delete_sona_body, sona.name)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteSona(sona)
                        deleteCandidate = null
                    },
                ) {
                    Text(
                        text = stringResource(R.string.action_delete),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteCandidate = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    // Sign out confirmation dialog
    if (confirmSignOut) {
        AlertDialog(
            onDismissRequest = { confirmSignOut = false },
            title = { Text(stringResource(R.string.confirm_sign_out_title)) },
            text = { Text(stringResource(R.string.confirm_sign_out_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmSignOut = false
                        onSignOut()
                    },
                    modifier = Modifier.testTag("confirm_sign_out_button"),
                ) {
                    Text(
                        text = stringResource(R.string.action_sign_out),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmSignOut = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun CloudAccountBar(
    isCloudSynced: Boolean,
    accountLabel: String,
    onCloudSyncClick: () -> Unit,
    onOpenAppearanceClick: () -> Unit,
    onSignOutClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = if (isCloudSynced) Icons.Filled.CloudDone else Icons.Filled.Smartphone,
                    contentDescription = null,
                    tint = if (isCloudSynced) {
                        MaterialTheme.colorScheme.secondary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(20.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isCloudSynced) {
                            stringResource(R.string.cloud_synced_label)
                        } else {
                            stringResource(R.string.local_storage_label)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isCloudSynced) {
                            MaterialTheme.colorScheme.secondary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                    )
                    Text(
                        text = if (isCloudSynced && accountLabel.isNotBlank()) {
                            accountLabel
                        } else {
                            stringResource(R.string.local_storage_subtitle)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                IconButton(
                    onClick = onOpenAppearanceClick,
                    modifier = Modifier.testTag("open_appearance_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Palette,
                        contentDescription = stringResource(R.string.appearance_open_desc),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
                if (isCloudSynced) {
                    TextButton(
                        onClick = onSignOutClick,
                        modifier = Modifier.testTag("sign_out_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Logout,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = stringResource(R.string.action_sign_out))
                    }
                } else {
                    FilledTonalButton(
                        onClick = onCloudSyncClick,
                        modifier = Modifier.testTag("open_cloud_sync_button"),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CloudUpload,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = stringResource(R.string.action_cloud_sync))
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyMySonaState(
    onCreateSona: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(32.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(176.dp),
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_badge_backdrop_1796237634746),
                        contentDescription = "PawTag badge artwork",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        Color.Transparent,
                                        MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.92f),
                                    )
                                )
                            )
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        MaterialTheme.colorScheme.primary,
                                        MaterialTheme.colorScheme.secondary,
                                    )
                                )
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Pets,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(38.dp),
                        )
                    }
                }

                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = stringResource(R.string.my_sona_empty_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = stringResource(R.string.my_sona_empty_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Button(
                        onClick = onCreateSona,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("create_first_sona_button"),
                        shape = RoundedCornerShape(18.dp),
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.action_create_sona),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        }
    }
}
