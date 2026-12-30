package com.example.ui.screens

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.LruCache
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.data.LibraryCategorySummary
import com.example.data.LibraryItemEntity
import com.example.data.LibraryItemType
import com.example.library.LibraryStorageHelper
import com.example.ui.components.EmeAnimatedIcon
import com.example.ui.components.EmeAnimatedIconBadge
import com.example.ui.components.EmeCard
import com.example.ui.components.EmeIconKind
import com.example.ui.components.GlassCircleButton
import com.example.ui.theme.EmeThemeTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal val LibraryAccentPalette = listOf(
    Color(0xFF2563EB), // Cobalt Blue
    Color(0xFF0EA5E9), // Optical Cyan
    Color(0xFF6366F1), // Indigo
    Color(0xFF10B981), // Emerald
    Color(0xFFF59E0B), // Amber
    Color(0xFFEC4899)  // Rose
)

internal fun libraryAccentColor(index: Int): Color =
    LibraryAccentPalette[index.mod(LibraryAccentPalette.size).let { if (it < 0) it + LibraryAccentPalette.size else it }]

private object VideoThumbCache {
    private val cache = object : LruCache<String, Bitmap>(32) {}
    fun get(key: String): Bitmap? = cache.get(key)
    fun put(key: String, bitmap: Bitmap) {
        cache.put(key, bitmap)
    }
}

@Composable
internal fun LibraryVideoThumbnail(
    uriString: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var bitmap by remember(uriString) { mutableStateOf(VideoThumbCache.get(uriString)) }

    LaunchedEffect(uriString) {
        if (bitmap != null || uriString.isBlank()) return@LaunchedEffect
        val loaded = withContext(Dispatchers.IO) {
            runCatching {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(context, Uri.parse(uriString))
                    retriever.getFrameAtTime(500_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        ?: retriever.frameAtTime
                } finally {
                    runCatching { retriever.release() }
                }
            }.getOrNull()
        }
        if (loaded != null) {
            VideoThumbCache.put(uriString, loaded)
            bitmap = loaded
        }
    }

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        val current = bitmap
        if (current != null) {
            Image(
                bitmap = current.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.24f))
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                accent.copy(alpha = 0.38f),
                                Color(0xFF0A1224).copy(alpha = 0.90f)
                            )
                        )
                    )
            )
        }
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.56f))
                .border(1.dp, Color.White.copy(alpha = 0.45f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            EmeAnimatedIcon(
                kind = EmeIconKind.PLAY,
                size = 20.dp,
                tint = Color.White,
                accentTint = Color.White.copy(alpha = 0.22f)
            )
        }
    }
}

@Composable
internal fun LibraryMediaGridCard(
    item: LibraryItemEntity,
    accent: Color,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onDeleteRequest: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = EmeThemeTokens.colors
    val context = LocalContext.current
    var menuExpanded by remember { mutableStateOf(false) }

    EmeCard(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onOpen)
            .testTag("library_media_card_${item.id}"),
        cornerRadius = 20.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .background(c.glassSurfaceInner)
            ) {
                if (item.type == LibraryItemType.PHOTO) {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(Uri.parse(item.storageUriString))
                            .crossfade(true)
                            .build(),
                        contentDescription = item.displayName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    LibraryVideoThumbnail(
                        uriString = item.storageUriString,
                        accent = accent,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                // Bottom subtle gradient for legibility
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(48.dp)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.58f))
                            )
                        )
                )

                // Type badge pill
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color.Black.copy(alpha = 0.55f),
                    border = BorderStroke(0.6.dp, Color.White.copy(alpha = 0.25f)),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                ) {
                    Text(
                        text = item.type.label,
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }

                // Overflow action button (48dp touch target)
                Box(
                    modifier = Modifier.align(Alignment.TopEnd)
                ) {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("library_item_menu_${item.id}")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.52f))
                                .border(0.6.dp, Color.White.copy(alpha = 0.30f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "⋯",
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        containerColor = c.dialogContainer
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.library_share), color = c.textPrimary) },
                            onClick = {
                                menuExpanded = false
                                onShare()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_delete), color = c.danger) },
                            onClick = {
                                menuExpanded = false
                                onDeleteRequest()
                            }
                        )
                    }
                }

                Text(
                    text = LibraryStorageHelper.formatFileSize(item.fileSizeBytes),
                    color = Color.White.copy(alpha = 0.90f),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(horizontal = 9.dp, vertical = 6.dp)
                )
            }

            Text(
                text = item.displayName,
                color = c.textPrimary,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontWeight = FontWeight.Medium,
                    fontSize = 12.5.sp
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp)
            )
        }
    }
}

@Composable
internal fun LibraryFileRow(
    item: LibraryItemEntity,
    accent: Color,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onDeleteRequest: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = EmeThemeTokens.colors
    val dateLabel = remember(item.addedAtMillis) {
        SimpleDateFormat("dd.MM.yyyy", Locale.US).format(Date(item.addedAtMillis))
    }

    EmeCard(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onOpen)
            .testTag("library_file_row_${item.id}"),
        cornerRadius = 20.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            EmeAnimatedIconBadge(
                kind = EmeIconKind.DOCUMENT,
                backgroundColor = accent,
                badgeSize = 42.dp,
                iconSize = 20.dp
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.displayName,
                    color = c.textPrimary,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${LibraryStorageHelper.formatFileSize(item.fileSizeBytes)} · $dateLabel",
                    color = c.textSecondary,
                    style = MaterialTheme.typography.labelSmall
                )
            }
            IconButton(
                onClick = onShare,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("library_file_share_${item.id}")
            ) {
                EmeAnimatedIcon(
                    kind = EmeIconKind.SHARE,
                    size = 18.dp,
                    tint = c.primaryBright,
                    contentDescription = stringResource(R.string.library_share)
                )
            }
            IconButton(
                onClick = onDeleteRequest,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("library_file_delete_${item.id}")
            ) {
                EmeAnimatedIcon(
                    kind = EmeIconKind.TRASH,
                    size = 18.dp,
                    tint = c.danger,
                    contentDescription = stringResource(R.string.action_delete)
                )
            }
        }
    }
}

@Composable
internal fun CategoryEditorDialog(
    editingCategory: LibraryCategorySummary?,
    onDismiss: () -> Unit,
    onSave: (name: String, accentIndex: Int) -> Unit
) {
    val c = EmeThemeTokens.colors
    var name by remember(editingCategory) { mutableStateOf(editingCategory?.name ?: "") }
    var selectedColorIdx by remember(editingCategory) { mutableIntStateOf(editingCategory?.accentColorIndex ?: 0) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.dialogContainer,
        title = {
            Text(
                text = if (editingCategory == null) {
                    stringResource(R.string.library_new_category)
                } else {
                    stringResource(R.string.library_rename_category)
                },
                color = c.textPrimary,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 48) name = it },
                    placeholder = {
                        Text(
                            text = stringResource(R.string.library_category_name_hint),
                            color = c.textTertiary
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = c.textPrimary,
                        unfocusedTextColor = c.textPrimary,
                        focusedBorderColor = c.primaryBright,
                        unfocusedBorderColor = c.hairline,
                        cursorColor = c.primaryBright
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("library_category_name_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LibraryAccentPalette.forEachIndexed { idx, color ->
                        val selected = idx == selectedColorIdx
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable { selectedColorIdx = idx }
                                .testTag("library_color_$idx"),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(if (selected) 34.dp else 28.dp)
                                    .clip(CircleShape)
                                    .background(color)
                                    .border(
                                        width = if (selected) 2.5.dp else 0.dp,
                                        color = if (selected) Color.White else Color.Transparent,
                                        shape = CircleShape
                                    )
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name, selectedColorIdx) },
                enabled = name.trim().isNotEmpty(),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = c.primary,
                    contentColor = Color.White
                ),
                modifier = Modifier.testTag("library_category_save_button")
            ) {
                Text(stringResource(R.string.action_save), fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel), color = c.textSecondary)
            }
        }
    )
}

@Composable
internal fun LibraryAddChooserDialog(
    onPickMedia: () -> Unit,
    onPickFiles: () -> Unit,
    onDismiss: () -> Unit
) {
    val c = EmeThemeTokens.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.dialogContainer,
        title = {
            Text(
                text = stringResource(R.string.library_add),
                color = c.textPrimary,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = c.glassSurfaceHigh,
                    border = BorderStroke(0.9.dp, c.glassRimTop),
                    onClick = onPickMedia,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("library_pick_media_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        EmeAnimatedIconBadge(
                            kind = EmeIconKind.PHOTO,
                            backgroundColor = Color(0xFF2563EB),
                            badgeSize = 40.dp,
                            iconSize = 20.dp
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = stringResource(R.string.library_pick_media),
                            color = c.textPrimary,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = c.glassSurfaceHigh,
                    border = BorderStroke(0.9.dp, c.glassRimTop),
                    onClick = onPickFiles,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("library_pick_files_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        EmeAnimatedIconBadge(
                            kind = EmeIconKind.DOCUMENT,
                            backgroundColor = Color(0xFF0EA5E9),
                            badgeSize = 40.dp,
                            iconSize = 20.dp
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = stringResource(R.string.library_pick_files),
                            color = c.textPrimary,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel), color = c.textSecondary)
            }
        }
    )
}

@Composable
internal fun LibraryPhotoPreviewDialog(
    item: LibraryItemEntity,
    onDismiss: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit
) {
    val context = LocalContext.current
    var scale by remember(item.id) { mutableFloatStateOf(1f) }
    var offset by remember(item.id) { mutableStateOf(Offset.Zero) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.96f))
        ) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(Uri.parse(item.storageUriString))
                    .crossfade(true)
                    .build(),
                contentDescription = item.displayName,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(item.id) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val newScale = (scale * zoom).coerceIn(1f, 4f)
                            scale = newScale
                            offset = if (newScale > 1f) {
                                Offset(offset.x + pan.x, offset.y + pan.y)
                            } else {
                                Offset.Zero
                            }
                        }
                    }
                    .graphicsLayer(
                        scaleX = scale,
                        scaleY = scale,
                        translationX = offset.x,
                        translationY = offset.y
                    )
            )

            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 14.dp, vertical = 34.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                GlassCircleButton(
                    iconKind = EmeIconKind.CLOSE,
                    contentDescription = stringResource(R.string.action_cancel),
                    onClick = onDismiss,
                    tint = Color.White,
                    testTag = "library_preview_close"
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.displayName,
                        color = Color.White,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = LibraryStorageHelper.formatFileSize(item.fileSizeBytes),
                        color = Color.White.copy(alpha = 0.72f),
                        style = MaterialTheme.typography.labelSmall
                    )
                }
                GlassCircleButton(
                    iconKind = EmeIconKind.SHARE,
                    contentDescription = stringResource(R.string.library_share),
                    onClick = onShare,
                    tint = Color.White,
                    testTag = "library_preview_share"
                )
                Spacer(Modifier.width(8.dp))
                GlassCircleButton(
                    iconKind = EmeIconKind.TRASH,
                    contentDescription = stringResource(R.string.action_delete),
                    onClick = onDelete,
                    tint = Color(0xFFF87171),
                    testTag = "library_preview_delete"
                )
            }
        }
    }
}
