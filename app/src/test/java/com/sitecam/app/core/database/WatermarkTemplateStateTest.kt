package com.sitecam.app.core.database

import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.room.withTransaction
import com.sitecam.app.core.database.dao.WatermarkDao
import com.sitecam.app.core.database.entity.WatermarkFieldEntity
import com.sitecam.app.core.database.entity.WatermarkTemplateEntity
import com.sitecam.app.core.database.repository.WatermarkTemplateMutations
import com.sitecam.app.core.di.AppContainer
import com.sitecam.app.core.watermark.model.WatermarkStyleCatalog
import com.sitecam.app.feature.watermark.WatermarkEditorViewModel
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@OptIn(ExperimentalCoroutinesApi::class)
class WatermarkTemplateStateTest {
    @Test fun inFlightFontCannotRevertStyleAndRapidRequestsKeepLastInput(): Unit = runBlocking {
        val database = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
        val writerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val dao = database.watermarkDao()
            val id = dao.insertTemplate(WatermarkTemplateEntity(name = "当前模板"))
            // Occupy Room's transaction executor so the first font write really is
            // in flight when the other entry submits its style and opacity edits.
            val entered = CompletableDeferred<Unit>()
            val release = CompletableDeferred<Unit>()
            val transaction = launch(Dispatchers.IO) {
                database.withTransaction {
                    entered.complete(Unit)
                    release.await()
                }
            }
            entered.await()
            val changes = WatermarkTemplateMutations(dao, writerScope)
            changes.fontSize(id, 1.7f)
            changes.style(id, "INFO_BOARD")
            changes.opacity(id, .42f)
            repeat(100) {
                changes.fontSize(id, 1f + it / 100f)
                changes.style(id, WatermarkStyleCatalog.styles[it % WatermarkStyleCatalog.styles.size].id)
            }
            changes.fontSize(id, 2f)
            changes.style(id, "MINIMAL")
            changes.position(id, "TOP_RIGHT")
            release.complete(Unit)
            transaction.join()
            val saved = withTimeout(15_000) { dao.observeTemplate(id).first { it?.position == "TOP_RIGHT" } }!!
            assertEquals(2f, saved.fontSizeScale)
            assertEquals("MINIMAL", saved.styleType)
            assertEquals(.42f, saved.opacity)
        } finally {
            writerScope.cancel()
            database.close()
        }
    }

    @Test fun failedWriteExposesErrorAndDoesNotStopLaterEdits(): Unit = runBlocking {
        val database = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
        val writerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val dao = database.watermarkDao()
            val id = dao.insertTemplate(WatermarkTemplateEntity(name = "当前模板"))
            val failingDao = object : WatermarkDao by dao {
                override suspend fun updateTemplateFontSize(id: Long, scale: Float) {
                    throw IllegalStateException("Injected write failure")
                }
            }
            val changes = WatermarkTemplateMutations(failingDao, writerScope)
            changes.fontSize(id, 2f)
            withTimeout(10_000) { changes.saveError.first { it != null } }
            assertEquals(1f, dao.getTemplateById(id)!!.fontSizeScale)
            changes.style(id, "MINIMAL")
            withTimeout(10_000) { dao.observeTemplate(id).first { it?.styleType == "MINIMAL" } }
            withTimeout(10_000) { changes.saveError.first { it == null } }
        } finally {
            writerScope.cancel()
            database.close()
        }
    }

    @Test fun everyStylePreservesFieldsSettingsOldRowsAndSurvivesDatabaseReopen(): Unit = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val name = "watermark-style-state-test.db"
        context.deleteDatabase(name)
        fun open() = Room.databaseBuilder(context, AppDatabase::class.java, name).allowMainThreadQueries().build()
        var database = open()
        try {
            val dao = database.watermarkDao()
            val id = dao.insertTemplate(WatermarkTemplateEntity(name = "旧模板", styleType = "INFO_BOARD",
                fontSizeScale = 2f, opacity = .36f, marginDp = 29, position = "TOP_RIGHT", isDefault = true))
            dao.insertTemplate(WatermarkTemplateEntity(name = "旧极简", styleType = "MINIMAL"))
            val legacyId = dao.insertTemplate(WatermarkTemplateEntity(name = "旧现场拍照", styleType = "SITE_PHOTO"))
            val legacy = dao.getTemplateById(legacyId)!!
            assertEquals("MINIMAL", WatermarkStyleCatalog.resolve(legacy.styleType).id)
            dao.insertField(WatermarkFieldEntity(templateId = id, fieldKey = "CUSTOM_test", label = "自定义",
                defaultValue = "保留当前输入和开关", isEnabled = false, displayOrder = 8))
            val original = dao.getTemplateById(id)!!
            val fields = dao.getFieldsForTemplateSync(id)
            for (style in WatermarkStyleCatalog.styles) {
                dao.changeTemplateStyle(id, style.id)
                assertEquals(original.copy(styleType = style.id), dao.getTemplateById(id))
                assertEquals(fields, dao.getFieldsForTemplateSync(id))
                assertEquals(3, dao.getTemplateCount())
                assertEquals(legacy, dao.getTemplateById(legacyId))
            }
            dao.changeTemplateStyle(id, "UNKNOWN")
            assertEquals(WatermarkStyleCatalog.styles.last().id, dao.getTemplateById(id)!!.styleType)
            val final = dao.getTemplateById(id)
            database.close()
            database = open()
            assertEquals(final, database.watermarkDao().getTemplateById(id))
            assertEquals(fields, database.watermarkDao().getFieldsForTemplateSync(id))
            assertEquals(3, database.watermarkDao().getTemplateCount())
            assertEquals(legacy, database.watermarkDao().getTemplateById(legacyId))
            assertEquals("SITE_PHOTO", database.watermarkDao().getTemplateById(legacyId)!!.styleType)
        } finally {
            database.close()
            context.deleteDatabase(name)
        }
    }

    @Test fun editorPreviewRetainsEnteredSystemValuesAndCustomContentAcrossAllStyles(): Unit = runBlocking {
        Dispatchers.setMain(Dispatchers.Unconfined)
        val database = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
        val writerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        var editor: WatermarkEditorViewModel? = null
        try {
            val dao = database.watermarkDao()
            val id = dao.insertTemplate(WatermarkTemplateEntity(name = "当前模板", isDefault = true))
            val values = mapOf(
                "PROJECT_NAME" to "已填写工程名称",
                "PROJECT_CATEGORY" to "已填写工程类型",
                "DATE_TIME" to "已填写拍摄时间",
                "ADDRESS" to "已填写长地址：第三区配电室设备安装位置",
                "GPS" to "已填写坐标",
                "USER_NAME" to "已填写拍摄人"
            )
            values.entries.forEachIndexed { order, (key, value) ->
                dao.insertField(WatermarkFieldEntity(templateId = id, fieldKey = key, label = key,
                    defaultValue = value, isEnabled = true, displayOrder = order))
            }
            dao.insertField(WatermarkFieldEntity(templateId = id, fieldKey = "CUSTOM_note", label = "备注",
                defaultValue = "已填写自定义内容", isEnabled = true, displayOrder = 6))
            val changes = WatermarkTemplateMutations(dao, writerScope)
            val container = mockk<AppContainer>()
            val addressSettings = mockk<com.sitecam.app.core.preferences.AppSettingsDataStore>()
            every { addressSettings.presentation(any()) } returns MutableStateFlow(com.sitecam.app.core.watermark.model.WatermarkPresentation())
            every { addressSettings.addressParts(any()) } returns MutableStateFlow(15)
            every { container.settingsDataStore } returns addressSettings
            every { container.database } returns database
            every { container.watermarkTemplateMutations } returns changes
            val model = WatermarkEditorViewModel(container, id).also { editor = it }
            withTimeout(10_000) { model.template.first { it != null } }
            for (style in WatermarkStyleCatalog.styles) {
                model.updateStyleType(style.id)
                val preview = withTimeout(10_000) {
                    model.uiState.first {
                        it.previewData.styleType == style.id && it.previewData.customFields.size == 1
                    }
                }.previewData
                values.forEach { (key, value) -> assertEquals(value, preview.builtInValue(key)) }
                assertEquals(values.keys + "WEATHER", preview.enabledSystemFields)
                assertEquals("已填写自定义内容", preview.customFields.single().value)
            }
        } finally {
            editor?.viewModelScope?.cancel()
            writerScope.cancel()
            database.close()
            Dispatchers.resetMain()
        }
    }

    @Test fun editorObservesQuickEntryChangesAndAcceptedWritesSurviveEditorExit(): Unit = runBlocking {
        Dispatchers.setMain(Dispatchers.Unconfined)
        val database = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
        val writerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val models = mutableListOf<WatermarkEditorViewModel>()
        try {
            val dao = database.watermarkDao()
            val id = dao.insertTemplate(WatermarkTemplateEntity(name = "当前模板", isDefault = true))
            val changes = WatermarkTemplateMutations(dao, writerScope)
            val container = mockk<AppContainer>()
            val addressSettings = mockk<com.sitecam.app.core.preferences.AppSettingsDataStore>()
            every { addressSettings.presentation(any()) } returns MutableStateFlow(com.sitecam.app.core.watermark.model.WatermarkPresentation())
            every { addressSettings.addressParts(any()) } returns MutableStateFlow(15)
            every { container.settingsDataStore } returns addressSettings
            every { container.database } returns database
            every { container.watermarkTemplateMutations } returns changes
            val editor = WatermarkEditorViewModel(container, id).also(models::add)
            withTimeout(10_000) { editor.template.first { it != null } }
            // Quick camera entry uses the same application-owned mutation object.
            changes.style(id, "INFO_BOARD")
            withTimeout(10_000) { editor.template.first { it?.styleType == "INFO_BOARD" } }
            editor.updateFontSizeScale(1.8f)
            editor.updateOpacity(.55f)
            editor.addCustomField("工程名字", "天天快乐")
            editor.updateStyleType("MINIMAL")
            editor.viewModelScope.cancel()
            withTimeout(10_000) { dao.observeTemplate(id).first { it?.styleType == "MINIMAL" } }
            val reopened = WatermarkEditorViewModel(container, id).also(models::add)
            val saved = withTimeout(10_000) { reopened.template.first { it != null } }!!
            assertEquals("MINIMAL", saved.styleType)
            assertEquals(1.8f, saved.fontSizeScale)
            assertEquals(.55f, saved.opacity)
            val field = withTimeout(10_000) { reopened.uiState.first { state ->
                state.previewData.customFields.any { it.label == "工程名字" }
            } }.previewData.customFields.single { it.label == "工程名字" }
            assertEquals("天天快乐", field.value)
            assertEquals("天天快乐", dao.getFieldsForTemplateSync(id).single { it.fieldKey == field.key }.defaultValue)
            // Camera's Room observer sees an editor-originated style selection.
            assertEquals(saved, dao.observeTemplate(id).first())
        } finally {
            models.forEach { it.viewModelScope.cancel() }
            writerScope.cancel()
            database.close()
            Dispatchers.resetMain()
        }
    }
    @Test fun restoreDefaultsChangesOnlyLabelsAndOrderInTheCurrentTemplate(): Unit = runBlocking {
        Dispatchers.setMain(Dispatchers.Unconfined)
        val database = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
        var editor: WatermarkEditorViewModel? = null
        val writerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val dao = database.watermarkDao()
            val template = WatermarkTemplateEntity(name = "当前模板", styleType = "ENGINEERING_BLUE", fontSizeScale = 1.8f,
                opacity = .4f, position = "TOP_RIGHT")
            val id = dao.insertTemplate(template)
            val defaults = com.sitecam.app.core.watermark.model.builtInWatermarkFieldsForTemplate(id)
            dao.insertFields(defaults.mapIndexed { index, field ->
                field.copy(label = "修改标签$index", defaultValue = "保留内容$index", displayOrder = 10 - index, isEnabled = index % 2 == 0)
            } + listOf(
                WatermarkFieldEntity(templateId = id, fieldKey = "CUSTOM_SECOND", label = "自定义二", defaultValue = "第二项", displayOrder = 12, isEnabled = false),
                WatermarkFieldEntity(templateId = id, fieldKey = "CUSTOM_FIRST", label = "自定义一", defaultValue = "第一项", displayOrder = 0)
            ))
            val otherId = dao.insertTemplate(WatermarkTemplateEntity(name = "其他模板"))
            dao.insertField(WatermarkFieldEntity(templateId = otherId, fieldKey = "PROJECT_NAME", label = "其他标签", defaultValue = "其他内容", displayOrder = 9))
            val original = dao.getFieldsForTemplateSync(id).associateBy { it.fieldKey }
            val other = dao.getFieldsForTemplateSync(otherId)
            val container = mockk<AppContainer>()
            val addressSettings = mockk<com.sitecam.app.core.preferences.AppSettingsDataStore>()
            every { addressSettings.presentation(any()) } returns MutableStateFlow(com.sitecam.app.core.watermark.model.WatermarkPresentation())
            every { addressSettings.addressParts(any()) } returns MutableStateFlow(15)
            every { container.settingsDataStore } returns addressSettings
            every { container.database } returns database
            every { container.watermarkTemplateMutations } returns WatermarkTemplateMutations(dao, writerScope)
            val model = WatermarkEditorViewModel(container, id).also { editor = it }
            withTimeout(10000) { model.template.first { it != null } }
            model.restoreFieldPresentation()
            val restored = withTimeout(10000) {
                dao.getFieldsForTemplate(id).first { it.first().label == "工程名称" }
            }
            assertEquals(defaults.map { it.fieldKey } + listOf("CUSTOM_FIRST", "CUSTOM_SECOND"), restored.map { it.fieldKey })
            // Seven built-in rows now include the opt-in elevation row; the
            // two custom rows remain after them in their original order.
            assertEquals((0 until restored.size).toList(), restored.map { it.displayOrder })
            restored.forEach { field ->
                val before = original.getValue(field.fieldKey)
                assertEquals(before.defaultValue, field.defaultValue)
                assertEquals(before.isEnabled, field.isEnabled)
                assertEquals(before.id, field.id)
                assertEquals(defaults.find { it.fieldKey == field.fieldKey }?.label ?: before.label, field.label)
            }
            assertEquals(template.copy(id = id), dao.getTemplateById(id))
            assertEquals(other, dao.getFieldsForTemplateSync(otherId))
            dao.restoreFieldPresentation(id)
            assertEquals(restored, dao.getFieldsForTemplateSync(id))
        } finally {
            editor?.viewModelScope?.coroutineContext?.job?.cancelAndJoin()
            writerScope.coroutineContext.job.cancelAndJoin()
            database.close()
            Dispatchers.resetMain()
        }
    }

    @Test fun delayedFieldWritesKeepNewValuesSwitchLabelAndOrderAfterEditorExit(): Unit = runBlocking {
        Dispatchers.setMain(Dispatchers.Unconfined)
        val database = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
        val writerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        var editor: WatermarkEditorViewModel? = null
        try {
            val dao = database.watermarkDao()
            val id = dao.insertTemplate(WatermarkTemplateEntity(name = "字段并发", isDefault = true))
            dao.insertFields(com.sitecam.app.core.watermark.model.builtInWatermarkFieldsForTemplate(id))
            val delayedDao = object : WatermarkDao by dao {
                override suspend fun updateFieldValue(id: Long, value: String) {
                    if (!entered.isCompleted) {
                        entered.complete(Unit)
                        release.await()
                    }
                    dao.updateFieldValue(id, value)
                }
            }
            val changes = WatermarkTemplateMutations(delayedDao, writerScope)
            val container = mockk<AppContainer>()
            val addressSettings = mockk<com.sitecam.app.core.preferences.AppSettingsDataStore>()
            every { addressSettings.presentation(any()) } returns MutableStateFlow(com.sitecam.app.core.watermark.model.WatermarkPresentation())
            every { addressSettings.addressParts(any()) } returns MutableStateFlow(15)
            every { container.settingsDataStore } returns addressSettings
            every { container.database } returns database
            every { container.watermarkTemplateMutations } returns changes
            val model = WatermarkEditorViewModel(container, id).also { editor = it }
            val stale = withTimeout(10_000) { model.uiState.first { it.fields.isNotEmpty() } }.fields.first()
            model.updateFieldValue(stale, "较早输入")
            withTimeout(10_000) { entered.await() }
            changes.fieldEnabled(stale.id, false) // The camera entry shares this FIFO.
            model.updateField(stale, "新标签")
            model.moveFieldDown(0)
            model.updateFieldValue(stale, "最后输入")
            model.viewModelScope.cancel()
            release.complete(Unit)
            val fields = withTimeout(10_000) {
                dao.getFieldsForTemplate(id).first { rows -> rows.any { it.id == stale.id && it.defaultValue == "最后输入" } }
            }
            val saved = fields.single { it.id == stale.id }
            assertEquals("新标签", saved.label)
            assertFalse(saved.isEnabled)
            assertEquals(stale.id, fields[1].id)
            assertEquals(stale.templateId, saved.templateId)
            assertEquals(stale.fieldKey, saved.fieldKey)
        } finally {
            release.complete(Unit)
            editor?.viewModelScope?.coroutineContext?.job?.cancelAndJoin()
            writerScope.coroutineContext.job.cancelAndJoin()
            database.close()
            Dispatchers.resetMain()
        }
    }

    @Test fun renameAndSwapDoNotOverwriteContentsChangedSinceTheEditorRead(): Unit = runBlocking {
        val database = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
        try {
            val dao = database.watermarkDao()
            val id = dao.insertTemplate(WatermarkTemplateEntity(name = "当前模板"))
            dao.insertFields(com.sitecam.app.core.watermark.model.builtInWatermarkFieldsForTemplate(id))
            val stale = dao.getFieldsForTemplateSync(id)
            dao.updateField(stale[0].copy(defaultValue = "刚刚填写的内容"))
            dao.updateFieldLabel(stale[0].id, "今日水印")
            dao.swapFieldOrder(stale[0], stale[1])
            val current = dao.getFieldsForTemplateSync(id)
            assertEquals("PROJECT_CATEGORY", current.first().fieldKey)
            assertEquals("今日水印", current[1].label)
            assertEquals("刚刚填写的内容", current[1].defaultValue)
        } finally { database.close() }
    }

    @Test fun legacyTemplateGetsOptInElevationAfterAddressWithoutResettingRows(): Unit = runBlocking {
        val database = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
        try {
            val dao = database.watermarkDao()
            val id = dao.insertTemplate(WatermarkTemplateEntity(name = "旧模板", isDefault = true))
            val legacy = com.sitecam.app.core.watermark.model.builtInWatermarkFieldsForTemplate(id)
                .filterNot { it.fieldKey in setOf("ELEVATION", "WEATHER") }
                .mapIndexed { index, field ->
                    field.copy(
                        label = "旧标签$index",
                        defaultValue = "旧内容$index",
                        displayOrder = index,
                        isEnabled = index % 2 == 0
                    )
                }
            val custom = WatermarkFieldEntity(
                templateId = id,
                fieldKey = "CUSTOM_legacy",
                label = "旧自定义",
                defaultValue = "保留自定义内容",
                isEnabled = false,
                displayOrder = legacy.size
            )
            dao.insertFields(legacy + custom)
            val before = dao.getFieldsForTemplateSync(id).associateBy { it.fieldKey }

            dao.ensureBuiltInFields(
                id,
                com.sitecam.app.core.watermark.model.builtInWatermarkFieldsForTemplate(id)
            )
            val migrated = dao.getFieldsForTemplateSync(id)

            assertEquals(
                listOf("PROJECT_NAME", "PROJECT_CATEGORY", "DATE_TIME", "ADDRESS", "ELEVATION", "GPS", "USER_NAME", "CUSTOM_legacy", "WEATHER"),
                migrated.map { it.fieldKey }
            )
            migrated.filter { it.fieldKey !in setOf("ELEVATION", "WEATHER") }.forEach { field ->
                val original = before.getValue(field.fieldKey)
                assertEquals(original.label, field.label)
                assertEquals(original.defaultValue, field.defaultValue)
                assertEquals(original.isEnabled, field.isEnabled)
            }
            assertEquals(false, migrated.first { it.fieldKey == "ELEVATION" }.isEnabled)
            assertEquals("", migrated.first { it.fieldKey == "WEATHER" }.defaultValue)
            assertEquals((0 until migrated.size).toList(), migrated.map { it.displayOrder })

            // Opening the same template again is idempotent and does not
            // reset the user's labels, values, switches, or custom row.
            dao.ensureBuiltInFields(
                id,
                com.sitecam.app.core.watermark.model.builtInWatermarkFieldsForTemplate(id)
            )
            assertEquals(migrated, dao.getFieldsForTemplateSync(id))
        } finally { database.close() }
    }

    @Test fun addressPartsStayWithTheirTemplateAndDoNotReplaceManualAddress(): Unit = runBlocking {
        Dispatchers.setMain(Dispatchers.Unconfined)
        val database = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
        val writerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val models = mutableListOf<WatermarkEditorViewModel>()
        try {
            val dao = database.watermarkDao()
            val firstId = dao.insertTemplate(WatermarkTemplateEntity(name = "模板一"))
            val secondId = dao.insertTemplate(WatermarkTemplateEntity(name = "模板二"))
            dao.insertFields(com.sitecam.app.core.watermark.model.builtInWatermarkFieldsForTemplate(firstId))
            val address = dao.getFieldsForTemplateSync(firstId).first { it.fieldKey == "ADDRESS" }
            dao.updateFieldValue(address.id, "手写完整地址")
            val values = mutableMapOf(firstId to MutableStateFlow(15), secondId to MutableStateFlow(15))
            val settings = mockk<com.sitecam.app.core.preferences.AppSettingsDataStore>()
            every { settings.presentation(any()) } returns MutableStateFlow(com.sitecam.app.core.watermark.model.WatermarkPresentation())
            every { settings.addressParts(any()) } answers { values.getOrPut(firstArg()) { MutableStateFlow(15) } }
            coEvery { settings.toggleAddressPart(any(), any()) } coAnswers {
                val value = values.getValue(firstArg())
                value.value = value.value xor (1 shl secondArg<Int>())
            }
            val container = mockk<AppContainer>()
            every { container.database } returns database
            every { container.settingsDataStore } returns settings
            every { container.watermarkTemplateMutations } returns WatermarkTemplateMutations(dao, writerScope)
            val first = WatermarkEditorViewModel(container, firstId).also(models::add)
            val second = WatermarkEditorViewModel(container, secondId).also(models::add)
            withTimeout(10_000) { first.uiState.first { it.template?.id == firstId && it.fields.isNotEmpty() } }
            withTimeout(10_000) { second.uiState.first { it.template?.id == secondId } }
            first.toggleAddressPart(0)
            val changed = withTimeout(10_000) { first.uiState.first { it.addressParts == 14 } }
            assertEquals("手写完整地址", changed.previewData.builtInValue("ADDRESS"))
            assertEquals(15, second.uiState.value.addressParts)
            val reopened = WatermarkEditorViewModel(container, firstId).also(models::add)
            assertEquals(14, withTimeout(10_000) { reopened.uiState.first { it.template?.id == firstId && it.addressParts == 14 } }.addressParts)
        } finally {
            models.forEach { it.viewModelScope.cancel() }
            writerScope.cancel()
            database.close()
            Dispatchers.resetMain()
        }
    }

}
