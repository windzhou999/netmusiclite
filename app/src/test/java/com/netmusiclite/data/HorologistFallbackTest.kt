package com.netmusiclite.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class HorologistFallbackTest {
    @Test fun playerSelectionRespectsInstalledSupport() {
        val hasHoro = AppearancePrefs.horologistAvailable
        with(AppearancePrefs) {
            setInterfaceStyle("classic")
            selectClassicGooglePlayer(true)
            assertEquals(hasHoro, useHorologistPlayer)
            selectClassicGooglePlayer(false)
            assertFalse(useHorologistPlayer)
            setInterfaceStyle("m3e")
            for (bg in listOf(M3eBackgroundStyle.BLACK, M3eBackgroundStyle.AMBIENT, M3eBackgroundStyle.COVER_BLUR)) {
                setM3eBackgroundStyle(bg)
                setM3ePlayerStyle(M3ePlayerStyle.HOROLOGIST)
                assertEquals(hasHoro, useHorologistPlayer)
                if (!hasHoro) assertEquals(M3ePlayerStyle.LEGACY, m3ePlayerStyleEffective)
                setM3ePlayerStyle(M3ePlayerStyle.LEGACY)
                assertEquals(hasHoro && bg != M3eBackgroundStyle.COVER_BLUR, useHorologistPlayer)
            }
            setInterfaceStyle("classic")
        }
    }
}
