package com.jnuspro.kasir.util

import android.content.Context
import android.content.Intent
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.jnuspro.kasir.MainActivity
import com.jnuspro.kasir.R

/**
 * Android 8+ tidak mengizinkan aplikasi menaruh ikon di layar utama secara diam-diam saat diinstal.
 * Yang diizinkan: meminta lewat dialog sistem "Tambahkan ke layar utama", pengguna tinggal menekan Tambah.
 */
object HomeShortcut {
    fun supported(ctx: Context) = ShortcutManagerCompat.isRequestPinShortcutSupported(ctx)

    fun request(ctx: Context): Boolean {
        if (!supported(ctx)) return false
        val intent = Intent(ctx, MainActivity::class.java).setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val info = ShortcutInfoCompat.Builder(ctx, "kasir-home")
            .setShortLabel(ctx.getString(R.string.app_name))
            .setIcon(IconCompat.createWithResource(ctx, R.mipmap.ic_launcher))
            .setIntent(intent)
            .build()
        return ShortcutManagerCompat.requestPinShortcut(ctx, info, null)
    }
}
