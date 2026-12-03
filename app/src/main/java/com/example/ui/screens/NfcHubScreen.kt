package com.example.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Contactless
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.nfc.NfcHardwareStatus
import com.example.nfc.NfcMode
import com.example.ui.NfcFeedbackBanner
import com.example.ui.PawTagUiState
import com.example.ui.components.NfcRadarPulse
import com.example.ui.components.SonaAvatar
import com.example.ui.theme.SonaAccentPalette

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NfcHubScreen(
    uiState: PawTagUiState,
    estimateNdefBytes: (Boolean) -> Int,
    buildShareLink: () -> String?,
    onSelectMode: (NfcMode) -> Unit,
    onToggleCompactWrite: (Boolean) -> Unit,
    onDismissBanner: () -> Unit,
    onImportLink: (String) -> Unit,
    onAddHomeWidget: () -> Unit,
    onCreateSona: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var linkInput by remember { mutableStateOf("") }

    val activeSona = uiState.activeFursona
    val accentPreset = activeSona?.let { SonaAccentPalette.resolve(it.accentColorKey) }
    val primaryPulseColor = when (uiState.nfcMode) {
        NfcMode.SCAN -> MaterialTheme.colorScheme.secondary
        NfcMode.BROADCAST -> accentPreset?.primary ?: MaterialTheme.colorScheme.primary
        NfcMode.WRITE_TAG -> MaterialTheme.colorScheme.tertiary
    }
    val secondaryPulseColor = when (uiState.nfcMode) {
        NfcMode.SCAN -> MaterialTheme.colorScheme.primary
        NfcMode.BROADCAST -> accentPreset?.secondary ?: MaterialTheme.colorScheme.secondary
        NfcMode.WRITE_TAG -> MaterialTheme.colorScheme.secondary
    }

    val isHardwareReady = uiState.nfcStatus == NfcHardwareStatus.READY
    val radarActive = isHardwareReady && (uiState.nfcMode == NfcMode.SCAN || activeSona != null)

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.nfc_title),
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = "Tap phones or program fursuit NFC tags",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    NfcStatusPill(status = uiState.nfcStatus)
                }
            }

            // Hardware status callout if NFC disabled or unavailable
            if (uiState.nfcStatus != NfcHardwareStatus.READY) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.WarningAmber,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                )
                                Text(
                                    text = if (uiState.nfcStatus == NfcHardwareStatus.DISABLED) {
                                        stringResource(R.string.nfc_status_disabled)
                                    } else {
                                        stringResource(R.string.nfc_status_unavailable)
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            Text(
                                text = if (uiState.nfcStatus == NfcHardwareStatus.DISABLED) {
                                    stringResource(R.string.nfc_status_disabled_desc)
                                } else {
                                    stringResource(R.string.nfc_status_unavailable_desc)
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (uiState.nfcStatus == NfcHardwareStatus.DISABLED) {
                                Button(
                                    onClick = {
                                        runCatching {
                                            context.startActivity(Intent(Settings.ACTION_NFC_SETTINGS))
                                        }
                                    },
                                    modifier = Modifier.testTag("open_nfc_settings_button"),
                                ) {
                                    Icon(Icons.Filled.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(stringResource(R.string.action_open_nfc_settings))
                                }
                            }
                        }
                    }
                }
            }

            // Mode Switcher (Scan / Share Phone / Write Tag)
            item {
                val modes = listOf(
                    NfcMode.SCAN to stringResource(R.string.nfc_mode_scan),
                    NfcMode.BROADCAST to stringResource(R.string.nfc_mode_broadcast),
                    NfcMode.WRITE_TAG to stringResource(R.string.nfc_mode_write),
                )
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("nfc_mode_selector"),
                ) {
                    modes.forEachIndexed { index, (mode, label) ->
                        SegmentedButton(
                            selected = uiState.nfcMode == mode,
                            onClick = { onSelectMode(mode) },
                            shape = SegmentedButtonDefaults.itemShape(index = index, count = modes.size),
                            modifier = Modifier.testTag("nfc_mode_${mode.name.lowercase()}"),
                        ) {
                            Text(text = label, maxLines = 1)
                        }
                    }
                }
            }

            // Live NFC Feedback Banner
            item {
                AnimatedVisibility(visible = uiState.nfcBanner != null) {
                    val banner = uiState.nfcBanner
                    if (banner != null) {
                        val isError = banner is NfcFeedbackBanner.Error
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            color = if (isError) {
                                MaterialTheme.colorScheme.errorContainer
                            } else {
                                MaterialTheme.colorScheme.secondaryContainer
                            },
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = if (isError) Icons.Filled.ErrorOutline else Icons.Filled.CheckCircle,
                                    contentDescription = null,
                                    tint = if (isError) {
                                        MaterialTheme.colorScheme.onErrorContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    },
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    when (banner) {
                                        is NfcFeedbackBanner.Success -> {
                                            Text(
                                                text = banner.title,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            )
                                            Text(
                                                text = banner.detail,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.9f),
                                            )
                                        }
                                        is NfcFeedbackBanner.Error -> {
                                            Text(
                                                text = banner.message,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onErrorContainer,
                                            )
                                        }
                                    }
                                }
                                IconButton(onClick = onDismissBanner) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "Dismiss notification",
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Centerpiece NFC Radar Stage Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(28.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(
                        1.5.dp,
                        if (radarActive) primaryPulseColor.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant,
                    ),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        NfcRadarPulse(
                            active = radarActive,
                            mode = uiState.nfcMode,
                            primaryColor = primaryPulseColor,
                            secondaryColor = secondaryPulseColor,
                            size = 204.dp,
                        )

                        Text(
                            text = when (uiState.nfcMode) {
                                NfcMode.SCAN -> stringResource(R.string.nfc_scan_headline)
                                NfcMode.BROADCAST -> stringResource(R.string.nfc_broadcast_headline)
                                NfcMode.WRITE_TAG -> stringResource(R.string.nfc_write_headline)
                            },
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                        )

                        Text(
                            text = when (uiState.nfcMode) {
                                NfcMode.SCAN -> stringResource(R.string.nfc_scan_subtext)
                                NfcMode.BROADCAST -> if (activeSona != null) {
                                    stringResource(R.string.nfc_broadcast_subtext)
                                } else {
                                    stringResource(R.string.nfc_broadcast_no_sona)
                                }
                                NfcMode.WRITE_TAG -> stringResource(R.string.nfc_write_subtext)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )

                        // Active badge summary for Broadcast / Write modes
                        if (uiState.nfcMode != NfcMode.SCAN) {
                            if (activeSona == null) {
                                Button(
                                    onClick = onCreateSona,
                                    modifier = Modifier.testTag("nfc_create_sona_cta"),
                                ) {
                                    Icon(Icons.Filled.Pets, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(stringResource(R.string.action_create_sona))
                                }
                            } else {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(18.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        SonaAvatar(
                                            name = activeSona.name,
                                            photoPath = activeSona.avatarPath,
                                            accentKey = activeSona.accentColorKey,
                                            photoUrl = activeSona.avatarUrl,
                                            size = 48.dp,
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = activeSona.name,
                                                style = MaterialTheme.typography.titleMedium,
                                            )
                                            val imgCount = (if (activeSona.avatarUrl.isNotBlank()) 1 else 0) +
                                                activeSona.refImageUrls().size
                                            val subtitle = if (imgCount > 0) {
                                                "${activeSona.species} • $imgCount NFC image link${if (imgCount == 1) "" else "s"}"
                                            } else {
                                                "${activeSona.species} • Ready for NFC"
                                            }
                                            Text(
                                                text = subtitle,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        Icon(
                                            imageVector = Icons.Filled.Contactless,
                                            contentDescription = null,
                                            tint = primaryPulseColor,
                                        )
                                    }
                                }
                            }
                        }

                        // NDEF Byte Capacity + Compact Mode Toggle for Write Mode
                        if (uiState.nfcMode == NfcMode.WRITE_TAG && activeSona != null) {
                            val byteSize = remember(activeSona, uiState.compactTagWrite) {
                                estimateNdefBytes(uiState.compactTagWrite)
                            }
                            val recommendedChip = when {
                                byteSize <= 137 -> "Fits NTAG213 (144B), NTAG215 & NTAG216"
                                byteSize <= 492 -> "Fits NTAG215 (504B) & NTAG216"
                                else -> "Requires NTAG216 (888B)"
                            }
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = "Payload Size",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Text(
                                            text = "$byteSize bytes",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.secondary,
                                        )
                                    }
                                    Text(
                                        text = recommendedChip,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = stringResource(R.string.nfc_compact_toggle_title),
                                                style = MaterialTheme.typography.titleSmall,
                                            )
                                            Text(
                                                text = stringResource(R.string.nfc_compact_toggle_desc),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        Switch(
                                            checked = uiState.compactTagWrite,
                                            onCheckedChange = onToggleCompactWrite,
                                            modifier = Modifier.testTag("compact_write_switch"),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Home Screen Quick-Tag Widget Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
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
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Widgets,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(26.dp),
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.widget_card_title),
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Text(
                                    text = stringResource(R.string.widget_card_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        FilledTonalButton(
                            onClick = onAddHomeWidget,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("pin_nfc_widget_button"),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Widgets,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(text = stringResource(R.string.action_add_home_widget))
                        }
                    }
                }
            }

            // Companion Link Exchange Card (for non-NFC devices or remote friends)
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Link,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                            )
                            Text(
                                text = stringResource(R.string.nfc_link_exchange_title),
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                        Text(
                            text = stringResource(R.string.nfc_link_exchange_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedTextField(
                            value = linkInput,
                            onValueChange = { linkInput = it },
                            placeholder = { Text(stringResource(R.string.field_import_link_placeholder)) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("import_pawtag_link_input"),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    onImportLink(linkInput)
                                    linkInput = ""
                                },
                                enabled = linkInput.isNotBlank(),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("import_pawtag_link_button"),
                                shape = RoundedCornerShape(14.dp),
                            ) {
                                Text(stringResource(R.string.action_import_link))
                            }
                            OutlinedButton(
                                onClick = {
                                    val link = buildShareLink() ?: return@OutlinedButton
                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, link)
                                    }
                                    context.startActivity(Intent.createChooser(intent, "Share PawTag Link"))
                                },
                                enabled = activeSona != null,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("share_my_pawtag_link_button"),
                                shape = RoundedCornerShape(14.dp),
                            ) {
                                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.action_share_link))
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun NfcStatusPill(status: NfcHardwareStatus) {
    val (label, bg, fg) = when (status) {
        NfcHardwareStatus.READY -> Triple(
            stringResource(R.string.nfc_status_ready),
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer,
        )
        NfcHardwareStatus.DISABLED -> Triple(
            "NFC Off",
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer,
        )
        NfcHardwareStatus.UNAVAILABLE -> Triple(
            "No NFC",
            MaterialTheme.colorScheme.surfaceContainerHigh,
            MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    Surface(
        shape = RoundedCornerShape(50),
        color = bg,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.Nfc,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = fg,
            )
        }
    }
}
