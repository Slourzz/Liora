package com.liora.android.ui.haptics

import android.content.Context
import android.os.Build
import androidx.annotation.RequiresApi
import android.util.Log

//Vibrator es el que ejecuta la vibración
import android.os.Vibrator

//Especifíca como será la vibración
import android.os.VibrationEffect

object Haptics {
        fun click(context: Context) {
            Log.e("LioraHaptics", "CLICK INVOCADO")

            val vibrator = context.getSystemService(Vibrator::class.java) ?: return
            if (Build.VERSION.SDK_INT < 26) {
                Log.e("LioraHaptics", "LEGACY")
                vibrator.vibrate(30L)
            } else if (

                Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                Primitives.supportedBy(vibrator)
            ) {
                Log.e("LioraHaptics", "COMPOSITION")
                vibrator.vibrate(Primitives.compose())
            } else {
                val amplitudeControl = vibrator.hasAmplitudeControl()
                Log.e("LioraHaptics", "AMPLITUDE CONTROL=$amplitudeControl")
                if (amplitudeControl) {
                    val timings = longArrayOf(0L, 8L, 18L, 14L)
                    val amplitudes = intArrayOf(0, 44, 0, 157)
                    val effect = VibrationEffect.createWaveform(timings, amplitudes, -1)
                    vibrator.vibrate(effect)
                } else {
                    val timings = longArrayOf(0L, 18L, 20L, 31L)
                    val effect = VibrationEffect.createWaveform(timings,-1)
                    vibrator.vibrate(effect)
                    Log.e("LioraHaptics", "WAVEFORM")
                }

            }
        }
    }
@RequiresApi(Build.VERSION_CODES.R)
private object Primitives {
    fun supportedBy(vibrator: Vibrator): Boolean {
        val tick = vibrator.areAllPrimitivesSupported(
            VibrationEffect.Composition.PRIMITIVE_TICK)
        val click = vibrator.areAllPrimitivesSupported(
            VibrationEffect.Composition.PRIMITIVE_CLICK)
        Log.e("LioraHaptics", "TICK=$tick")
        Log.e("LioraHaptics", "CLICK=$click")
        return tick && click
    }

    fun compose(): VibrationEffect {
        var composition = VibrationEffect.startComposition()
        composition = composition.addPrimitive(
            VibrationEffect.Composition.PRIMITIVE_TICK,
            0.4f,
            0
        )
        composition = composition.addPrimitive(
            VibrationEffect.Composition.PRIMITIVE_CLICK,
            0.75f,
            18
        )
        return composition.compose()
    }
}




