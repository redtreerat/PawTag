package com.example.ui.components

import android.net.Uri
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState

private const val PICKER_TAG = "PawTagPhotoPicker"
private val IMAGE_MIME_TYPES = arrayOf("image/*")

/**
 * Zero-permission image picker state supporting both Android Photo Picker (`PickVisualMedia`)
 * and Storage Access Framework (`OpenDocument` for Downloads/Drive/Files), with automatic fallback.
 */
class SinglePhotoPickerActions(
    val launchPhotoPicker: () -> Unit,
    val launchFileBrowser: () -> Unit,
)

class MultiPhotoPickerActions(
    val launchPhotoPicker: () -> Unit,
    val launchFileBrowser: () -> Unit,
)

@Composable
fun rememberSinglePhotoPicker(
    onPhotoPicked: (Uri) -> Unit,
    onPickerUnavailable: (String) -> Unit = {},
): SinglePhotoPickerActions {
    val latestOnPicked = rememberUpdatedState(onPhotoPicked)
    val latestOnError = rememberUpdatedState(onPickerUnavailable)

    val documentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri ->
            if (uri != null) {
                latestOnPicked.value(uri)
            }
        },
    )

    val visualMediaLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri ->
            if (uri != null) {
                latestOnPicked.value(uri)
            }
        },
    )

    return remember(documentLauncher, visualMediaLauncher) {
        SinglePhotoPickerActions(
            launchPhotoPicker = {
                try {
                    visualMediaLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                } catch (e: Exception) {
                    Log.w(PICKER_TAG, "PickVisualMedia unavailable, falling back to OpenDocument", e)
                    try {
                        documentLauncher.launch(IMAGE_MIME_TYPES)
                    } catch (fallbackErr: Exception) {
                        Log.e(PICKER_TAG, "OpenDocument fallback also failed", fallbackErr)
                        latestOnError.value("No photo picker or file browser found on this device.")
                    }
                }
            },
            launchFileBrowser = {
                try {
                    documentLauncher.launch(IMAGE_MIME_TYPES)
                } catch (e: Exception) {
                    Log.e(PICKER_TAG, "OpenDocument failed", e)
                    latestOnError.value("Could not open device file browser.")
                }
            },
        )
    }
}

@Composable
fun rememberMultiPhotoPicker(
    maxItems: Int = 6,
    onPhotosPicked: (List<Uri>) -> Unit,
    onPickerUnavailable: (String) -> Unit = {},
): MultiPhotoPickerActions {
    val latestOnPicked = rememberUpdatedState(onPhotosPicked)
    val latestOnError = rememberUpdatedState(onPickerUnavailable)

    val multiDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
        onResult = { uris ->
            if (uris.isNotEmpty()) {
                latestOnPicked.value(uris)
            }
        },
    )

    val multiVisualMediaLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = maxItems),
        onResult = { uris ->
            if (uris.isNotEmpty()) {
                latestOnPicked.value(uris)
            }
        },
    )

    return remember(multiDocLauncher, multiVisualMediaLauncher) {
        MultiPhotoPickerActions(
            launchPhotoPicker = {
                try {
                    multiVisualMediaLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                } catch (e: Exception) {
                    Log.w(PICKER_TAG, "PickMultipleVisualMedia unavailable, falling back to OpenMultipleDocuments", e)
                    try {
                        multiDocLauncher.launch(IMAGE_MIME_TYPES)
                    } catch (fallbackErr: Exception) {
                        Log.e(PICKER_TAG, "OpenMultipleDocuments fallback also failed", fallbackErr)
                        latestOnError.value("No photo picker or file browser found on this device.")
                    }
                }
            },
            launchFileBrowser = {
                try {
                    multiDocLauncher.launch(IMAGE_MIME_TYPES)
                } catch (e: Exception) {
                    Log.e(PICKER_TAG, "OpenMultipleDocuments failed", e)
                    latestOnError.value("Could not open device file browser.")
                }
            },
        )
    }
}
