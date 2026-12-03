package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.data.ImageUrlHelper
import com.example.data.SocialLinkHelper
import com.example.ui.theme.DiscordBlurple
import com.example.ui.theme.SonaAccentPalette
import com.example.ui.theme.TelegramBlue
import java.io.File

@Composable
fun SonaAvatar(
    name: String,
    photoPath: String,
    accentKey: String,
    photoUrl: String = "",
    preferLocal: Boolean = false,
    size: Dp = 76.dp,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val preset = SonaAccentPalette.resolve(accentKey)
    val safeUrl = remember(photoUrl) { ImageUrlHelper.sanitizeHttpsImageUrl(photoUrl) }
    val localFile = remember(photoPath) {
        photoPath.takeIf { it.isNotBlank() }?.let(::File)?.takeIf { it.exists() }
    }
    var remoteFailed by remember(safeUrl) { mutableStateOf(false) }

    val imageModel: Any? = when {
        preferLocal && localFile != null -> localFile
        safeUrl.isNotEmpty() && !remoteFailed -> safeUrl
        localFile != null -> localFile
        else -> null
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(
                Brush.linearGradient(
                    colors = listOf(preset.primary, preset.secondary),
                )
            )
            .border(
                width = 2.5.dp,
                brush = Brush.linearGradient(listOf(Color.White.copy(alpha = 0.8f), preset.secondary)),
                shape = CircleShape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (imageModel != null) {
            val request = remember(context, imageModel) {
                ImageRequest.Builder(context)
                    .data(imageModel)
                    .crossfade(true)
                    .build()
            }
            SubcomposeAsyncImage(
                model = request,
                contentDescription = "$name avatar photo",
                contentScale = ContentScale.Crop,
                onError = {
                    if (imageModel is String) {
                        remoteFailed = true
                    }
                },
                loading = {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(size * 0.36f),
                            strokeWidth = 2.dp,
                            color = Color.White.copy(alpha = 0.9f),
                        )
                    }
                },
                error = {
                    AvatarFallbackIcon(name = name, size = size)
                },
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            AvatarFallbackIcon(name = name, size = size)
        }
    }
}

@Composable
private fun AvatarFallbackIcon(
    name: String,
    size: Dp,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = Icons.Filled.Pets,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.92f),
            modifier = Modifier.size(size * 0.42f),
        )
        val initial = name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?"
        Text(
            text = initial,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = Color.White,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SonaBadgeCard(
    name: String,
    species: String,
    pronouns: String,
    tagline: String,
    bio: String,
    traits: List<String>,
    telegramLink: String,
    discordLink: String,
    accentKey: String,
    photoPath: String,
    photoUrl: String = "",
    preferLocalPhoto: Boolean = false,
    badgeStatusLabel: String? = null,
    onFeedback: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val preset = SonaAccentPalette.resolve(accentKey)
    val context = LocalContext.current

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(
            width = 1.5.dp,
            brush = Brush.linearGradient(
                listOf(
                    preset.primary.copy(alpha = 0.85f),
                    preset.secondary.copy(alpha = 0.65f),
                )
            ),
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Holographic badge header with lanyard slot detail
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(116.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_badge_backdrop_1796237634746),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    preset.primary.copy(alpha = 0.32f),
                                    MaterialTheme.colorScheme.scrim.copy(alpha = 0.78f),
                                )
                            )
                        )
                )

                // Lanyard punch hole
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 12.dp)
                        .size(width = 48.dp, height = 10.dp)
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.background.copy(alpha = 0.85f))
                        .border(
                            width = 1.dp,
                            color = Color.White.copy(alpha = 0.35f),
                            shape = RoundedCornerShape(50),
                        )
                )

                if (!badgeStatusLabel.isNullOrBlank()) {
                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(12.dp),
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.72f),
                        border = BorderStroke(1.dp, preset.secondary.copy(alpha = 0.7f)),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Nfc,
                                contentDescription = null,
                                tint = preset.secondary,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = badgeStatusLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                            )
                        }
                    }
                }

                // Header identity row anchored near bottom
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SonaAvatar(
                        name = name,
                        photoPath = photoPath,
                        accentKey = accentKey,
                        photoUrl = photoUrl,
                        preferLocal = preferLocalPhoto,
                        size = 74.dp,
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = name,
                            style = MaterialTheme.typography.headlineMedium,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = preset.primary.copy(alpha = 0.25f),
                                border = BorderStroke(1.dp, preset.primary.copy(alpha = 0.7f)),
                            ) {
                                Text(
                                    text = species,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                                )
                            }
                            if (pronouns.isNotBlank()) {
                                Text(
                                    text = pronouns,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White.copy(alpha = 0.85f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }

            // Card body
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (tagline.isNotBlank()) {
                    Text(
                        text = "\"$tagline\"",
                        style = MaterialTheme.typography.titleMedium,
                        color = preset.primary,
                    )
                }

                if (bio.isNotBlank()) {
                    Text(
                        text = bio,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (traits.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        traits.forEach { trait ->
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            ) {
                                Text(
                                    text = trait,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                }

                if (telegramLink.isNotBlank() || discordLink.isNotBlank()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (telegramLink.isNotBlank()) {
                            SocialContactPill(
                                platform = "Telegram",
                                displayValue = SocialLinkHelper.displayTelegram(telegramLink),
                                accentColor = TelegramBlue,
                                icon = Icons.AutoMirrored.Filled.Send,
                                canOpenUrl = SocialLinkHelper.resolveTelegramLaunchUrl(telegramLink) != null,
                                onClick = {
                                    openOrCopySocialLink(
                                        context = context,
                                        label = "Telegram",
                                        rawValue = telegramLink,
                                        launchUrl = SocialLinkHelper.resolveTelegramLaunchUrl(telegramLink),
                                        onFeedback = onFeedback,
                                    )
                                },
                            )
                        }
                        if (discordLink.isNotBlank()) {
                            SocialContactPill(
                                platform = "Discord",
                                displayValue = SocialLinkHelper.displayDiscord(discordLink),
                                accentColor = DiscordBlurple,
                                icon = Icons.Filled.Forum,
                                canOpenUrl = SocialLinkHelper.resolveDiscordLaunchUrl(discordLink) != null,
                                onClick = {
                                    openOrCopySocialLink(
                                        context = context,
                                        label = "Discord",
                                        rawValue = discordLink,
                                        launchUrl = SocialLinkHelper.resolveDiscordLaunchUrl(discordLink),
                                        onFeedback = onFeedback,
                                    )
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SocialContactPill(
    platform: String,
    displayValue: String,
    accentColor: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    canOpenUrl: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .semantics { contentDescription = "$platform $displayValue" },
        shape = RoundedCornerShape(16.dp),
        color = accentColor.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.22f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(18.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = platform,
                    style = MaterialTheme.typography.labelSmall,
                    color = accentColor,
                )
                Text(
                    text = displayValue,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = if (canOpenUrl) "Open" else "Copy",
                style = MaterialTheme.typography.labelMedium,
                color = accentColor,
            )
            Icon(
                imageVector = if (canOpenUrl) Icons.AutoMirrored.Filled.Send else Icons.Filled.ContentCopy,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

fun openOrCopySocialLink(
    context: Context,
    label: String,
    rawValue: String,
    launchUrl: String?,
    onFeedback: (String) -> Unit,
) {
    if (launchUrl != null) {
        val opened = runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(launchUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.isSuccess
        if (opened) return
    }
    copyToClipboard(context, label, rawValue)
    onFeedback("Copied $label: $rawValue")
}

fun copyToClipboard(context: Context, label: String, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
}
