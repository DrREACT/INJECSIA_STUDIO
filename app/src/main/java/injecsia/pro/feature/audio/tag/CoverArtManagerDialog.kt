package injecsia.pro.feature.audio.tag

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import injecsia.pro.core.model.CoverArtCandidate
import injecsia.pro.core.model.CoverArtExportOptions
import injecsia.pro.core.model.CoverImageFormat
import injecsia.pro.core.model.NormalizedCropRect
import injecsia.pro.core.model.TagArtworkEntry
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CoverArtManagerDialog(
    currentPictures: List<TagArtworkEntry>,
    candidates: List<CoverArtCandidate>,
    canWriteArtwork: Boolean,
    albumLabel: String,
    onLoadCandidateBytes: suspend (CoverArtCandidate) -> ByteArray?,
    onApplyImageBytes: (bytes: ByteArray, options: CoverArtExportOptions, applyToAlbum: Boolean) -> Unit,
    onRemoveCover: (applyToAlbum: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var pendingBytes by remember(currentPictures) {
        mutableStateOf(currentPictures.firstOrNull()?.data)
    }
    var imageFormat by remember { mutableStateOf(CoverImageFormat.JPEG) }
    var maxDimensionPx by remember { mutableStateOf<Int?>(1200) }
    var jpegQuality by remember { mutableFloatStateOf(92f) }
    var keepBackup by remember { mutableStateOf(true) }
    var applyToAlbum by remember { mutableStateOf(false) }

    // Interactive Crop Parameters
    var cropMode by remember { mutableStateOf(false) }
    var cropLeft by remember { mutableFloatStateOf(0f) }
    var cropTop by remember { mutableFloatStateOf(0f) }
    var cropRight by remember { mutableFloatStateOf(1f) }
    var cropBottom by remember { mutableFloatStateOf(1f) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                if (bytes != null) {
                    pendingBytes = bytes
                    cropLeft = 0f; cropTop = 0f; cropRight = 1f; cropBottom = 1f
                }
            }
        }
    }

    val safImagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                if (bytes != null) {
                    pendingBytes = bytes
                    cropLeft = 0f; cropTop = 0f; cropRight = 1f; cropBottom = 1f
                }
            }
        }
    }

    val previewBitmap = remember(pendingBytes) {
        pendingBytes?.let { data ->
            runCatching {
                val opts = BitmapFactory.Options().apply { inSampleSize = 1 }
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(data, 0, data.size, bounds)
                var ss = 1
                while (bounds.outWidth / ss > 900 || bounds.outHeight / ss > 900) ss *= 2
                opts.inSampleSize = ss
                BitmapFactory.decodeByteArray(data, 0, data.size, opts)?.asImageBitmap()
            }.getOrNull()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Üz Qabığı İdarəetməsi") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 500.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.shapes.medium),
                    contentAlignment = Alignment.Center,
                ) {
                    if (previewBitmap != null) {
                        Image(
                            bitmap = previewBitmap,
                            contentDescription = "Üz qabığı önizləməsi",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                        )
                        if (cropMode) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val l = cropLeft.coerceIn(0f, 0.9f) * size.width
                                val t = cropTop.coerceIn(0f, 0.9f) * size.height
                                val r = cropRight.coerceIn(cropLeft + 0.1f, 1f) * size.width
                                val b = cropBottom.coerceIn(cropTop + 0.1f, 1f) * size.height
                                drawRect(Color.Black.copy(alpha = 0.45f))
                                drawRect(
                                    color = Color.White,
                                    topLeft = Offset(l, t),
                                    size = Size(r - l, b - t),
                                    style = Stroke(width = 4f),
                                )
                            }
                        }
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Filled.Image, contentDescription = null, modifier = Modifier.size(48.dp))
                            Text("Üz qabığı yoxdur", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        enabled = canWriteArtwork,
                        modifier = Modifier.weight(1f).testTag("cover_pick_photo"),
                    ) {
                        Icon(Icons.Filled.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(4.dp))
                        Text("Qalereya")
                    }
                    OutlinedButton(
                        onClick = { safImagePicker.launch(arrayOf("image/*")) },
                        enabled = canWriteArtwork,
                        modifier = Modifier.weight(1f).testTag("cover_pick_saf"),
                    ) {
                        Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(4.dp))
                        Text("Fayl seç")
                    }
                }

                if (previewBitmap != null && canWriteArtwork) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(
                            selected = cropMode,
                            onClick = { cropMode = !cropMode },
                            leadingIcon = { Icon(Icons.Filled.Crop, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text("Kəs (Crop)") },
                        )
                        OutlinedButton(
                            onClick = {
                                onRemoveCover(applyToAlbum)
                                onDismiss()
                            },
                            modifier = Modifier.testTag("cover_remove_btn"),
                        ) {
                            Icon(Icons.Filled.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.size(4.dp))
                            Text("Sil")
                        }
                    }
                }

                if (cropMode) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Kəsmə çərçivəsi (Sol/Sağ & Üst/Alt)", style = MaterialTheme.typography.labelMedium)
                        Slider(value = cropLeft, onValueChange = { cropLeft = it.coerceAtMost(cropRight - 0.1f) }, valueRange = 0f..0.9f)
                        Slider(value = cropRight, onValueChange = { cropRight = it.coerceAtLeast(cropLeft + 0.1f) }, valueRange = 0.1f..1f)
                        Slider(value = cropTop, onValueChange = { cropTop = it.coerceAtMost(cropBottom - 0.1f) }, valueRange = 0f..0.9f)
                        Slider(value = cropBottom, onValueChange = { cropBottom = it.coerceAtLeast(cropTop + 0.1f) }, valueRange = 0.1f..1f)
                    }
                }

                if (candidates.isNotEmpty()) {
                    HorizontalDivider()
                    Text("Aşkarlanmış mənbələr (prioritet sırası ilə)", style = MaterialTheme.typography.labelLarge)
                    candidates.forEach { candidate ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    scope.launch {
                                        val loaded = onLoadCandidateBytes(candidate)
                                        if (loaded != null) {
                                            pendingBytes = loaded
                                        }
                                    }
                                },
                            shape = MaterialTheme.shapes.small,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(candidate.sourceType.labelAz, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                    Text(candidate.label, style = MaterialTheme.typography.bodySmall)
                                }
                                if (candidate.widthPx != null && candidate.heightPx != null) {
                                    Text("${candidate.widthPx}x${candidate.heightPx}", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }

                if (canWriteArtwork) {
                    HorizontalDivider()
                    Text("İxrac formatı və keyfiyyət", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CoverImageFormat.entries.forEach { fmt ->
                            FilterChip(
                                selected = imageFormat == fmt,
                                onClick = { imageFormat = fmt },
                                label = { Text(fmt.name) },
                            )
                        }
                    }

                    Text("Maksimum ölçü", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(null to "Orijinal", 1500 to "1500px", 1200 to "1200px", 800 to "800px").forEach { (dim, label) ->
                            FilterChip(
                                selected = maxDimensionPx == dim,
                                onClick = { maxDimensionPx = dim },
                                label = { Text(label) },
                            )
                        }
                    }

                    if (imageFormat == CoverImageFormat.JPEG) {
                        Text("JPEG keyfiyyəti: ${jpegQuality.toInt()}%", style = MaterialTheme.typography.labelMedium)
                        Slider(value = jpegQuality, onValueChange = { jpegQuality = it }, valueRange = 60f..100f)
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().clickable { keepBackup = !keepBackup },
                    ) {
                        Checkbox(checked = keepBackup, onCheckedChange = { keepBackup = it })
                        Text("Orijinal şəklin ehtiyat nüsxəsini saxla", style = MaterialTheme.typography.bodySmall)
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().clickable { applyToAlbum = !applyToAlbum },
                    ) {
                        Checkbox(checked = applyToAlbum, onCheckedChange = { applyToAlbum = it })
                        Text("Bütün \"$albumLabel\" albomuna tətbiq et", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Bağla")
            }
        },
        confirmButton = {
            if (canWriteArtwork) {
                Button(
                    onClick = {
                        val bytes = pendingBytes ?: return@Button
                        val options = CoverArtExportOptions(
                            format = imageFormat,
                            maxDimensionPx = maxDimensionPx,
                            jpegQuality = jpegQuality.toInt(),
                            cropRect = NormalizedCropRect(cropLeft, cropTop, cropRight, cropBottom),
                            keepOriginalBackup = keepBackup,
                        )
                        onApplyImageBytes(bytes, options, applyToAlbum)
                        onDismiss()
                    },
                    enabled = pendingBytes != null,
                    modifier = Modifier.testTag("cover_apply_btn"),
                ) {
                    Text(if (applyToAlbum) "Alboma yaz" else "Hazırla")
                }
            }
        },
    )
}
