package com.andplay.app.bridge

import com.andplay.app.BuildConfig
import com.andplay.app.service.WifiLowLatencyPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class WifiLowLatencyFlavorTest {
    @Test
    fun remoteVariantNeverControlsDeviceWideWifiMode() {
        assertEquals("remote", BuildConfig.FLAVOR)
        assertFalse(WifiLowLatencyPolicy.supportsForce(BuildConfig.FLAVOR))
    }
}
