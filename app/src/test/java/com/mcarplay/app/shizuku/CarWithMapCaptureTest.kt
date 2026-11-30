package com.mcarplay.app.shizuku

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CarWithMapCaptureTest {
    private val mapLayer =
        "- Output Layer 0xa(SurfaceView[com.autonavi.minimap/com.autonavi.map.activity.UcarMapActivity](BLAST)#123)"

    @Test
    fun `selects the foreground output that actually renders the map`() {
        val dump =
            """
            Display 101 (virtual, "com.miui.carlink")
              - Output Layer 0xa(com.miui.carlink/HomeActivity#123)
            Display 11529215047386697048 (virtual, "com.miui.carlink")
              $mapLayer
            """.trimIndent()
        assertEquals("11529215047386697048", CarWithMapCapture.findDisplay(dump))
    }

    @Test
    fun `selects minimap during a handoff and excludes the physical screen`() {
        val handoff =
            """
            Display 101 (virtual, "com.miui.carlink")
              $mapLayer
            Display 102 (virtual, "com.xiaomi.ucar.minimap")
              $mapLayer
            """.trimIndent()
        assertEquals("102", CarWithMapCapture.findDisplay(handoff))
        val physicalOnly =
            """
            Display 101 (virtual, "com.miui.carlink")
            Display 102 (physical, "")
              $mapLayer
            """.trimIndent()
        assertNull(CarWithMapCapture.findDisplay(physicalOnly))
    }
}
