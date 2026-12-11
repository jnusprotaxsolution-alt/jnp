package com.jnuspro.kasir.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import java.io.File

/** Logo toko & gambar latar: disalin ke penyimpanan internal aplikasi (tetap ada walau foto asli dihapus). */
class Branding(private val ctx: Context) {
    enum class Kind(val file: String, val maxSide: Int) { LOGO("logo.png", 512), BACKGROUND("background.jpg", 1600) }

    /** Naik setiap kali gambar berubah agar tampilan memuat ulang. */
    val version = MutableStateFlow(0)

    fun file(kind: Kind) = File(ctx.filesDir, kind.file)
    fun exists(kind: Kind) = file(kind).exists()

    fun load(kind: Kind, maxSide: Int = kind.maxSide): Bitmap? {
        val f = file(kind)
        if (!f.exists()) return null
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, opts)
        var sample = 1
        while (maxOf(opts.outWidth, opts.outHeight) / (sample * 2) >= maxSide) sample *= 2
        return BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    suspend fun import(kind: Kind, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val src: Bitmap = if (Build.VERSION.SDK_INT >= 28) {
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver, uri)) { d, info, _ ->
                    val s = info.size
                    val scale = kind.maxSide.toFloat() / maxOf(s.width, s.height)
                    if (scale < 1f) d.setTargetSize((s.width * scale).toInt().coerceAtLeast(1), (s.height * scale).toInt().coerceAtLeast(1))
                    d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                }
            } else {
                ctx.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it) }!!.let { b ->
                    val scale = kind.maxSide.toFloat() / maxOf(b.width, b.height)
                    if (scale < 1f) Bitmap.createScaledBitmap(b, (b.width * scale).toInt(), (b.height * scale).toInt(), true) else b
                }
            }
            file(kind).outputStream().use { out ->
                if (kind == Kind.LOGO) src.compress(Bitmap.CompressFormat.PNG, 100, out) else src.compress(Bitmap.CompressFormat.JPEG, 85, out)
            }
            version.value++
            true
        }.getOrDefault(false)
    }

    fun remove(kind: Kind) { file(kind).delete(); version.value++ }
}
