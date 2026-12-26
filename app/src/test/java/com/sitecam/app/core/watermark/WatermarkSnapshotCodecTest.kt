package com.sitecam.app.core.watermark

import com.sitecam.app.core.watermark.model.BuiltInWatermarkFieldKeys
import com.sitecam.app.core.watermark.model.WatermarkData
import com.sitecam.app.core.watermark.model.WatermarkFieldItem
import com.sitecam.app.core.watermark.model.WatermarkSnapshotCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class WatermarkSnapshotCodecTest {
    @Test fun consecutiveTimeTogglesUseLatestValue() {
        var presentation = com.sitecam.app.core.watermark.model.WatermarkPresentation()
        for (bit in listOf(1, 2, 1, 4, 8, 2)) {
            presentation = com.sitecam.app.core.watermark.model.WatermarkPresentation.decode(
                presentation.toggleTimePart(bit).encode())
        }
        assertEquals(3, presentation.timeMask)
    }

    @Test fun allCaptureTimeCombinationsAndLegacyMasks() {
        for (text in listOf("2026-12-26T22:38:07", "2026/12/26 22:38:07")) {
            val data = WatermarkData(timeMask = 15, systemValueOverrides = mapOf(BuiltInWatermarkFieldKeys.DATE_TIME to text))
            assertEquals(text, data.builtInValue(BuiltInWatermarkFieldKeys.DATE_TIME))
        }
        val expected = listOf(null, "2026", "12.26", "2026.12.26",
            "22:38", "2026 22:38", "12.26 22:38", "2026.12.26 22:38",
            "07秒", "2026 07秒", "12.26 07秒", "2026.12.26 07秒",
            "22:38:07", "2026 22:38:07", "12.26 22:38:07", "2026.12.26 22:38:07")
        val key = BuiltInWatermarkFieldKeys.DATE_TIME
        expected.forEachIndexed { mask, value ->
            val data = WatermarkData(timeMask = mask, systemValueOverrides = mapOf(key to "2026.12.26 22:38:07"))
            assertEquals("mask $mask", value, data.builtInValue(key))
            assertEquals(mask, requireNotNull(WatermarkSnapshotCodec.decode(WatermarkSnapshotCodec.encode(data))).timeMask)
        }
        assertEquals(3, requireNotNull(WatermarkSnapshotCodec.decode("""{"dateOnly":true}""")).timeMask)
        assertEquals(15, requireNotNull(WatermarkSnapshotCodec.decode("""{}""")).timeMask)
    }

    @Test fun dateOnlyFormatsStandardOverridesWithoutChangingStoredValues() {
        val key = BuiltInWatermarkFieldKeys.DATE_TIME
        val original = "2026.12.26 22:38:43"
        val data = WatermarkData(captureTimestamp = 123456789L, timeMask = 3,
            systemValueOverrides = mapOf(key to original))
        assertEquals("2026.12.26", data.builtInValue(key))
        assertEquals(original, data.copy(timeMask = 15).builtInValue(key))
        assertEquals(original, data.systemValueOverrides[key])
        assertEquals(123456789L, data.captureTimestamp)
        assertEquals("现场复核时间", data.copy(systemValueOverrides = mapOf(key to "现场复核时间")).builtInValue(key))
    }

    @Test fun presentationIsFrozenAndOldSnapshotsKeepDefaults() {
        val data = WatermarkData(styleType = "INFO_BOARD", styleTitles = mapOf("INFO_BOARD" to "", "INSPECTION" to "巡检 A"),
            timeMask = 3, captureTimestamp = 1700000000000L, captureTimeZoneId = "Asia/Shanghai")
        val restored = requireNotNull(WatermarkSnapshotCodec.decode(WatermarkSnapshotCodec.encode(data)))
        assertEquals(data.styleTitles, restored.styleTitles)
        assertEquals(3, restored.timeMask)
        assertEquals("2023.11.15", restored.builtInValue(BuiltInWatermarkFieldKeys.DATE_TIME))
        assertEquals("手动时间", restored.copy(systemValueOverrides = mapOf(BuiltInWatermarkFieldKeys.DATE_TIME to "手动时间"))
            .builtInValue(BuiltInWatermarkFieldKeys.DATE_TIME))
        val old = requireNotNull(WatermarkSnapshotCodec.decode("""{"version":4}"""))
        assertEquals(emptyMap<String, String>(), old.styleTitles)
        assertEquals(15, old.timeMask)
    }

    @Test fun weatherIsFrozenInTheCaptureSnapshotAndOldPhotosHaveNoInventedWeather() {
        val data = WatermarkData(weatherText = "多云 18℃")
        val restored = WatermarkSnapshotCodec.decode(WatermarkSnapshotCodec.encode(data))!!
        assertEquals("多云 18℃", restored.builtInValue(BuiltInWatermarkFieldKeys.WEATHER))
        assertNull(WatermarkSnapshotCodec.decode("""{"version":4}""")!!.builtInValue(BuiltInWatermarkFieldKeys.WEATHER))
        assertEquals("小雨 16℃", data.copy(systemValueOverrides = mapOf(BuiltInWatermarkFieldKeys.WEATHER to "小雨 16℃"))
            .builtInValue(BuiltInWatermarkFieldKeys.WEATHER))
    }

    @Test fun frozenCaptureZoneAndSaveTargetSurviveRetryInAnotherSystemZone() {
        val previous = java.util.TimeZone.getDefault()
        try {
            java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Asia/Shanghai"))
            val original = WatermarkData(captureTimestamp = 1700000000000L,
                captureTimeZoneId = "Asia/Shanghai", saveToSystemGallery = true, saveOriginalToSystemGallery = true)
            val snapshot = WatermarkSnapshotCodec.encode(original)
            java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("America/Los_Angeles"))
            val restored = WatermarkSnapshotCodec.decode(snapshot)!!
            assertEquals("2023.11.15 06:13:20", restored.builtInValue(BuiltInWatermarkFieldKeys.DATE_TIME))
            assertEquals(true, restored.saveToSystemGallery)
            assertTrue(restored.saveOriginalToSystemGallery)
            assertEquals("原拍摄记录", restored.copy(systemValueOverrides = mapOf(BuiltInWatermarkFieldKeys.DATE_TIME to "原拍摄记录"))
                .builtInValue(BuiltInWatermarkFieldKeys.DATE_TIME))
            val old = WatermarkSnapshotCodec.decode("""{"version":2,"altitude":0,"enabledSystemFields":["ELEVATION"]}""")!!
            assertNull(old.captureTimeZoneId)
            assertNull(old.saveToSystemGallery)
            assertEquals(false, old.saveOriginalToSystemGallery)
            assertTrue(BuiltInWatermarkFieldKeys.ELEVATION in old.enabledSystemFields)
        } finally { java.util.TimeZone.setDefault(previous) }
    }

    @Test
    fun roundTripKeepsCaptureTimeLocationAndCustomFields() {
        val original = WatermarkData(
            projectName = "现场工程",
            categoryName = "桥梁",
            captureTimestamp = 1787654321000L,
            latitude = 43.123456,
            longitude = 125.654321,
            altitude = 222.5,
            addressText = "施工现场",
            userName = "ninjaaqua",
            enabledSystemFields = setOf(BuiltInWatermarkFieldKeys.PROJECT_NAME, BuiltInWatermarkFieldKeys.GPS),
            systemValueOverrides = mapOf(BuiltInWatermarkFieldKeys.PROJECT_NAME to "固定工程名"),
            customFields = listOf(WatermarkFieldItem("LOT", "标段", "二标段", true)),
            fieldLabels = mapOf("PROJECT_NAME" to "今日水印"),
            fieldOrder = listOf("LOT", "PROJECT_NAME", "GPS"),
            styleType = "INFO_BOARD",
            fontSizeScale = 1.4f,
            opacity = 0.7f,
            marginDp = 20,
            position = "TOP_RIGHT"
        )

        val decoded = WatermarkSnapshotCodec.decode(WatermarkSnapshotCodec.encode(original))

        assertNotNull(decoded)
        assertEquals(original.projectName, decoded?.projectName)
        assertEquals(original.captureTimestamp, decoded?.captureTimestamp)
        assertEquals(original.latitude, decoded?.latitude)
        assertEquals(original.longitude, decoded?.longitude)
        assertEquals(original.enabledSystemFields, decoded?.enabledSystemFields)
        assertEquals(original.customFields, decoded?.customFields)
        assertEquals(original.fieldLabels, decoded?.fieldLabels)
        assertEquals(original.fieldOrder, decoded?.fieldOrder)
        assertEquals(original.styleType, decoded?.styleType)
        assertTrue(kotlin.math.abs(original.opacity - (decoded?.opacity ?: 0f)) < 0.001f)
    }

    @Test
    fun invalidOrMissingSnapshotDoesNotCrashRetryPath() {
        assertNull(WatermarkSnapshotCodec.decode(null))
        assertNull(WatermarkSnapshotCodec.decode("not-json"))
    }

    @Test
    fun explicitEmptyBuiltInFieldArrayRemainsEmpty() {
        val json = """
            {"projectName":"工程","enabledSystemFields":[],"customFields":[]}
        """.trimIndent()

        val decoded = WatermarkSnapshotCodec.decode(json)

        assertNotNull(decoded)
        assertTrue(decoded?.enabledSystemFields?.isEmpty() == true)
        assertNull(decoded?.fieldOrder)
        assertTrue(decoded?.fieldLabels?.isEmpty() == true)
    }

    @Test
    fun legacySnapshotDoesNotGainTheNewElevationField() {
        val json = """
            {"version":1,"projectName":"旧工程","altitude":0.0,
             "enabledSystemFields":["PROJECT_NAME","ELEVATION","GPS"]}
        """.trimIndent()

        val decoded = WatermarkSnapshotCodec.decode(json)

        assertNotNull(decoded)
        assertTrue(decoded?.enabledSystemFields?.contains(BuiltInWatermarkFieldKeys.PROJECT_NAME) == true)
        assertTrue(decoded?.enabledSystemFields?.contains(BuiltInWatermarkFieldKeys.GPS) == true)
        assertTrue(decoded?.enabledSystemFields?.contains(BuiltInWatermarkFieldKeys.ELEVATION) == false)
    }

    @Test
    fun currentSnapshotKeepsZeroAndNegativeElevationWhenEnabled() {
        listOf(0.0, -4.25).forEach { altitude ->
            val original = WatermarkData(
                projectName = "现场工程",
                altitude = altitude,
                locationStatus = "FRESH",
                enabledSystemFields = setOf(BuiltInWatermarkFieldKeys.ELEVATION)
            )
            val decoded = WatermarkSnapshotCodec.decode(WatermarkSnapshotCodec.encode(original))

            assertEquals(altitude, decoded?.altitude)
            assertTrue(decoded?.enabledSystemFields?.contains(BuiltInWatermarkFieldKeys.ELEVATION) == true)
            assertEquals(String.format(java.util.Locale.US, "%.1f m", altitude), decoded?.builtInValue(BuiltInWatermarkFieldKeys.ELEVATION))
        }
    }

    @Test
    fun unavailableElevationIsExplicitAndNeverZero() {
        val data = WatermarkData(
            altitude = null,
            locationStatus = "UNAVAILABLE",
            enabledSystemFields = setOf(BuiltInWatermarkFieldKeys.ELEVATION)
        )

        assertEquals("暂不可用", data.builtInValue(BuiltInWatermarkFieldKeys.ELEVATION))
    }

    @Test
    fun elevationIgnoresSavedOverrideWhenLocationIsStaleOrNonFinite() {
        val stale = WatermarkData(
            altitude = 18.5,
            locationStatus = "STALE",
            systemValueOverrides = mapOf(BuiltInWatermarkFieldKeys.ELEVATION to "旧海拔 999.0 m"),
            enabledSystemFields = setOf(BuiltInWatermarkFieldKeys.ELEVATION)
        )
        assertEquals("暂不可用", stale.builtInValue(BuiltInWatermarkFieldKeys.ELEVATION))

        val nan = WatermarkData(
            altitude = Double.NaN,
            locationStatus = "FRESH",
            systemValueOverrides = mapOf(BuiltInWatermarkFieldKeys.ELEVATION to "旧海拔"),
            enabledSystemFields = setOf(BuiltInWatermarkFieldKeys.ELEVATION)
        )
        val infinite = nan.copy(altitude = Double.POSITIVE_INFINITY)
        assertEquals("暂不可用", nan.builtInValue(BuiltInWatermarkFieldKeys.ELEVATION))
        assertEquals("暂不可用", infinite.builtInValue(BuiltInWatermarkFieldKeys.ELEVATION))
    }

    @Test
    fun otherBuiltInOverridesRemainSupported() {
        val data = WatermarkData(
            projectName = "实时工程",
            systemValueOverrides = mapOf(BuiltInWatermarkFieldKeys.PROJECT_NAME to "固定工程"),
            enabledSystemFields = setOf(BuiltInWatermarkFieldKeys.PROJECT_NAME)
        )
        assertEquals("固定工程", data.builtInValue(BuiltInWatermarkFieldKeys.PROJECT_NAME))
    }
}
