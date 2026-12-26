package com.mindcore.oss.ui.compose.components

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Precision
import java.io.File

/**
 * Lightweight image loader built on [AsyncImage] (no SubcomposeLayout overhead)
 * so scrolling feeds stay smooth on budget/entry-level Android 10/11 devices.
 */
@Composable
fun MemoryImageOrPlaceholder(
    imagePath: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    shape: Shape = RoundedCornerShape(0.dp),
    placeholderIcon: ImageVector = MindCoreIcons.Image
) {
    val context = LocalContext.current
    val model = remember(imagePath) {
        resolveImageModel(imagePath)
    }
    var showPlaceholder by remember(model) { mutableStateOf(model == null) }

    val imageRequest = remember(model, context) {
        model?.let {
            val isRemote = it is Uri && (it.scheme == "http" || it.scheme == "https")
            ImageRequest.Builder(context)
                .data(it)
                .allowRgb565(true)
                .precision(Precision.INEXACT)
                .diskCachePolicy(if (isRemote) CachePolicy.ENABLED else CachePolicy.DISABLED)
                .build()
        }
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center
    ) {
        if (imageRequest != null) {
            AsyncImage(
                model = imageRequest,
                contentDescription = contentDescription,
                modifier = Modifier.fillMaxSize(),
                contentScale = contentScale,
                onSuccess = { showPlaceholder = false },
                onError = { showPlaceholder = true },
                onLoading = { showPlaceholder = true }
            )
        }
        if (showPlaceholder || imageRequest == null) {
            MindCoreIcon(
                imageVector = placeholderIcon,
                contentDescription = null,
                modifier = Modifier.size(36.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun resolveImageModel(imagePath: String?): Any? {
    val trimmed = imagePath?.trim().orEmpty()
    if (trimmed.isEmpty()) return null
    return when {
        trimmed.startsWith("content://") ||
            trimmed.startsWith("file://") ||
            trimmed.startsWith("http://") ||
            trimmed.startsWith("https://") ||
            trimmed.startsWith("android.resource://") -> Uri.parse(trimmed)
        else -> {
            val file = File(trimmed)
            if (file.exists()) file else null
        }
    }
}
