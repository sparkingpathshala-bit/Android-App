package com.sparkingpathshala.app.ui.theme

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.Log
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.sparkingpathshala.app.core.BitmapMemoryCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Memory-bounded Base64 image decoder backed by [BitmapMemoryCache] and RGB_565 downsampling.
 */
@Composable
fun AsyncBase64Image(
    base64String: String?,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    contentScale: ContentScale = ContentScale.Crop
) {
    var bitmap by remember(base64String) { mutableStateOf<Bitmap?>(null) }

    DisposableEffect(base64String) {
        onDispose {
            bitmap = null
        }
    }

    LaunchedEffect(base64String) {
        if (!base64String.isNullOrEmpty()) {
            val cleanBase64 = if (base64String.contains(",")) {
                base64String.substringAfter(",")
            } else {
                base64String
            }

            val cached = BitmapMemoryCache.get(cleanBase64)
            if (cached != null && !cached.isRecycled) {
                bitmap = cached
                return@LaunchedEffect
            }

            withContext(Dispatchers.IO) {
                try {
                    val decodedBytes = Base64.decode(cleanBase64, Base64.DEFAULT)

                    val options = BitmapFactory.Options().apply {
                        inJustDecodeBounds = true
                    }
                    BitmapFactory.decodeByteArray(decodedBytes, 0, decodedBytes.size, options)

                    val reqDim = 384
                    var inSampleSize = 1
                    if (options.outHeight > reqDim || options.outWidth > reqDim) {
                        val halfHeight = options.outHeight / 2
                        val halfWidth = options.outWidth / 2
                        while ((halfHeight / inSampleSize) >= reqDim && (halfWidth / inSampleSize) >= reqDim) {
                            inSampleSize *= 2
                        }
                    }

                    options.inJustDecodeBounds = false
                    options.inSampleSize = inSampleSize.coerceAtLeast(1)
                    options.inPreferredConfig = Bitmap.Config.RGB_565

                    val decodedBitmap = BitmapFactory.decodeByteArray(decodedBytes, 0, decodedBytes.size, options)
                    if (decodedBitmap != null) {
                        BitmapMemoryCache.put(cleanBase64, decodedBitmap)
                        bitmap = decodedBitmap
                    }
                } catch (_: Exception) {
                    if (com.sparkingpathshala.app.BuildConfig.DEBUG) {
                        Log.w("AsyncBase64Image", "Unable to decode embedded image payload")
                    }
                }
            }
        } else {
            bitmap = null
        }
    }

    val currentBitmap = bitmap
    if (currentBitmap != null && !currentBitmap.isRecycled) {
        Image(
            bitmap = currentBitmap.asImageBitmap(),
            contentDescription = contentDescription,
            modifier = modifier,
            contentScale = contentScale
        )
    } else {
        Box(
            modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "No Photo",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}
