package com.sitecam.app.feature.watermark

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.sitecam.app.core.database.entity.WatermarkFieldEntity
import com.sitecam.app.core.database.entity.WatermarkTemplateEntity
import com.sitecam.app.core.di.AppContainer
import com.sitecam.app.core.watermark.model.WatermarkData
import com.sitecam.app.core.watermark.model.builtInWatermarkFieldsForTemplate
import com.sitecam.app.core.watermark.model.resolveWatermarkFields
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class WatermarkEditorUiState(
    val template: WatermarkTemplateEntity? = null,
    val fields: List<WatermarkFieldEntity> = emptyList(),
    val previewData: WatermarkData = WatermarkData(),
    val addressParts: Int = 15
)

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class WatermarkEditorViewModel(
    private val appContainer: AppContainer,
    private val templateId: Long
) : ViewModel() {

    private val _template = MutableStateFlow<WatermarkTemplateEntity?>(null)
    val template: StateFlow<WatermarkTemplateEntity?> = _template.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    init {
        viewModelScope.launch {
            // A failed watermark write is otherwise only visible in logcat.
            appContainer.watermarkTemplateMutations.saveError.collect { error ->
                if (error != null) _messages.tryEmit("水印设置保存失败，请重试")
            }
        }
    }

    val uiState: StateFlow<WatermarkEditorUiState> = combine(
        _template,
        _template.flatMapLatest { template ->
            template?.let { appContainer.database.watermarkDao().getFieldsForTemplate(it.id) }
                ?: flowOf(emptyList())
        },
        _template.flatMapLatest { appContainer.settingsDataStore.addressParts(it?.id ?: templateId) },
        _template.flatMapLatest { appContainer.settingsDataStore.presentation(it?.id ?: templateId) }
    ) { template, fields, addressParts, presentation ->
        val resolvedFields = resolveWatermarkFields(fields)

        val previewData = WatermarkData(
            styleTitles = presentation.titles, timeMask = presentation.timeMask,
            projectName = "长春配电改造工程",
            categoryName = "电力工程",
            addressText = com.sitecam.app.core.location.AddressParts("吉林省", "长春市", "朝阳区", "施工现场").select(addressParts),
            latitude = 43.886842,
            longitude = 125.324501,
            userName = resolvedFields.userName,
            enabledSystemFields = resolvedFields.enabledSystemFields,
            systemValueOverrides = resolvedFields.systemValueOverrides,
            customFields = resolvedFields.customFields,
            fieldLabels = resolvedFields.fieldLabels,
            fieldOrder = resolvedFields.fieldOrder,
            styleType = template?.styleType ?: "CLASSIC",
            fontSizeScale = template?.fontSizeScale ?: 1.0f,
            fontId = template?.fontId.orEmpty(),
            textColor = template?.textColor,
            widthRatio = template?.widthRatio ?: 0.6f,
            opacity = template?.opacity ?: 0.85f,
            marginDp = template?.marginDp ?: 16,
            position = template?.position ?: "BOTTOM_LEFT"
        )

        WatermarkEditorUiState(
            template = template,
            fields = fields,
            previewData = previewData,
            addressParts = addressParts
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = WatermarkEditorUiState()
    )

    init {
        loadTemplate()
    }

    fun toggleTimePart(bit: Int) {
        val id = _template.value?.id ?: return
        viewModelScope.launch { appContainer.settingsDataStore.toggleTimePart(id, bit) }
    }

    fun updatePresentation(style: String?, title: String?) {
        val id = _template.value?.id ?: return
        viewModelScope.launch { appContainer.settingsDataStore.updatePresentation(id, style, title) }
    }

    fun toggleAddressPart(index: Int) {
        val id = uiState.value.template?.id ?: return
        viewModelScope.launch { appContainer.settingsDataStore.toggleAddressPart(id, index) }
    }

    private fun loadTemplate() {
        viewModelScope.launch {
            val t = appContainer.database.watermarkDao().getTemplateById(templateId)
                ?: appContainer.database.watermarkDao().getDefaultTemplate()
            t?.let {
                appContainer.database.watermarkDao().ensureBuiltInFields(
                    it.id,
                    builtInWatermarkFieldsForTemplate(it.id)
                )
                appContainer.database.watermarkDao().observeTemplate(it.id).collect { latest ->
                    _template.value = latest
                }
            }
        }
    }

    fun updateStyleType(styleType: String) {
        val id = _template.value?.id ?: return
        appContainer.watermarkTemplateMutations.style(id, styleType)
    }

    fun updateFontSizeScale(scale: Float) {
        val id = _template.value?.id ?: return
        appContainer.watermarkTemplateMutations.fontSize(id, scale)
    }

    fun updateFont(fontId: String) {
        val id = _template.value?.id ?: return
        appContainer.watermarkTemplateMutations.font(id, fontId)
    }

    fun updateTextColor(color: String?) {
        val id = _template.value?.id ?: return
        appContainer.watermarkTemplateMutations.textColor(id, color)
    }

    fun updateWidthRatio(ratio: Float) {
        val id = _template.value?.id ?: return
        appContainer.watermarkTemplateMutations.width(id, ratio)
    }

    fun updateOpacity(opacity: Float) {
        val id = _template.value?.id ?: return
        appContainer.watermarkTemplateMutations.opacity(id, opacity)
    }

    fun updatePosition(position: String) {
        val id = _template.value?.id ?: return
        appContainer.watermarkTemplateMutations.position(id, position)
    }

    fun toggleField(field: WatermarkFieldEntity) {
        appContainer.watermarkTemplateMutations.fieldEnabled(field.id, !field.isEnabled)
    }

    fun addCustomField(label: String, value: String) {
        if (label.isBlank()) return
        val currentTemplateId = _template.value?.id ?: return
        val newField = WatermarkFieldEntity(
            templateId = currentTemplateId,
            fieldKey = "CUSTOM_${System.currentTimeMillis()}",
            label = label.trim(),
            defaultValue = value.trim(),
            displayOrder = 0,
            isEnabled = true
        )
        appContainer.watermarkTemplateMutations.addField(newField)
    }

    fun updateFieldValue(field: WatermarkFieldEntity, value: String) {
        appContainer.watermarkTemplateMutations.fieldValue(field.id, value)
    }

    fun updateField(field: WatermarkFieldEntity, newLabel: String) {
        appContainer.watermarkTemplateMutations.fieldLabel(field.id, newLabel.trim())
    }

    fun restoreFieldPresentation() {
        val id = _template.value?.id ?: return
        appContainer.watermarkTemplateMutations.restoreFieldPresentation(id)
    }

    fun deleteField(field: WatermarkFieldEntity) {
        appContainer.watermarkTemplateMutations.deleteField(field)
    }

    fun moveFieldUp(index: Int) {
        val fields = uiState.value.fields
        if (index <= 0 || index >= fields.size) return
        val current = fields[index]
        appContainer.watermarkTemplateMutations.moveField(current.templateId, current.id, -1)
    }

    fun moveFieldDown(index: Int) {
        val fields = uiState.value.fields
        if (index < 0 || index >= fields.size - 1) return
        val current = fields[index]
        appContainer.watermarkTemplateMutations.moveField(current.templateId, current.id, 1)
    }

    companion object {
        fun provideFactory(appContainer: AppContainer, templateId: Long): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return WatermarkEditorViewModel(appContainer, templateId) as T
                }
            }
    }
}
