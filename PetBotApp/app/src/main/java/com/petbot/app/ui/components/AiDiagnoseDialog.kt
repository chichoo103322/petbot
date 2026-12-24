package com.petbot.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.petbot.app.BuildConfig
import com.petbot.app.ui.theme.CoralPrimary
import com.petbot.app.ui.theme.StatusAlert
import com.petbot.app.ui.theme.TextPrimary
import com.petbot.app.ui.theme.TextSecondary

/**
 * 发起 DeepSeek 真实拍照/选图宠物健康诊断的弹窗
 */
@Composable
fun AiDiagnoseDialog(
    extraNote: String,
    onExtraNoteChange: (String) -> Unit,
    isLoading: Boolean,
    errorMessage: String?,
    showRaspberryPiOption: Boolean,
    onPickFromGallery: () -> Unit,
    onTakePhoto: () -> Unit,
    onCaptureFromPi: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (!isLoading) onDismiss() },
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = CoralPrimary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("AI 宠物健康拍照诊断", fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "已接入 DeepSeek 视觉大模型（${BuildConfig.DEEPSEEK_MODEL}），上传宠物照片后将自动生成结构化健康诊断报告并加入「健康动态」列表。",
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    color = TextSecondary
                )

                OutlinedTextField(
                    value = extraNote,
                    onValueChange = onExtraNoteChange,
                    enabled = !isLoading,
                    label = { Text("补充症状说明（可选）") },
                    placeholder = { Text("例如：今天频繁挠右耳 / 刚才干呕了一次") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )

                if (isLoading) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.5.dp,
                            color = CoralPrimary
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "DeepSeek 正在分析宠物画面...",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = TextPrimary
                        )
                    }
                } else {
                    Button(
                        onClick = onTakePhoto,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CameraAlt,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("手机拍照立即诊断")
                    }

                    OutlinedButton(
                        onClick = onPickFromGallery,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PhotoLibrary,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("从相册选择宠物照片")
                    }

                    if (showRaspberryPiOption) {
                        OutlinedButton(
                            onClick = onCaptureFromPi,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Videocam,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("抓取树莓派当前画面诊断")
                        }
                    }
                }

                if (!errorMessage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = errorMessage,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        color = StatusAlert
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !isLoading,
                onClick = onDismiss
            ) {
                Text("关闭")
            }
        }
    )
}
