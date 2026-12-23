@file:android.annotation.SuppressLint("UnsafeOptInUsageError")

package com.sitecam.app.core.camera

/** Bound the tail tolerance even for recordings spanning hours. */
internal fun completeRecording(sourceMs: Long, outputMs: Long): Boolean =
    sourceMs > 0 && outputMs > 0 &&
        kotlin.math.abs(outputMs - sourceMs) <= (sourceMs / 100).coerceIn(150L, 500L)
