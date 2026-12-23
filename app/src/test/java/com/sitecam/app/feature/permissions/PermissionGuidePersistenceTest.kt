package com.sitecam.app.feature.permissions

import android.content.Context
import androidx.datastore.preferences.core.*
import com.sitecam.app.core.media.PhotoQualityProfile
import com.sitecam.app.core.preferences.AppSettingsDataStore
import com.sitecam.app.feature.onboarding.OnboardingPreferences
import io.mockk.mockk
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class PermissionGuidePersistenceTest {
    @get:Rule val temporary = TemporaryFolder()
    @Test fun upgradeResetsOnlyTheOldGuideAndQualityOnce() = runBlocking {
        val context = mockk<Context>()
        for (old in listOf("SMALL", "STANDARD", "CLEAR", "ORIGINAL")) {
            val file = File(temporary.newFolder(), "upgrade.preferences_pb")
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            try {
                val store = PreferenceDataStoreFactory.create(scope = scope, produceFile = { file })
                store.edit {
                    it[stringPreferencesKey("photo_profile")] = old
                    it[booleanPreferencesKey("has_dismissed_feature_guide")] = true
                    it[booleanPreferencesKey("has_handled_permission_guide")] = true
                }
                val guide = OnboardingPreferences(context, store)
                val settings = AppSettingsDataStore(context, store)
                assertTrue(guide.shouldShow.first())
                assertTrue(guide.state.first().hasHandledPermissionGuide)
                assertEquals(PhotoQualityProfile.SMART, settings.photoQualityProfile.first())
                guide.markGuideDismissed()
                settings.setPhotoQualityProfile(PhotoQualityProfile.valueOf(old))
                assertFalse(OnboardingPreferences(context, store).shouldShow.first())
                assertEquals(old, AppSettingsDataStore(context, store).photoQualityProfile.first().name)
            } finally {
                scope.coroutineContext[Job]!!.cancelAndJoin()
            }
        }
    }

    @Test fun permissionCompletionPersistsIndependentlyOfFeatureTutorialMarker() = runBlocking {
        val file = File(temporary.newFolder(), "guide.preferences_pb")
        val context = mockk<Context>() // Injected store means Android context is never accessed.
        var storeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val store = PreferenceDataStoreFactory.create(scope = storeScope, produceFile = { file })
            val preferences = OnboardingPreferences(context, store)
            assertFalse(preferences.state.first().hasDismissedGuide)
            assertFalse(preferences.state.first().hasHandledPermissionGuide)
            preferences.markGuideDismissed()
            assertFalse("Finishing tutorial must not skip the permission guide", preferences.state.first().hasHandledPermissionGuide)
            preferences.markPermissionsRequested(CapturePermissions().permissionsToRequest())
            preferences.markPermissionGuideHandled()
            storeScope.coroutineContext[Job]!!.cancelAndJoin()
            storeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            val reopened = OnboardingPreferences(context, PreferenceDataStoreFactory.create(scope = storeScope, produceFile = { file }))
            val persisted = reopened.state.first()
            assertTrue(persisted.hasDismissedGuide)
            assertTrue(persisted.hasHandledPermissionGuide)
            assertEquals(CapturePermissions().permissionsToRequest().toSet(), persisted.requestedPermissions)
            assertEquals(StartupGate.APP, resolveStartupGate(persisted, CapturePermissions()))
            reopened.markGuideDismissed() // Replaying the tutorial cannot reset handled permissions.
            assertTrue(reopened.state.first().hasHandledPermissionGuide)
        } finally { storeScope.coroutineContext[Job]!!.cancelAndJoin() }
    }
}
