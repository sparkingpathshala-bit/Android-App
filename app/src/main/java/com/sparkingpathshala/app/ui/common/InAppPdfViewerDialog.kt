package com.sparkingpathshala.app.ui.common

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.NavigateBefore
import androidx.compose.material.icons.automirrored.filled.NavigateNext
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalResources
import androidx.core.graphics.createBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Lightweight native Android PdfRenderer preview dialog.
 * Loads PDF bytes into a temporary cache file (when not already downloaded), renders pages
 * inline with pinch-to-zoom and Previous/Next navigation, and deletes temporary preview files
 * automatically when closed so offline storage stays clean.
 */
@Composable
fun InAppPdfViewerDialog(
    title: String,
    subtitle: String = "Inline preview • Temp cache",
    existingLocalFile: File? = null,
    loadTempPdfFile: suspend () -> Result<File>,
    onOpenExternal: (File) -> Unit,
    onDismiss: () -> Unit
) {
    val resources = LocalResources.current
    var retryKey by remember { mutableIntStateOf(0) }
    var activeFile by remember { mutableStateOf<File?>(null) }
    var ownsTempFile by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var pageCount by remember { mutableIntStateOf(0) }
    var currentPageIndex by remember { mutableIntStateOf(0) }
    var renderedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isRenderingPage by remember { mutableStateOf(false) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }

    val rendererHolder = remember { mutableStateOf<Pair<ParcelFileDescriptor, PdfRenderer>?>(null) }

    // Clean up renderer handles and any temporary cache file when dismissed
    DisposableEffect(Unit) {
        onDispose {
            runCatching { rendererHolder.value?.second?.close() }
            runCatching { rendererHolder.value?.first?.close() }
            rendererHolder.value = null
            renderedBitmap = null
            if (ownsTempFile) {
                runCatching { activeFile?.delete() }
            }
        }
    }

    LaunchedEffect(retryKey, existingLocalFile?.absolutePath) {
        isLoading = true
        errorMessage = null
        renderedBitmap = null
        runCatching { rendererHolder.value?.second?.close() }
        runCatching { rendererHolder.value?.first?.close() }
        rendererHolder.value = null

        val useExisting = existingLocalFile != null && existingLocalFile.exists() && existingLocalFile.length() > 0L
        val fileResult = if (useExisting) {
            ownsTempFile = false
            Result.success(existingLocalFile)
        } else {
            ownsTempFile = true
            loadTempPdfFile()
        }

        fileResult.onSuccess { file ->
            if (ownsTempFile && activeFile != null && activeFile?.absolutePath != file.absolutePath) {
                runCatching { activeFile?.delete() }
            }
            activeFile = file
            val openResult = withContext(Dispatchers.IO) {
                runCatching {
                    val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                    val renderer = PdfRenderer(pfd)
                    pfd to renderer
                }
            }
            openResult.onSuccess { pair ->
                rendererHolder.value = pair
                pageCount = pair.second.pageCount
                currentPageIndex = 0
                isLoading = false
                if (pageCount == 0) {
                    errorMessage = "This PDF has no readable pages."
                }
            }.onFailure {
                if (ownsTempFile) runCatching { file.delete() }
                isLoading = false
                errorMessage = "Unable to preview this PDF inline. Try opening externally or downloading."
            }
        }.onFailure { err ->
            isLoading = false
            errorMessage = err.localizedMessage ?: "Failed to load PDF preview."
        }
    }

    LaunchedEffect(rendererHolder.value, currentPageIndex) {
        val renderer = rendererHolder.value?.second ?: return@LaunchedEffect
        if (currentPageIndex !in 0 until renderer.pageCount) return@LaunchedEffect
        isRenderingPage = true
        scale = 1f
        offsetX = 0f
        offsetY = 0f
        val maxWidth = minOf(resources.displayMetrics.widthPixels, 1440).coerceAtLeast(720)
        val bmp = withContext(Dispatchers.IO) {
            runCatching {
                synchronized(renderer) {
                    renderer.openPage(currentPageIndex).use { page ->
                        val ratio = page.height.toFloat() / page.width.coerceAtLeast(1).toFloat()
                        val targetHeight = (maxWidth * ratio).toInt().coerceIn(200, 2600)
                        val bitmap = createBitmap(maxWidth, targetHeight)
                        bitmap.eraseColor(AndroidColor.WHITE)
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        bitmap
                    }
                }
            }.getOrNull()
        }
        renderedBitmap = bmp
        isRenderingPage = false
        if (bmp == null && errorMessage == null) {
            errorMessage = "Unable to render page ${currentPageIndex + 1}."
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                AppTopBar(
                    title = title,
                    subtitle = subtitle,
                    onNavigationClick = onDismiss,
                    actions = {
                        val file = activeFile
                        if (file != null && file.exists() && file.length() > 0L) {
                            IconButton(onClick = { onOpenExternal(file) }) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                    contentDescription = "Open in external PDF viewer",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                )
            },
            bottomBar = {
                if (!isLoading && errorMessage == null && pageCount > 0) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 4.dp,
                        border = androidx.compose.foundation.BorderStroke(
                            0.5.dp,
                            MaterialTheme.colorScheme.outlineVariant
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { if (currentPageIndex > 0) currentPageIndex -= 1 },
                                enabled = currentPageIndex > 0 && !isRenderingPage,
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.NavigateBefore, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Prev", fontWeight = FontWeight.SemiBold)
                            }

                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = "Page ${currentPageIndex + 1} / $pageCount",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                                )
                            }

                            OutlinedButton(
                                onClick = { if (currentPageIndex < pageCount - 1) currentPageIndex += 1 },
                                enabled = currentPageIndex < pageCount - 1 && !isRenderingPage,
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Next", fontWeight = FontWeight.SemiBold)
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(Icons.AutoMirrored.Filled.NavigateNext, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)),
                contentAlignment = Alignment.Center
            ) {
                when {
                    isLoading -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                            Text(
                                text = "Loading PDF preview...",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    errorMessage != null -> {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.PictureAsPdf,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(44.dp)
                            )
                            Text(
                                text = errorMessage ?: "Unable to preview PDF.",
                                fontSize = 14.sp,
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedButton(onClick = { retryKey += 1 }, shape = RoundedCornerShape(10.dp)) {
                                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Retry")
                                }
                                Button(onClick = onDismiss, shape = RoundedCornerShape(10.dp)) {
                                    Text("Close")
                                }
                            }
                        }
                    }
                    else -> {
                        val bmp = renderedBitmap
                        if (bmp != null) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .pointerInput(currentPageIndex) {
                                        detectTransformGestures { _, pan, zoom, _ ->
                                            val newScale = (scale * zoom).coerceIn(1f, 4f)
                                            scale = newScale
                                            if (newScale > 1f) {
                                                offsetX += pan.x
                                                offsetY += pan.y
                                            } else {
                                                offsetX = 0f
                                                offsetY = 0f
                                            }
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp)
                                        .graphicsLayer(
                                            scaleX = scale,
                                            scaleY = scale,
                                            translationX = offsetX,
                                            translationY = offsetY
                                        ),
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color.White,
                                    shadowElevation = 4.dp
                                ) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "PDF page ${currentPageIndex + 1} of $pageCount",
                                        contentScale = ContentScale.FillWidth,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                        if (isRenderingPage) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
