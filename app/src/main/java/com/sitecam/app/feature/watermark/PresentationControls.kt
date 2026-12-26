package com.sitecam.app.feature.watermark

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.sitecam.app.core.watermark.model.WatermarkData
import com.sitecam.app.core.watermark.model.WatermarkStyleCatalog

@Composable
fun PresentationControls(data: WatermarkData, templateId: Long? = null, onChange: (String?, String?) -> Unit) {
    val default = WatermarkStyleCatalog.defaultTitles[data.styleType]
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (default != null) {
            var draft by remember(templateId, data.styleType) { mutableStateOf(data.styleTitles[data.styleType] ?: default) }
            var pending by remember(templateId, data.styleType) { mutableStateOf<String?>(null) }
            val saved = data.styleTitles[data.styleType] ?: default
            LaunchedEffect(templateId, data.styleType, saved, pending) {
                if (pending == null || pending == saved) { draft = saved; pending = null }
            }
            OutlinedTextField(draft,
                { draft = it; pending = it; onChange(data.styleType, it) }, label = { Text("模板标题（留空隐藏）") },
                modifier = Modifier.fillMaxWidth(), minLines = 1, maxLines = 4)
            TextButton(onClick = { draft = default; pending = default; onChange(data.styleType, null) }) { Text("恢复默认标题") }
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun CaptureTimeChoices(timeMask: Int, onChange: (Int) -> Unit) {
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf("年份", "月日", "时分", "秒").forEachIndexed { index, label ->
            val bit = 1 shl index
            FilterChip(selected = timeMask and bit != 0, onClick = { onChange(bit) }, label = { Text(label) },
                shape = androidx.compose.foundation.shape.RoundedCornerShape(50),
                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = com.sitecam.app.ui.theme.EngineeringYellow,
                    selectedLabelColor = androidx.compose.ui.graphics.Color(0xFF231A00)))
        }
    }
}
