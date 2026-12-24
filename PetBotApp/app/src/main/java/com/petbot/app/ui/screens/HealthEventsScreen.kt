package com.petbot.app.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.petbot.app.ai.DeepSeekVisionService
import com.petbot.app.data.model.HealthRiskLevel
import com.petbot.app.data.repository.PetEventStore
import com.petbot.app.ui.components.AiDiagnoseDialog
import com.petbot.app.ui.components.EventCard
import com.petbot.app.ui.theme.CoralPrimary
import com.petbot.app.ui.theme.TextPrimary
import com.petbot.app.ui.theme.TextSecondary
import kotlinx.coroutines.launch

/**
 * 界面二：宠物健康动态条列卡片页面
 * - 实时监听 PetEventStore，DeepSeek 诊断完成后自动在顶部新增卡片
 * - 右下角提供「拍照 AI 诊断」悬浮按钮，随时可发起真实图片诊断
 */
@Composable
fun HealthEventsScreen(
    visionService: DeepSeekVisionService,
    onEventClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedFilter by remember { mutableStateOf<HealthRiskLevel?>(null) }
    val allEvents by PetEventStore.events.collectAsState()
    val filteredEvents = remember(selectedFilter, allEvents) {
        if (selectedFilter == null) allEvents
        else allEvents.filter { it.report.riskLevel == selectedFilter }
    }

    var showAiDialog by remember { mutableStateOf(false) }
    var extraNote by remember { mutableStateOf("") }
    var isAnalyzing by remember { mutableStateOf(false) }
    var analyzeError by remember { mutableStateOf<String?>(null) }

    val pickImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        isAnalyzing = true
        analyzeError = null
        scope.launch {
            val result = visionService.diagnoseFromUri(uri, extraNote = extraNote)
            isAnalyzing = false
            result.onSuccess { event ->
                PetEventStore.addEvent(event)
                extraNote = ""
                showAiDialog = false
                Toast.makeText(context, "DeepSeek 诊断完成", Toast.LENGTH_SHORT).show()
                onEventClick(event.id)
            }.onFailure { err ->
                analyzeError = err.message ?: "诊断失败，请检查网络或 API 密钥"
            }
        }
    }

    val takePhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap ->
        if (bitmap == null) return@rememberLauncherForActivityResult
        isAnalyzing = true
        analyzeError = null
        scope.launch {
            val result = visionService.diagnoseFromBitmap(bitmap, extraNote = extraNote)
            isAnalyzing = false
            result.onSuccess { event ->
                PetEventStore.addEvent(event)
                extraNote = ""
                showAiDialog = false
                Toast.makeText(context, "DeepSeek 诊断完成", Toast.LENGTH_SHORT).show()
                onEventClick(event.id)
            }.onFailure { err ->
                analyzeError = err.message ?: "诊断失败，请检查网络或 API 密钥"
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 14.dp)
        ) {
            // 顶部标题
            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                Text(
                    text = "健康动态",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "按时间条列记录宠物异常与巡检结果 · 点击查看 AI 诊断",
                    fontSize = 12.sp,
                    color = TextSecondary
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 状态筛选标签
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    FilterChip(
                        selected = selectedFilter == null,
                        onClick = { selectedFilter = null },
                        label = { Text("全部 (${allEvents.size})") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CoralPrimary,
                            selectedLabelColor = Color.White
                        )
                    )
                }
                items(HealthRiskLevel.entries) { level ->
                    val count = allEvents.count { it.report.riskLevel == level }
                    FilterChip(
                        selected = selectedFilter == level,
                        onClick = { selectedFilter = if (selectedFilter == level) null else level },
                        label = { Text("${level.label} ($count)") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CoralPrimary,
                            selectedLabelColor = Color.White
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // 条列式卡片列表
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(filteredEvents, key = { it.id }) { event ->
                    EventCard(
                        event = event,
                        onClick = { onEventClick(event.id) }
                    )
                }
                item {
                    Spacer(modifier = Modifier.height(76.dp))
                }
            }
        }

        ExtendedFloatingActionButton(
            onClick = {
                analyzeError = null
                showAiDialog = true
            },
            containerColor = CoralPrimary,
            contentColor = Color.White,
            icon = { Icon(Icons.Rounded.AutoAwesome, contentDescription = null) },
            text = { Text("拍照 AI 诊断") },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
        )
    }

    if (showAiDialog) {
        AiDiagnoseDialog(
            extraNote = extraNote,
            onExtraNoteChange = { extraNote = it },
            isLoading = isAnalyzing,
            errorMessage = analyzeError,
            showRaspberryPiOption = false,
            onPickFromGallery = { pickImageLauncher.launch("image/*") },
            onTakePhoto = { takePhotoLauncher.launch(null) },
            onCaptureFromPi = {},
            onDismiss = { showAiDialog = false }
        )
    }
}
