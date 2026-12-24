package com.petbot.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.petbot.app.ai.DeepSeekVisionService
import com.petbot.app.bluetooth.RobotBluetoothManager
import com.petbot.app.ui.navigation.PetBotNavHost
import com.petbot.app.ui.theme.PetBotTheme

class MainActivity : ComponentActivity() {

    private lateinit var bluetoothManager: RobotBluetoothManager
    private lateinit var visionService: DeepSeekVisionService

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        bluetoothManager = RobotBluetoothManager(applicationContext)
        visionService = DeepSeekVisionService(applicationContext)

        setContent {
            PetBotTheme {
                PetBotNavHost(
                    bluetoothManager = bluetoothManager,
                    visionService = visionService
                )
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        bluetoothManager.disconnect()
    }
}
