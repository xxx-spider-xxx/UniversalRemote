package com.example.universalremote

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.ui.Modifier
import com.example.universalremote.ui.RemoteBackground
import com.example.universalremote.ui.RemoteScreen
import com.example.universalremote.ui.theme.UniversalRemoteTheme

class MainActivity : ComponentActivity() {

    private val viewModel: RemoteViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent {
            UniversalRemoteTheme(darkTheme = true) {
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = RemoteBackground,
                ) { innerPadding ->
                    RemoteScreen(
                        brand = viewModel.selectedBrand,
                        remoteStyle = viewModel.selectedStyle,
                        tvIp = viewModel.tvIp,
                        tvMac = viewModel.tvMac,
                        irProfile = viewModel.selectedIrProfile,
                        hasIrHardware = viewModel.hasIrHardware,
                        requiresHostAddress = viewModel.requiresHostAddress,
                        lastCommand = viewModel.lastCommand,
                        status = viewModel.connectionState.status,
                        isConnected = viewModel.connectionState.isConnected,
                        supportsWakeOnLan = viewModel.supportsWakeOnLan,
                        supportsTextInput = viewModel.supportsTextInput,
                        certMismatchHost = viewModel.certMismatchHost,
                        requiresPinPairing = viewModel.connectionState.requiresPinPairing,
                        pinPromptMessage = viewModel.connectionState.pinPromptMessage,
                        isScanning = viewModel.isScanning,
                        scanMessage = viewModel.scanMessage,
                        discoveredTvs = viewModel.discoveredTvs,
                        savedTvs = viewModel.savedTvs,
                        onTvIpChange = viewModel::onTvIpChange,
                        onTvMacChange = viewModel::onTvMacChange,
                        onSelectIrProfile = viewModel::selectIrProfile,
                        onSelectStyle = viewModel::selectStyle,
                        onSelectBrand = viewModel::selectBrand,
                        onScanWifi = viewModel::scanWifi,
                        onSelectDiscoveredTv = viewModel::selectDiscoveredTv,
                        onForgetSavedTv = viewModel::forgetSavedTv,
                        onConnect = viewModel::connect,
                        onDisconnect = viewModel::disconnect,
                        onSubmitPin = viewModel::submitPairingCode,
                        onWakeTv = viewModel::wakeTv,
                        onKeyPress = viewModel::sendKey,
                        onAppLaunch = viewModel::launchApp,
                        onSendText = viewModel::sendText,
                        onRetrustTv = viewModel::retrustTv,
                        modifier = Modifier.padding(innerPadding),
                    )
                }
            }
        }
    }
}
