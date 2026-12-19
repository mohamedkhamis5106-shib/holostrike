package com.example.ar

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

class TacticalFeedback(context: Context) {
    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    private val tone = runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 45) }.getOrNull()

    fun playShot(sound: Boolean, haptics: Boolean) {
        if (haptics) vibrate(35L, 180)
        if (sound) runCatching { tone?.startTone(ToneGenerator.TONE_PROP_ACK, 55) }
    }

    fun playHit(sound: Boolean, haptics: Boolean) {
        if (haptics) vibrate(50L, 240)
        if (sound) runCatching { tone?.startTone(ToneGenerator.TONE_PROP_BEEP2, 70) }
    }

    fun playBlocked(sound: Boolean, haptics: Boolean) {
        if (haptics) vibrate(25L, 90)
        if (sound) runCatching { tone?.startTone(ToneGenerator.TONE_SUP_ERROR, 80) }
    }

    fun playLoot(sound: Boolean, haptics: Boolean) {
        if (haptics) vibrate(70L, 200)
        if (sound) runCatching { tone?.startTone(ToneGenerator.TONE_PROP_PROMPT, 130) }
    }

    fun playRevive(sound: Boolean, haptics: Boolean) {
        if (haptics) vibrate(120L, 220)
        if (sound) runCatching { tone?.startTone(ToneGenerator.TONE_CDMA_CONFIRM, 180) }
    }

    fun playReload(sound: Boolean) {
        if (sound) runCatching { tone?.startTone(ToneGenerator.TONE_PROP_NACK, 90) }
    }

    private fun vibrate(ms: Long, amp: Int) {
        runCatching {
            val v = vibrator ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                v.vibrate(VibrationEffect.createOneShot(ms, amp.coerceIn(1, 255)))
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(ms)
            }
        }
    }

    fun release() {
        runCatching { tone?.release() }
    }
}
