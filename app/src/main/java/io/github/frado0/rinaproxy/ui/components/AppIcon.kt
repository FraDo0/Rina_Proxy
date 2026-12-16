package io.github.frado0.rinaproxy.ui.components

import android.content.Context
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import io.github.frado0.rinaproxy.ui.theme.LocalRinaColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val ICON_SIZE_PX = 120

/** Icon decoding is not cheap; this cache avoids re-decoding the same package while the list scrolls. */
private val iconCache = LruCache<String, ImageBitmap>(96)

/**
 * Shows an app's icon inside a rounded tile (prototype uses 40dp `rounded-xl` squares);
 * falls back to a blank placeholder when the package name is empty or the app is uninstalled.
 */
@Composable
fun AppIcon(packageName: String?, modifier: Modifier = Modifier) {
    val rina = LocalRinaColors.current
    val tile = modifier
        .clip(RoundedCornerShape(12.dp))
        .background(rina.well)
    if (packageName.isNullOrEmpty()) {
        Box(tile)
        return
    }
    val context = LocalContext.current
    val icon by produceState<ImageBitmap?>(iconCache[packageName], packageName) {
        if (value == null) {
            value = withContext(Dispatchers.IO) { loadIcon(context, packageName) }
        }
    }
    val bitmap = icon
    if (bitmap != null) {
        Image(bitmap = bitmap, contentDescription = null, modifier = tile)
    } else {
        Box(tile)
    }
}

private fun loadIcon(context: Context, packageName: String): ImageBitmap? = runCatching {
    val drawable = context.packageManager.getApplicationIcon(packageName)
    val bitmap = drawable.toBitmap(width = ICON_SIZE_PX, height = ICON_SIZE_PX).asImageBitmap()
    iconCache.put(packageName, bitmap)
    bitmap
}.getOrNull()
