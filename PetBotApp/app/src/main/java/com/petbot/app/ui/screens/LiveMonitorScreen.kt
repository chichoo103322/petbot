package com.petbot.app.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.petbot.app.ai.DeepSeekVisionService
import com.petbot.app.bluetooth.BluetoothConnectionState
import com.petbot.app.bluetooth.RobotBluetoothManager
import com.petbot.app.data.model.RobotCommand
import com.petbot.app.data.repository.PetEventStore
import com.petbot.app.ui.components.AiDiagnoseDialog
import com.petbot.app.ui.components.BluetoothControlPanel
import com.petbot.app.ui.components.CameraViewport
import com.petbot.app.ui.components.EventCard
import com.petbot.app.ui.components.RobotRecognitionPanel
import com.petbot.app.ui.theme.CoralPrimary
import com.petbot.app.ui.theme.TextPrimary
import com.petbot.app.ui.theme.TextSecondary
import kotlinx.coroutines.launch

@Composable
fun LiveMonitorScreen(
    bluetoothManager: RobotBluetoothManager,
    visionService: DeepSeekVisionService,
    onOpenEventDetail: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val connectionState by bluetoothManager.connectionState.collectAsState()
    val lastCommandLog by bluetoothManager.lastCommandLog.collectAsState()
    val events by PetEventStore.events.collectAsState()

    var piIp by remember { mutableStateOf("192.168.1.100") }
    var piPort by remember { mutableStateOf("8080") }
    var piPath by remember { mutableStateOf("/video_feed") }
    var useLiveStream by remember { mutableStateOf(false) }
    var isFollowing by remember { mutableStateOf(false) }

    val streamUrl = remember(piIp, piPort, piPath) {
        val cleanPath = if (piPath.startsWith("/")) piPath else "/$piPath"
        "http" + "://$piIp:$piPort$cleanPath"
    }

    var showStreamDialog by remember { mutableStateOf(false) }
    var showBluetoothDialog by remember { mutableStateOf(false) }
    var pairedDevices by remember { mutableStateOf<List<BluetoothDevice>>(emptyList()) }

    // AI 拍照/选图诊断状态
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
                onOpenEventDetail(event.id)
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
                onOpenEventDetail(event.id)
            }.onFailure { err ->
                analyzeError = err.message ?: "诊断失败，请检查网络或 API 密钥"
            }
        }
    }

    val bluetoothPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val granted = results.values.all { it }
        if (granted) {
            pairedDevices = bluetoothManager.getPairedDevices()
            showBluetoothDialog = true
        } else {
            Toast.makeText(context, "未授予蓝牙权限，您仍可使用模拟连接测试界面", Toast.LENGTH_SHORT).show()
            pairedDevices = emptyList()
            showBluetoothDialog = true
        }
    }

    val latestAlert = events.firstOrNull()

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 顶部标题栏
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "实时看护",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
                Text(
                    text = "树莓派视觉监控 · 蓝牙底盘遥控 · DeepSeek 健康诊断",
                    fontSize = 12.sp,
                    color = TextSecondary
                )
            }
        }

        // 1. 树莓派摄像头实时显示框
        CameraViewport(
            streamUrl = streamUrl,
            useLiveStream = useLiveStream,
            isFollowing = isFollowing,
            onConfigureStream = { showStreamDialog = true },
            onSnapshotClick = {
                analyzeError = null
                showAiDialog = true
            },
            onAiDiagnoseClick = {
                analyzeError = null
                showAiDialog = true
            }
        )

        // 2. 摄像头下方：蓝牙遥控方向盘 + 旁边的一键跟随功能
        BluetoothControlPanel(
            connectionState = connectionState,
            isFollowing = isFollowing,
            lastCommandLog = lastCommandLog,
            onBluetoothClick = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    bluetoothPermissionLauncher.launch(
                        arrayOf(
                            Manifest.permission.BLUETOOTH_CONNECT,
                            Manifest.permission.BLUETOOTH_SCAN
                        )
                    )
                } else {
                    pairedDevices = bluetoothManager.getPairedDevices()
                    showBluetoothDialog = true
                }
            },
            onSendCommand = { cmd ->
                if (connectionState !is BluetoothConnectionState.Connected) {
                    Toast.makeText(context, "请先点击右上角「连接蓝牙」或开启模拟模式", Toast.LENGTH_SHORT).show()
                }
                scope.launch {
                    bluetoothManager.sendCommand(cmd)
                }
            },
            onToggleFollow = {
                val targetState = !isFollowing
                isFollowing = targetState
                scope.launch {
                    bluetoothManager.sendCommand(
                        if (targetState) RobotCommand.FOLLOW_ON else RobotCommand.FOLLOW_OFF
                    )
                }
            }
        )

        if (useLiveStream) {
            RobotRecognitionPanel(host = piIp, port = piPort.toIntOrNull() ?: 8080)
        }

        // 3. 最新一条健康动态速览（点击可直达详情）
        if (latestAlert != null) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "最新 AI 健康动态",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
                EventCard(
                    event = latestAlert,
                    onClick = { onOpenEventDetail(latestAlert.id) }
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
    }

    // 真实拍照/选图 DeepSeek AI 诊断弹窗
    if (showAiDialog) {
        AiDiagnoseDialog(
            extraNote = extraNote,
            onExtraNoteChange = { extraNote = it },
            isLoading = isAnalyzing,
            errorMessage = analyzeError,
            showRaspberryPiOption = useLiveStream,
            onPickFromGallery = { pickImageLauncher.launch("image/*") },
            onTakePhoto = { takePhotoLauncher.launch(null) },
            onCaptureFromPi = {
                val portNum = piPort.toIntOrNull() ?: 8080
                isAnalyzing = true
                analyzeError = null
                scope.launch {
                    val result = visionService.diagnoseFromRaspberryPiSnapshot(
                        host = piIp,
                        port = portNum,
                        extraNote = extraNote
                    )
                    isAnalyzing = false
                    result.onSuccess { event ->
                        PetEventStore.addEvent(event)
                        extraNote = ""
                        showAiDialog = false
                        Toast.makeText(context, "树莓派画面诊断完成", Toast.LENGTH_SHORT).show()
                        onOpenEventDetail(event.id)
                    }.onFailure { err ->
                        analyzeError = err.message ?: "树莓派抓拍或诊断失败"
                    }
                }
            },
            onDismiss = { showAiDialog = false }
        )
    }

    // 配置树莓派视频流地址弹窗
    if (showStreamDialog) {
        var draftIp by remember(piIp) { mutableStateOf(piIp) }
        var draftPort by remember(piPort) { mutableStateOf(piPort) }
        var draftPath by remember(piPath) { mutableStateOf(piPath) }
        var draftUseLive by remember(useLiveStream) { mutableStateOf(useLiveStream) }

        AlertDialog(
            onDismissRequest = { showStreamDialog = false },
            title = { Text("配置树莓派视频流", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "请输入树莓派局域网 MJPEG / HTTP 视频流参数（如 Flask 或 mjpg-streamer 输出）：",
                        fontSize = 13.sp,
                        color = TextSecondary
                    )
                    OutlinedTextField(
                        value = draftIp,
                        onValueChange = { draftIp = it },
                        label = { Text("树莓派 IP 地址") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = draftPort,
                            onValueChange = { draftPort = it },
                            label = { Text("端口") },
                            singleLine = true,
                            modifier = Modifier.weight(0.4f)
                        )
                        OutlinedTextField(
                            value = draftPath,
                            onValueChange = { draftPath = it },
                            label = { Text("流路径") },
                            singleLine = true,
                            modifier = Modifier.weight(0.6f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("启用真实视频流", fontSize = 14.sp, color = TextPrimary)
                        Switch(
                            checked = draftUseLive,
                            onCheckedChange = { draftUseLive = it }
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    piIp = draftIp.trim()
                    piPort = draftPort.trim()
                    piPath = draftPath.trim()
                    useLiveStream = draftUseLive
                    showStreamDialog = false
                }) {
                    Text("保存")
                }
            },
            dismissButton = {
                TextButton(onClick = { showStreamDialog = false }) {
                    Text("取消")
                }
            }
        )
    }

    // 蓝牙设备选择弹窗
    if (showBluetoothDialog) {
        BluetoothDeviceDialog(
            connectionState = connectionState,
            pairedDevices = pairedDevices,
            onSelectDevice = { device ->
                showBluetoothDialog = false
                scope.launch {
                    bluetoothManager.connectToDevice(device)
                }
            },
            onConnectSimulated = {
                bluetoothManager.connectSimulated()
                showBluetoothDialog = false
            },
            onDisconnect = {
                bluetoothManager.disconnect()
                showBluetoothDialog = false
            },
            onDismiss = { showBluetoothDialog = false }
        )
    }
}

@SuppressLint("MissingPermission")
@Composable
private fun BluetoothDeviceDialog(
    connectionState: BluetoothConnectionState,
    pairedDevices: List<BluetoothDevice>,
    onSelectDevice: (BluetoothDevice) -> Unit,
    onConnectSimulated: () -> Unit,
    onDisconnect: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("连接机器人蓝牙", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "请选择已在系统蓝牙中配对的树莓派或底盘串口模块（SPP），或直接开启模拟连接测试遥控功能。",
                    fontSize = 13.sp,
                    color = TextSecondary
                )

                Button(
                    onClick = onConnectSimulated,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("开启模拟蓝牙连接（无需硬件）")
                }

                if (connectionState is BluetoothConnectionState.Connected) {
                    OutlinedButton(
                        onClick = onDisconnect,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("断开当前连接", color = CoralPrimary)
                    }
                }

                HorizontalDivider()

                if (pairedDevices.isEmpty()) {
                    Text(
                        text = "未发现已配对蓝牙设备，请先在手机系统设置中配对树莓派/HC-05。",
                        fontSize = 12.sp,
                        color = TextSecondary
                    )
                } else {
                    Text(
                        text = "已配对设备：",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary
                    )
                    pairedDevices.take(5).forEach { device ->
                        Surface(
                            onClick = { onSelectDevice(device) },
                            shape = RoundedCornerShape(10.dp),
                            tonalElevation = 1.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = device.name ?: "未命名设备",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = TextPrimary
                                )
                                Text(
                                    text = device.address,
                                    fontSize = 11.sp,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("关闭")
            }
        }
    )
}
