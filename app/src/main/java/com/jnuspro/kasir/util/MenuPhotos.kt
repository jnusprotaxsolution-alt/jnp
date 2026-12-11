package com.jnuspro.kasir.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/** Foto menu dari galeri/kamera: dikecilkan (maks 640 px), disalin ke penyimpanan internal aplikasi. */
object MenuPhotos {
    private const val MAX = 640
    private val cache = object : LruCache<String, ImageBitmap>(16 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
    }

    private fun dir(ctx: Context) = File(ctx.filesDir, "menu-foto").apply { mkdirs() }

    /** Salin & kecilkan foto, kembalikan path file baru (disimpan di MenuItemEntity.photoUri). */
    suspend fun import(ctx: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            val bmp: Bitmap = if (Build.VERSION.SDK_INT >= 28) {
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver, uri)) { d, info, _ ->
                    val s = info.size
                    val scale = MAX.toFloat() / maxOf(s.width, s.height)
                    if (scale < 1f) d.setTargetSize((s.width * scale).toInt().coerceAtLeast(1), (s.height * scale).toInt().coerceAtLeast(1))
                    d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                }
            } else {
                val b = ctx.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it) }!!
                val scale = MAX.toFloat() / maxOf(b.width, b.height)
                if (scale < 1f) Bitmap.createScaledBitmap(b, (b.width * scale).toInt(), (b.height * scale).toInt(), true) else b
            }
            val f = File(dir(ctx), UUID.randomUUID().toString() + ".jpg")
            f.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 82, it) }
            f.path
        }.getOrNull()
    }

    /** Hapus file foto lama milik aplikasi (bukan file pengguna). */
    fun delete(ctx: Context, path: String?) {
        if (path == null) return
        val f = File(path)
        if (f.parentFile == dir(ctx)) { f.delete(); cache.remove(path) }
    }

    fun load(path: String): ImageBitmap? = cache.get(path) ?: runCatching {
        BitmapFactory.decodeFile(path)?.asImageBitmap()?.also { cache.put(path, it) }
    }.getOrNull()
}

/** Muat foto menu di latar belakang (tidak membuat daftar menu tersendat). */
@Composable
fun rememberMenuPhoto(path: String?): ImageBitmap? {
    val img by produceState<ImageBitmap?>(null, path) {
        value = if (path.isNullOrBlank()) null else withContext(Dispatchers.IO) { MenuPhotos.load(path) }
    }
    return img
}
