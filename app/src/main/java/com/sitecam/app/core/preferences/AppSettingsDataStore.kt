package com.sitecam.app.core.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

// A corrupt store must not take the whole camera uiState combine() down with
// it: every settings key below reads from this single flow.
private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(
    name = "sitecam_preferences",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
)

class AppSettingsDataStore(
    context: Context,
    private val store: DataStore<Preferences> = context.dataStore
) {

    companion object {
        val PROJECT_SELECTION_CLEARED = booleanPreferencesKey("project_selection_cleared")
        val SELECTED_PROJECT_ID = longPreferencesKey("selected_project_id")
        val FLASH_MODE = stringPreferencesKey("flash_mode")
        val ORIENTATION_LOCKED = booleanPreferencesKey("orientation_locked")
        val LOCKED_ORIENTATION = intPreferencesKey("locked_orientation")
        val ACTIVE_TEMPLATE_ID = longPreferencesKey("active_template_id")
        val NAMING_PATTERN = stringPreferencesKey("naming_pattern")
        val PHOTO_PROFILE = stringPreferencesKey("photo_profile_v050")
        val SAVE_TO_GALLERY = booleanPreferencesKey("save_to_gallery")
        val SAVE_ORIGINAL_TO_GALLERY = booleanPreferencesKey("save_original_to_gallery")
        val CAPTURE_ORIENTATION = stringPreferencesKey("capture_orientation")
        val SHUTTER_SOUND_ENABLED = booleanPreferencesKey("shutter_sound_enabled")
        val JPEG_QUALITY = intPreferencesKey("jpeg_quality")
        val QUICK_ISSUE_MODE = booleanPreferencesKey("quick_issue_mode")
        val EXPORT_TREE_URI = stringPreferencesKey("export_tree_uri")
        val RECENT_PROJECT_IDS = stringPreferencesKey("recent_project_ids")
        val CAMERA_CONTROL_STYLE = stringPreferencesKey("camera_control_style")
        val SNAPSHOT_ENABLED = booleanPreferencesKey("snapshot_enabled")
        val SNAPSHOT_SHUTTER_SPEED = intPreferencesKey("snapshot_shutter_speed")
    }

    fun presentation(templateId: Long): Flow<com.sitecam.app.core.watermark.model.WatermarkPresentation> =
        store.data.map { prefs ->
            val raw = prefs[stringPreferencesKey("watermark_presentation_$templateId")]
            com.sitecam.app.core.watermark.model.WatermarkPresentation.decode(raw)
        }
    suspend fun updatePresentation(templateId: Long, style: String?, title: String?) {
        val key = stringPreferencesKey("watermark_presentation_$templateId")
        store.edit { prefs ->
            val old = com.sitecam.app.core.watermark.model.WatermarkPresentation.decode(prefs[key])
            val titles = old.titles.toMutableMap()
            if (style != null) { if (title == null) titles.remove(style) else titles[style] = title }
            prefs[key] = com.sitecam.app.core.watermark.model.WatermarkPresentation(titles, old.timeMask).encode()
        }
    }
    suspend fun toggleTimePart(templateId: Long, bit: Int) {
        val key = stringPreferencesKey("watermark_presentation_$templateId")
        store.edit { prefs ->
            val old = com.sitecam.app.core.watermark.model.WatermarkPresentation.decode(prefs[key])
            prefs[key] = old.toggleTimePart(bit).encode()
        }
    }
    fun addressParts(templateId: Long) = store.data.map { it[intPreferencesKey("watermark_address_parts_$templateId")] ?: 15 }
    suspend fun toggleAddressPart(templateId: Long, index: Int) {
        val key = intPreferencesKey("watermark_address_parts_$templateId")
        store.edit { it[key] = (it[key] ?: 15) xor (1 shl index) }
    }

    val projectSelectionCleared = store.data.map { it[PROJECT_SELECTION_CLEARED] ?: false }

    val selectedProjectId: Flow<Long?> = store.data.map { preferences ->
        preferences[SELECTED_PROJECT_ID]
    }

    val flashMode: Flow<String> = store.data.map { preferences ->
        preferences[FLASH_MODE] ?: "AUTO"
    }

    val orientationLocked: Flow<Boolean> = store.data.map { preferences ->
        preferences[ORIENTATION_LOCKED] ?: false
    }

    val lockedOrientation: Flow<Int> = store.data.map { preferences ->
        preferences[LOCKED_ORIENTATION] ?: 0
    }

    val activeTemplateId: Flow<Long> = store.data.map { preferences ->
        preferences[ACTIVE_TEMPLATE_ID] ?: 1L
    }

    val namingPattern: Flow<String> = store.data.map { preferences ->
        preferences[NAMING_PATTERN] ?: "{project}_{date}_{time}"
    }

    val photoQualityProfile = store.data.map {
        runCatching { com.sitecam.app.core.media.PhotoQualityProfile.valueOf(it[PHOTO_PROFILE].orEmpty()) }
            .getOrDefault(com.sitecam.app.core.media.PhotoQualityProfile.SMART)
    }
    val saveToSystemGallery = store.data.map { it[SAVE_TO_GALLERY] ?: false }
    val saveOriginalToSystemGallery = store.data.map { it[SAVE_ORIGINAL_TO_GALLERY] ?: false }
    val captureOrientation = store.data.map {
        runCatching { com.sitecam.app.core.camera.CaptureOrientation.valueOf(it[CAPTURE_ORIENTATION].orEmpty()) }
            .getOrDefault(com.sitecam.app.core.camera.CaptureOrientation.AUTO)
    }
    val shutterSoundEnabled: Flow<Boolean> = store.data.map { it[SHUTTER_SOUND_ENABLED] ?: true }
    val cameraControlStyle: Flow<String> = store.data.map { it[CAMERA_CONTROL_STYLE] ?: "NORMAL" }
    val snapshotEnabled = store.data.map { it[SNAPSHOT_ENABLED] ?: true }
    val snapshotShutterSpeed = store.data.map { com.sitecam.app.core.camera.SnapshotPolicy.shutterSpeed(it[SNAPSHOT_SHUTTER_SPEED] ?: 250) }
    suspend fun setSnapshotEnabled(value: Boolean) { store.edit { it[SNAPSHOT_ENABLED] = value } }
    suspend fun setSnapshotShutterSpeed(value: Int) { store.edit { it[SNAPSHOT_SHUTTER_SPEED] = com.sitecam.app.core.camera.SnapshotPolicy.shutterSpeed(value) } }
    suspend fun setPhotoQualityProfile(value: com.sitecam.app.core.media.PhotoQualityProfile) {
        store.edit { it[PHOTO_PROFILE] = value.name }
    }
    suspend fun setSaveToSystemGallery(value: Boolean) { store.edit { it[SAVE_TO_GALLERY] = value } }
    suspend fun setSaveOriginalToSystemGallery(value: Boolean) { store.edit { it[SAVE_ORIGINAL_TO_GALLERY] = value } }
    suspend fun setCaptureOrientation(value: com.sitecam.app.core.camera.CaptureOrientation) {
        store.edit { it[CAPTURE_ORIENTATION] = value.name }
    }
    suspend fun setShutterSoundEnabled(value: Boolean) {
        store.edit { it[SHUTTER_SOUND_ENABLED] = value }
    }
    suspend fun setCameraControlStyle(value: String) { store.edit { it[CAMERA_CONTROL_STYLE] = value } }

    val jpegQuality: Flow<Int> = store.data.map { preferences ->
        preferences[JPEG_QUALITY] ?: 95
    }

    val quickIssueMode: Flow<Boolean> = store.data.map { preferences ->
        preferences[QUICK_ISSUE_MODE] ?: false
    }

    val exportTreeUri: Flow<String?> = store.data.map { preferences ->
        preferences[EXPORT_TREE_URI]
    }

    /** IDs of projects successfully selected from a camera or project list. */
    val recentProjectIds: Flow<List<Long>> = store.data.map { preferences ->
        preferences[RECENT_PROJECT_IDS]
            .orEmpty()
            .split(',')
            .mapNotNull { it.trim().toLongOrNull() }
            .distinct()
    }

    suspend fun setSelectedProjectId(projectId: Long?) {
        store.edit { preferences ->
            preferences[PROJECT_SELECTION_CLEARED] = projectId == null
            if (projectId == null) preferences.remove(SELECTED_PROJECT_ID)
            else preferences[SELECTED_PROJECT_ID] = projectId
        }
    }

    /** Select a project and update its recent history in one DataStore edit. */
    suspend fun setSelectedProjectIdAndRecordRecent(projectId: Long) {
        store.edit { preferences ->
            preferences[PROJECT_SELECTION_CLEARED] = false
            preferences[SELECTED_PROJECT_ID] = projectId
            val current = preferences[RECENT_PROJECT_IDS]
                .orEmpty()
                .split(',')
                .mapNotNull { it.trim().toLongOrNull() }
                .filter { it != projectId }
            preferences[RECENT_PROJECT_IDS] = (listOf(projectId) + current).take(8).joinToString(",")
        }
    }

    suspend fun setFlashMode(flashMode: String) {
        store.edit { preferences ->
            preferences[FLASH_MODE] = flashMode
        }
    }

    suspend fun setOrientationLocked(locked: Boolean, orientation: Int = 0) {
        store.edit { preferences ->
            preferences[ORIENTATION_LOCKED] = locked
            preferences[LOCKED_ORIENTATION] = orientation
        }
    }

    suspend fun setActiveTemplateId(templateId: Long) {
        store.edit { preferences ->
            preferences[ACTIVE_TEMPLATE_ID] = templateId
        }
    }

    suspend fun setNamingPattern(pattern: String) {
        store.edit { preferences ->
            preferences[NAMING_PATTERN] = pattern
        }
    }

    suspend fun setJpegQuality(quality: Int) {
        store.edit { preferences ->
            preferences[JPEG_QUALITY] = quality.coerceIn(70, 100)
        }
    }

    suspend fun setQuickIssueMode(enabled: Boolean) {
        store.edit { preferences ->
            preferences[QUICK_ISSUE_MODE] = enabled
        }
    }

    suspend fun setExportTreeUri(uri: String?) {
        store.edit { preferences ->
            if (uri.isNullOrBlank()) preferences.remove(EXPORT_TREE_URI)
            else preferences[EXPORT_TREE_URI] = uri
        }
    }

}
