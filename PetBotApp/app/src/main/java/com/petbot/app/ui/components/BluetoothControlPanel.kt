package com.petbot.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.petbot.app.bluetooth.BluetoothConnectionState
import com.petbot.app.data.model.RobotCommand
import com.petbot.app.ui.theme.CardSurface
import com.petbot.app.ui.theme.CoralPrimary
import com.petbot.app.ui.theme.CoralPrimaryLight
import com.petbot.app.ui.theme.DividerLight
import com.petbot.app.ui.theme.MintSecondary
import com.petbot.app.ui.theme.MintSecondaryLight
import com.petbot.app.ui.theme.TextPrimary
import com.petbot.app.ui.theme.TextSecondary

/**
 * 摄像头下方的核心控制面板：
 * - 顶部：蓝牙连接状态条与设备选择入口
 * - 左侧：圆形蓝牙方向遥控盘（前进 / 后退 / 左转 / 右转 / 急停）
 * - 右侧：一键跟随开关卡片（开启/关闭宠物视觉自动跟随）
 */
@Composable
fun BluetoothControlPanel(
    connectionState: BluetoothConnectionState,
    isFollowing: Boolean,
    lastCommandLog: String,
    onBluetoothClick: () -> Unit,
    onSendCommand: (RobotCommand) -> Unit,
    onToggleFollow: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isConnected = connectionState is BluetoothConnectionState.Connected

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            // 蓝牙状态条
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "蓝牙遥控与巡航",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )

                Surface(
                    onClick = onBluetoothClick,
                    shape = RoundedCornerShape(50),
                    color = if (isConnected) MintSecondaryLight else Color(0xFFF3F4F6),
                    border = BorderStroke(
                        1.dp,
                        if (isConnected) MintSecondary.copy(alpha = 0.4f) else DividerLight
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (isConnected) Icons.Rounded.BluetoothConnected else Icons.Rounded.Bluetooth,
                            contentDescription = "蓝牙状态",
                            tint = if (isConnected) MintSecondary else TextSecondary,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        val statusText = when (connectionState) {
                            is BluetoothConnectionState.Connected -> connectionState.deviceName
                            is BluetoothConnectionState.Connecting -> "正在连接..."
                            is BluetoothConnectionState.Error -> "连接异常 · 重试"
                            BluetoothConnectionState.Disconnected -> "点击连接蓝牙"
                        }
                        Text(
                            text = statusText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (isConnected) MintSecondary else TextSecondary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // 主体双栏：左侧方向盘 + 右侧一键跟随
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 左侧：圆形方向遥控盘
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.weight(1.1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(164.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFF4F6F9)),
                        contentAlignment = Alignment.Center
                    ) {
                        // 上：前进
                        DirectionButton(
                            icon = Icons.Rounded.KeyboardArrowUp,
                            contentDescription = "前进",
                            enabled = !isFollowing,
                            onClick = { onSendCommand(RobotCommand.FORWARD) },
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 8.dp)
                        )
                        // 下：后退
                        DirectionButton(
                            icon = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "后退",
                            enabled = !isFollowing,
                            onClick = { onSendCommand(RobotCommand.BACKWARD) },
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 8.dp)
                        )
                        // 左：左转
                        DirectionButton(
                            icon = Icons.Rounded.KeyboardArrowLeft,
                            contentDescription = "左转",
                            enabled = !isFollowing,
                            onClick = { onSendCommand(RobotCommand.TURN_LEFT) },
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .padding(start = 8.dp)
                        )
                        // 右：右转
                        DirectionButton(
                            icon = Icons.Rounded.KeyboardArrowRight,
                            contentDescription = "右转",
                            enabled = !isFollowing,
                            onClick = { onSendCommand(RobotCommand.TURN_RIGHT) },
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .padding(end = 8.dp)
                        )
                        // 中心：急停
                        Surface(
                            onClick = { onSendCommand(RobotCommand.STOP) },
                            shape = CircleShape,
                            color = CardSurface,
                            shadowElevation = 2.dp,
                            border = BorderStroke(1.dp, DividerLight),
                            modifier = Modifier.size(50.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Stop,
                                    contentDescription = "停止",
                                    tint = CoralPrimary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = if (isFollowing) "跟随中已锁定手动方向" else "手动方向控制",
                        fontSize = 12.sp,
                        color = TextSecondary
                    )
                }

                Spacer(modifier = Modifier.width(14.dp))

                // 右侧：一键跟随按钮卡片
                Column(
                    modifier = Modifier.weight(0.95f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Surface(
                        onClick = onToggleFollow,
                        shape = RoundedCornerShape(20.dp),
                        color = if (isFollowing) CoralPrimary else CoralPrimaryLight,
                        border = if (isFollowing) null else BorderStroke(1.dp, CoralPrimary.copy(alpha = 0.35f)),
                        shadowElevation = if (isFollowing) 4.dp else 0.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(164.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = if (isFollowing) Color.White.copy(alpha = 0.22f) else Color.White,
                                modifier = Modifier.size(54.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.MyLocation,
                                        contentDescription = "一键跟随",
                                        tint = if (isFollowing) Color.White else CoralPrimary,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = if (isFollowing) "跟随中" else "一键跟随",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isFollowing) Color.White else CoralPrimary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (isFollowing) "点击停止自动追踪" else "视觉锁定宠物移动",
                                fontSize = 11.sp,
                                color = if (isFollowing) Color.White.copy(alpha = 0.88f) else TextSecondary
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = if (isFollowing) "状态：自动巡航" else "状态：待机",
                        fontSize = 12.sp,
                        color = if (isFollowing) CoralPrimary else TextSecondary,
                        fontWeight = if (isFollowing) FontWeight.SemiBold else FontWeight.Normal
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 底部实时指令日志回显（方便联调树莓派蓝牙串口）
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color(0xFFF7F8FA),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "指令回显：$lastCommandLog",
                    fontSize = 11.sp,
                    color = TextSecondary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                )
            }
        }
    }
}

@Composable
private fun DirectionButton(
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = if (enabled) CardSurface else Color(0xFFEAECEF),
        shadowElevation = if (enabled) 1.dp else 0.dp,
        modifier = modifier.size(44.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (enabled) TextPrimary else TextSecondary.copy(alpha = 0.4f),
                modifier = Modifier.size(26.dp)
            )
        }
    }
}
