package com.sitecam.app.core.camera

import android.content.Context
import android.util.Log
import androidx.camera.core.CameraSelector
import androidx.camera.core.UseCaseGroup
import androidx.camera.extensions.ExtensionMode
import androidx.camera.extensions.ExtensionSessionConfig
import androidx.camera.extensions.ExtensionsManager
import androidx.camera.lifecycle.ProcessCameraProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull

internal object VendorPhotoPolicy {
    fun enabled(smart: Boolean, quick: Boolean, burst: Boolean, video: Boolean, flash: String) =
        smart && !quick && !burst && !video && (flash == "OFF" || flash == "AUTO")

    // AUTO lets the OEM choose the scene. Never force a multi-second night exposure.
    fun modes(flash: String): List<Int> = when (flash) {
        "AUTO" -> listOf(ExtensionMode.AUTO)
        "OFF" -> listOf(ExtensionMode.AUTO, ExtensionMode.HDR)
        else -> emptyList()
    }

    fun preservesCamera(normalId: String?, extensionId: String?) =
        normalId != null && normalId == extensionId

    fun preservesZoom(min: Float, max: Float, vendorMin: Float, vendorMax: Float) =
        min.isFinite() && max.isFinite() && min > 0f && max >= min &&
            vendorMin.isFinite() && vendorMin > 0f && vendorMin <= min &&
            vendorMax.isFinite() && vendorMax >= max
}

internal class VendorPhotoExtensions {
    private var manager: ExtensionsManager? = null
    private var failed = false
    private var sessionGeneration = 0L

    suspend fun prepare(context: Context, provider: ProcessCameraProvider) {
        if (manager != null || failed) return
        val generation = sessionGeneration
        try {
            val prepared = withTimeoutOrNull(900L) { ExtensionsManager.getInstance(context, provider) }
            if (generation != sessionGeneration) return
            manager = prepared
            failed = prepared == null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (generation == sessionGeneration) disable(e)
        } catch (e: LinkageError) {
            if (generation == sessionGeneration) disable(e)
        }
    }

    fun disable(error: Throwable) {
        failed = true
        Log.w("SiteCamExtensions", "Using regular CameraX session", error)
    }

    fun resetSession() { sessionGeneration++; failed = false }

    fun config(provider: ProcessCameraProvider, selector: CameraSelector, group: UseCaseGroup,
               flash: String): ExtensionSessionConfig? {
        val extensions = manager ?: return null
        if (failed || selector.physicalCameraId != null) return null
        val normal = provider.getCameraInfo(selector)
        val zoom = normal.zoomState.value ?: return null
        for (mode in VendorPhotoPolicy.modes(flash)) {
            if (!extensions.isExtensionAvailable(selector, mode)) continue
            val config = ExtensionSessionConfig(mode, extensions, group.useCases, group.viewPort)
            val info = provider.getCameraInfo(selector, config)
            if (!info.isSessionConfigSupported(config)) continue
            if (!VendorPhotoPolicy.preservesCamera(CameraCapabilityInspector.cameraIdOf(normal),
                    CameraCapabilityInspector.cameraIdOf(info))) continue
            val range = info.zoomState.value ?: continue
            if (!VendorPhotoPolicy.preservesZoom(zoom.minZoomRatio, zoom.maxZoomRatio,
                    range.minZoomRatio, range.maxZoomRatio)) continue
            if (flash == "AUTO" && normal.hasFlashUnit() && !info.hasFlashUnit()) continue
            return config
        }
        return null
    }
}
