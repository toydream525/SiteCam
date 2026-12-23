package com.sitecam.app.core.camera

import kotlin.math.abs
import kotlin.math.round

/** Routes one continuous main-camera zoom scale using only public camera metadata. */
object NativeZoomPolicy {
    fun shortcutRatio(measured: Float, range: ClosedFloatingPointRange<Float>): Float {
        if (!measured.isFinite() || measured < 1.5f) return measured
        val nominal = round(measured * 2f) / 2f
        // Only round upward: a shortcut must not request less than the optical
        // boundary. Both the label and the actual requested value use this ratio.
        return if (nominal >= measured && nominal - measured <= measured * .025f &&
            nominal in range) nominal else measured
    }

    fun usableLenses(lenses: List<CameraLensCapability>, active: CameraLensCapability): List<CameraLensCapability> =
        lenses.filter { it.lensFacing == active.lensFacing && it.appAccessible && it.photoBindable }

    fun nativeRatios(lens: CameraLensCapability): List<Float> {
        val reference = if (lens.parentLogicalCameraId != null) lens.equivalentZoomRatio ?: return emptyList()
            else CameraZoomMapping.referenceRatioForActiveLens(lens)
        // A logical group's physical IDs do not prove that setZoomRatio
        // will select those members. Offer only this public session's native
        // 1x; the rest of its system-managed range remains available to pinch.
        val range = displayRange(lens)
        return listOf(shortcutRatio(reference, range)).filter { it.isFinite() && it > 0f && it in range }
    }

    fun displayRange(lens: CameraLensCapability): ClosedFloatingPointRange<Float> {
        val reference = CameraZoomMapping.referenceRatioForActiveLens(lens)
        val min = lens.minSessionZoomRatio.coerceAtLeast(.01f) * reference
        val max = lens.maxSessionZoomRatio.coerceAtLeast(lens.minSessionZoomRatio) * reference
        return min..max
    }

    private fun sameDisplayLabel(first: Float, second: Float): Boolean =
        if (first < .75f && second < .75f) round(first * 100f) == round(second * 100f)
        else if (first >= .75f && second >= .75f) round(first * 10f) == round(second * 10f)
        else false

    fun distinctPresets(ratios: List<Float>): List<Float> = ratios.sorted().fold(emptyList()) { result, ratio ->
        if (result.any { sameDisplayLabel(it, ratio) }) result else result + ratio
    }

    fun presets(lenses: List<CameraLensCapability>): List<Float> = distinctPresets(lenses.flatMap(::nativeRatios))

    /** Physical metadata can identify reachable field-of-view stops even when
     * the platform does not permit binding the physical output independently. */
    fun logicalOpticalShortcuts(
        logical: CameraLensCapability,
        members: List<CameraLensCapability>,
        minimum: Float,
        maximum: Float
    ): List<Float> {
        if (!logical.isLogicalCamera || !minimum.isFinite() || !maximum.isFinite() || minimum <= 0f || maximum < minimum) return emptyList()
        val range = minimum..maximum
        return members.asSequence()
            .filter { it.cameraId in logical.physicalMemberIds && it.lensFacing == logical.lensFacing }
            .mapNotNull { CameraLensRoleClassifier.equivalentZoomRatio(logical.horizontalFovDegrees, it.horizontalFovDegrees) }
            .filter { it.isFinite() && it > 0f && it in range }
            .map { ratio ->
                // Align a measured ultra-wide member near the session floor to
                // the real ultra-wide boundary so tapping it reaches full FOV.
                if (minimum < 1f && ratio < 1f && abs(ratio - minimum) <= .12f) minimum
                else shortcutRatio(ratio, range)
            }
            .toList()
            .sorted()
    }

    /** Keep shortcuts restrained to real lenses; only add logical ultra-wide floor and 1x baseline. */
    fun sessionShortcuts(native: List<Float>, minimum: Float, maximum: Float): List<Float> {
        val result = native.toMutableList()
        if (minimum.isFinite() && maximum.isFinite() && minimum > 0f && minimum <= maximum) {
            if (minimum < 1f && native.none { it < 1f } && result.none { sameDisplayLabel(it, minimum) }) {
                result.add(minimum)
            }
            if (1f in minimum..maximum && result.none { sameDisplayLabel(it, 1f) }) {
                result.add(1f)
            }
        }
        return result.sorted()
    }

    fun targetLens(
        lenses: List<CameraLensCapability>,
        active: CameraLensCapability,
        requestedRatio: Float,
        exactNativeStop: Boolean = false
    ): CameraLensCapability {
        val available = usableLenses(lenses, active)
        val activeRange = displayRange(active)
        // Only public sessions enter this list. Physical metadata by itself
        // must never create a selectable lens or an optical shortcut.
        val logicalCoverage = nativeRatios(active)
        val activeBest = logicalCoverage.filter { it <= requestedRatio + .001f }.maxOrNull() ?: 0f
        val candidates = available.filter { requestedRatio in displayRange(it) }
        val best = candidates.maxByOrNull { lens ->
            nativeRatios(lens).filter { it <= requestedRatio + .001f }.maxOrNull() ?: 0f
        } ?: return active
        val bestNative = nativeRatios(best).filter { it <= requestedRatio + .001f }.maxOrNull() ?: 0f
        if (requestedRatio in activeRange && bestNative <= activeBest + .025f) return active
        // A small upward threshold avoids repeated rebinds around a native
        // boundary. Downward crossing leaves immediately so no request is
        // clamped below the current lens's optical minimum.
        if (!exactNativeStop && abs(requestedRatio - bestNative) > .001f &&
            requestedRatio in activeRange && requestedRatio < bestNative * 1.02f) return active
        return best
    }
}
