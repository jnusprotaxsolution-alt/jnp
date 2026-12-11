package com.jnuspro.kasir.util

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/** Bunyi "ting-ting" pendek saat pembayaran berhasil (dibuat langsung di aplikasi, tanpa file suara). */
object PaySound {
    private const val RATE = 22050
    private val pcm: ShortArray by lazy {
        val notes = listOf(1318.5 to 0.0, 1975.5 to 0.11) // E6 lalu B6
        val n = (RATE * 0.55).toInt()
        ShortArray(n) { i ->
            val t = i.toDouble() / RATE
            var v = 0.0
            notes.forEach { (f, start) ->
                if (t >= start) {
                    val tt = t - start
                    v += (sin(2 * PI * f * tt) + 0.3 * sin(4 * PI * f * tt)) * exp(-tt * 7.5)
                }
            }
            (v * 0.38 * Short.MAX_VALUE).toInt().coerceIn(-32767, 32767).toShort()
        }
    }

    fun play() {
        runCatching {
            val track = AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setBufferSizeInBytes(pcm.size * 2)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            track.write(pcm, 0, pcm.size)
            track.setNotificationMarkerPosition(pcm.size)
            track.setPlaybackPositionUpdateListener(object : AudioTrack.OnPlaybackPositionUpdateListener {
                override fun onMarkerReached(t: AudioTrack) { t.release() }
                override fun onPeriodicNotification(t: AudioTrack) {}
            })
            track.play()
        }
    }
}
