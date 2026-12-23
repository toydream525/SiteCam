package com.sitecam.app.core.camera

import androidx.camera.extensions.ExtensionMode
import org.junit.Assert.*
import org.junit.Test

class VendorPhotoPolicyTest {
    @Test fun onlyRegularSmartStillsCanUseExtensions() {
        for (flags in 0..15) {
            for (flash in listOf("AUTO", "OFF", "ON", "TORCH")) {
                assertEquals(flags == 1 && flash in listOf("AUTO", "OFF"),
                    VendorPhotoPolicy.enabled(flags and 1 != 0, flags and 2 != 0,
                        flags and 4 != 0, flags and 8 != 0, flash))
            }
        }
    }

    @Test fun neverForceNightOrMixHdrWithFlash() {
        assertEquals(listOf(ExtensionMode.AUTO), VendorPhotoPolicy.modes("AUTO"))
        assertEquals(listOf(ExtensionMode.AUTO, ExtensionMode.HDR), VendorPhotoPolicy.modes("OFF"))
        assertTrue(VendorPhotoPolicy.modes("TORCH").isEmpty())
    }

    @Test fun keepBothEndsOfLogicalZoomRange() {
        assertTrue(VendorPhotoPolicy.preservesZoom(.6f, 8f, .6f, 10f))
        assertFalse(VendorPhotoPolicy.preservesZoom(.6f, 8f, 1f, 8f))
        assertFalse(VendorPhotoPolicy.preservesZoom(.6f, 8f, .6f, 3f))
        assertFalse(VendorPhotoPolicy.preservesZoom(.6f, 8f, Float.NaN, 12f))
    }
}
