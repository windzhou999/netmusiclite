package com.netmusiclite.data

import android.os.Build

object DeviceCompat {
    private val vendor = (Build.MANUFACTURER + "/" + Build.BRAND).lowercase()

     
    val isHuaweiWatch: Boolean by lazy {
        vendor.contains("huawei") || runCatching {
            Class.forName("com.huawei.android.os.VibratorEx")
        }.isSuccess
    }

    

    val isColorOsWatch: Boolean by lazy {
        vendor.contains("oppo") || vendor.contains("oneplus") || vendor.contains("realme") ||
            runCatching {
                Class.forName("android.os.linearmotorvibrator.LinearmotorVibrator")
            }.isSuccess
    }

    val isXiaomiWatch: Boolean by lazy {
        com.netmusiclite.ui.components.AppHaptics.isXiaomi
    }

    

    val useInAppVolume: Boolean get() = !isColorOsWatch

    

    val useInAppSwipeBack: Boolean get() = !isColorOsWatch

    

    val useNativeWearRotary: Boolean by lazy {
        com.netmusiclite.ui.components.shouldUseNativeWearRotary(
            android.os.Build.VERSION.SDK_INT,
            isXiaomiWatch,
        )
    }
}
