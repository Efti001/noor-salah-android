package com.noorsalah.app.notifications

import androidx.annotation.RawRes
import com.noorsalah.app.R
import com.noorsalah.app.data.AdhanSound

object AdhanSoundRes {
    @RawRes
    fun rawResIdFor(sound: AdhanSound): Int? = when (sound) {
        AdhanSound.MAKKAH -> R.raw.adhan_makkah
        AdhanSound.MADINAH -> R.raw.adhan_madinah
        AdhanSound.AL_AQSA -> R.raw.adhan_alaqsa
        AdhanSound.EGYPT -> R.raw.adhan_egypt
        AdhanSound.NASSER_AL_QATAMI -> R.raw.adhan_qatami
        AdhanSound.BASIC_NOTIFICATION -> null
        AdhanSound.SILENT -> null
    }
}
