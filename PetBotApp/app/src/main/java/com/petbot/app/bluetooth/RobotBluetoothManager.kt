package com.petbot.app.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import com.petbot.app.data.model.RobotCommand
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.UUID

sealed class BluetoothConnectionState {
    data object Disconnected : BluetoothConnectionState()
    data class Connecting(val deviceName: String) : BluetoothConnectionState()
    data class Connected(val deviceName: String, val isSimulated: Boolean = false) : BluetoothConnectionState()
    data class Error(val message: String) : BluetoothConnectionState()
}

/**
 * 机器人蓝牙遥控管理器（标准 SPP 串口协议）
 * - 支持直接连接已配对的树莓派蓝牙或 HC-05 / HC-06 蓝牙模块
 * - 内置「模拟连接」模式，方便在没有连接硬件时先行测试 UI 与遥控逻辑
 */
class RobotBluetoothManager(context: Context) {

    companion object {
        // 标准串口服务 UUID (Serial Port Profile)
        private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    }

    private val bluetoothManager =
        context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val bluetoothAdapter: BluetoothAdapter? = bluetoothManager?.adapter

    private var socket: BluetoothSocket? = null

    private val _connectionState =
        MutableStateFlow<BluetoothConnectionState>(BluetoothConnectionState.Disconnected)
    val connectionState: StateFlow<BluetoothConnectionState> = _connectionState.asStateFlow()

    private val _lastCommandLog = MutableStateFlow("等待指令...")
    val lastCommandLog: StateFlow<String> = _lastCommandLog.asStateFlow()

    /**
     * 获取系统已配对的蓝牙设备列表（调用前需确保已授予 BLUETOOTH_CONNECT 权限）
     */
    @SuppressLint("MissingPermission")
    fun getPairedDevices(): List<BluetoothDevice> {
        return try {
            bluetoothAdapter?.bondedDevices?.toList().orEmpty()
        } catch (_: SecurityException) {
            emptyList()
        }
    }

    /**
     * 开启模拟连接（开发调试/演示阶段使用）
     */
    fun connectSimulated() {
        disconnect()
        _connectionState.value = BluetoothConnectionState.Connected(
            deviceName = "PetBot-RPi4 (模拟模式)",
            isSimulated = true
        )
        _lastCommandLog.value = "已进入蓝牙模拟连接模式"
    }

    /**
     * 通过 SPP 协议连接真实蓝牙设备
     */
    @SuppressLint("MissingPermission")
    suspend fun connectToDevice(device: BluetoothDevice) = withContext(Dispatchers.IO) {
        disconnect()
        val name = try {
            device.name ?: device.address
        } catch (_: SecurityException) {
            "未知设备"
        }
        _connectionState.value = BluetoothConnectionState.Connecting(name)

        try {
            val rfcommSocket = device.createRfcommSocketToServiceRecord(SPP_UUID)
            bluetoothAdapter?.cancelDiscovery()
            rfcommSocket.connect()
            socket = rfcommSocket
            _connectionState.value = BluetoothConnectionState.Connected(name, isSimulated = false)
            _lastCommandLog.value = "已连接至 $name"
        } catch (e: IOException) {
            _connectionState.value = BluetoothConnectionState.Error("连接失败：${e.message ?: "请检查设备是否开机"}")
            disconnectSocketOnly()
        } catch (e: SecurityException) {
            _connectionState.value = BluetoothConnectionState.Error("缺少蓝牙连接权限")
        }
    }

    /**
     * 发送方向或一键跟随指令
     */
    suspend fun sendCommand(command: RobotCommand) = withContext(Dispatchers.IO) {
        val state = _connectionState.value
        if (state !is BluetoothConnectionState.Connected) {
            _lastCommandLog.value = "未连接蓝牙，无法发送「${command.displayName}」"
            return@withContext
        }

        if (state.isSimulated) {
            _lastCommandLog.value = "[模拟发送] ${command.displayName} (${command.payload.trim()})"
            return@withContext
        }

        try {
            socket?.outputStream?.write(command.payload.toByteArray(Charsets.UTF_8))
            socket?.outputStream?.flush()
            _lastCommandLog.value = "已发送：${command.displayName} (${command.payload.trim()})"
        } catch (e: IOException) {
            _connectionState.value = BluetoothConnectionState.Error("发送失败，连接已断开")
            disconnectSocketOnly()
        }
    }

    fun disconnect() {
        disconnectSocketOnly()
        _connectionState.value = BluetoothConnectionState.Disconnected
        _lastCommandLog.value = "蓝牙已断开"
    }

    private fun disconnectSocketOnly() {
        try {
            socket?.close()
        } catch (_: IOException) {
        } finally {
            socket = null
        }
    }
}
