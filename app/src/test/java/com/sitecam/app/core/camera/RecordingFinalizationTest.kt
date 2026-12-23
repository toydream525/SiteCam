package com.sitecam.app.core.camera

import org.junit.Assert.*
import org.junit.Test

class RecordingFinalizationTest {
    @Test fun longRecordingMustKeepItsTail() {
        assertTrue(completeRecording(125000, 124970))
        assertFalse(completeRecording(125000, 60000))
        assertFalse(completeRecording(3600000, 3599000))
        assertFalse(completeRecording(0, 0))
    }
}
