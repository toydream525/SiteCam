package com.sitecam.app.core.camera

import com.sitecam.app.core.media.PhotoQualityProfile
import org.junit.Assert.*
import org.junit.Test

class SnapshotPolicyTest {
    @Test fun burstAlwaysUsesSnapshotEvenWhenSingleShotSnapshotIsOff() {
        assertTrue(SnapshotPolicy.enabled(false, true))
        assertTrue(SnapshotPolicy.enabled(true, true))
        assertTrue(SnapshotPolicy.enabled(true, false))
        assertFalse(SnapshotPolicy.enabled(false, false))
    }
    @Test fun singleShotHonoursSelectedQualityAndBurstRetainsClear() {
        for (quality in PhotoQualityProfile.entries.filter { it != PhotoQualityProfile.SMART }) {
            assertSame(quality, SnapshotPolicy.profile(false, quality, false))
            assertSame(PhotoQualityProfile.CLEAR, SnapshotPolicy.profile(true, quality, false))
        }
    }
    @Test fun smartQualityRespondsToCaptureConditions() {
        val smart = PhotoQualityProfile.SMART
        assertSame(PhotoQualityProfile.CLEAR, SnapshotPolicy.profile(false, smart, true))
        assertSame(PhotoQualityProfile.ORIGINAL, SnapshotPolicy.profile(false, smart, false))
    }
}
