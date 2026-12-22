package com.padunada.app.ui.components

import android.content.res.Resources
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalResources
import com.padunada.app.model.Concert
import com.padunada.app.ui.theme.DeepTeal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Foto artis, atau ilustrasi venue bila fotonya belum ada, untuk kartu konser di dalam daftar. */
@Composable
fun ConcertCardImage(concert: Concert, modifier: Modifier = Modifier) {
    val photo = CoverPhotos.of(concert)
    val id = photo?.image ?: ConcertArt.venueBanner(concert.venueFamily, concert.stageConfig)
    val resources = LocalResources.current
    var bitmap by remember(id) { mutableStateOf(CardBitmaps.cached(id)) }
    LaunchedEffect(id) {
        if (bitmap == null) bitmap = withContext(Dispatchers.Default) { CardBitmaps.load(resources, id) }
    }
    Box(modifier = modifier.background(DeepTeal)) {
        bitmap?.let {
            Image(
                bitmap = it,
                contentDescription = photo?.subject,
                contentScale = ContentScale.Crop,
                // Potong dari bawah supaya kepala orang di foto tetap utuh.
                alignment = if (photo != null) Alignment.TopCenter else Alignment.Center,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

/** Dekode di luar thread UI dan simpan sementara, supaya daftar konser tidak tersendat saat digulir. */
private object CardBitmaps {
    private const val MAX_BYTES = 32 * 1024 * 1024
    private const val MIN_WIDTH = 1000

    private val cache = object : LruCache<Int, ImageBitmap>(MAX_BYTES) {
        override fun sizeOf(key: Int, value: ImageBitmap) = value.asAndroidBitmap().allocationByteCount
    }

    fun cached(@DrawableRes id: Int): ImageBitmap? = cache.get(id)

    fun load(resources: Resources, @DrawableRes id: Int): ImageBitmap? {
        cached(id)?.let { return it }
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true; inScaled = false }
        BitmapFactory.decodeResource(resources, id, options)
        options.inJustDecodeBounds = false
        options.inSampleSize = 1
        while (options.outWidth / (options.inSampleSize * 2) >= MIN_WIDTH) options.inSampleSize *= 2
        return BitmapFactory.decodeResource(resources, id, options)?.asImageBitmap()?.also { cache.put(id, it) }
    }
}
