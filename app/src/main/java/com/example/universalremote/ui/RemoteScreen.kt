package com.example.universalremote.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.universalremote.tv.DiscoveredTv
import com.example.universalremote.tv.RemoteKey
import com.example.universalremote.tv.RemoteStyle
import com.example.universalremote.tv.TvApp
import com.example.universalremote.tv.TvBrand
import com.example.universalremote.tv.ir.IrProfile
import com.example.universalremote.ui.theme.UniversalRemoteTheme

val RemoteBackground = Color(0xFF101318)

/**
 * Text box for typing into a focused field on the TV (search boxes, sign-in).
 * Kept separate from the remote pad so the keyboard only appears when needed.
 */
@Composable
private fun TextEntryRow(enabled: Boolean, onSendText: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            modifier = Modifier.weight(1f),
            enabled = enabled,
            singleLine = true,
            label = { Text(if (enabled) "Type on TV" else "Connect to type") },
            textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions =
            KeyboardActions(
                onSend = {
                    if (text.isNotBlank()) {
                        onSendText(text)
                        text = ""
                    }
                }
            ),
            shape = RoundedCornerShape(12.dp)
        )
        Button(
            onClick = {
                if (text.isNotBlank()) {
                    onSendText(text)
                    text = ""
                }
            },
            enabled = enabled && text.isNotBlank(),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF3A4352), contentColor = Color.White)
        ) {
            Text("Send")
        }
    }
}

@Composable
fun RemoteScreen(
    brand: TvBrand,
    remoteStyle: RemoteStyle,
    tvIp: String,
    tvMac: String,
    irProfile: IrProfile,
    hasIrHardware: Boolean,
    requiresHostAddress: Boolean,
    lastCommand: String,
    status: String,
    isConnected: Boolean,
    supportsWakeOnLan: Boolean,
    supportsTextInput: Boolean,
    certMismatchHost: String?,
    requiresPinPairing: Boolean,
    pinPromptMessage: String?,
    isScanning: Boolean,
    scanMessage: String?,
    discoveredTvs: List<DiscoveredTv>,
    savedTvs: List<com.example.universalremote.tv.SavedTv>,
    onTvIpChange: (String) -> Unit,
    onTvMacChange: (String) -> Unit,
    onSelectIrProfile: (IrProfile) -> Unit,
    onSelectStyle: (RemoteStyle) -> Unit,
    onSelectBrand: (TvBrand) -> Unit,
    onScanWifi: () -> Unit,
    onSelectDiscoveredTv: (DiscoveredTv) -> Unit,
    onForgetSavedTv: (com.example.universalremote.tv.SavedTv) -> Unit,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onSubmitPin: (String) -> Unit,
    onWakeTv: () -> Unit,
    onKeyPress: (RemoteKey) -> Unit,
    onAppLaunch: (TvApp) -> Unit,
    onSendText: (String) -> Unit,
    onRetrustTv: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var showPicker by remember { mutableStateOf(value = false) }
    var pickerInitialTab by remember { mutableIntStateOf(0) }
    var showWakeDialog by remember { mutableStateOf(value = false) }
    var pinInput by remember(requiresPinPairing) { mutableStateOf("") }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = RemoteBackground
    ) {
        Column(
            modifier =
            Modifier
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Brand / Remote-Look Selector + Scan bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    modifier =
                    Modifier
                        .weight(1f)
                        .clickable {
                            pickerInitialTab = 0
                            showPicker = true
                        },
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFF1D232D),
                    border = BorderStroke(1.dp, Color(0xFF2F3846))
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp)
                    ) {
                        Text(
                            text = "${brand.displayName} · ${remoteStyle.displayName}",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Tap to pick by remote look or brand",
                            color = Color(0xFF90CAF9),
                            fontSize = 11.sp
                        )
                    }
                }
                OutlinedButton(
                    onClick = {
                        pickerInitialTab = 2
                        showPicker = true
                        if (!isScanning) onScanWifi()
                    }
                ) {
                    Text("Scan")
                }
            }

            if (requiresHostAddress) {
                OutlinedTextField(
                    value = tvIp,
                    onValueChange = onTvIpChange,
                    singleLine = true,
                    label = { Text("${brand.displayName} IP (e.g. 192.168.1.50)") },
                    textStyle = TextStyle(color = Color.White),
                    keyboardOptions =
                    KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Go
                    ),
                    keyboardActions =
                    KeyboardActions(
                        onGo = { onConnect() }
                    ),
                    modifier = Modifier.fillMaxWidth(),
                    colors =
                    OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = Color(0xFF64B5F6),
                        unfocusedBorderColor = Color(0xFF6C7686),
                        focusedLabelColor = Color(0xFF90CAF9),
                        unfocusedLabelColor = Color(0xFFB0BAC9),
                        cursorColor = Color.White
                    )
                )
            } else {
                Row(
                    modifier =
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IrProfile.entries.forEach { profile ->
                        FilterChip(
                            selected = profile == irProfile,
                            onClick = { onSelectIrProfile(profile) },
                            label = { Text(profile.displayName) }
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val statusLower = status.lowercase()
                val statusDotColor =
                    when {
                        isConnected -> Color(0xFF4CAF50)
                        (
                            ("connecting" in statusLower) ||
                                ("waiting" in statusLower) ||
                                ("pairing" in statusLower) ||
                                ("scanning" in statusLower) ||
                                ("sending" in statusLower)
                            ) -> Color(0xFFFFB300)
                        else -> Color(0xFF6C7686)
                    }
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier =
                            Modifier
                                .size(8.dp)
                                .background(statusDotColor, CircleShape)
                        )
                        Text(
                            text = status,
                            color = if (isConnected) Color(0xFF81C784) else Color(0xFFB0BAC9),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = "Last: $lastCommand",
                        color = Color(0xFF7B8798),
                        fontSize = 11.sp,
                        modifier = Modifier.padding(start = 14.dp)
                    )
                }
                if (supportsWakeOnLan && !isConnected) {
                    TextButton(onClick = { showWakeDialog = true }) {
                        Text("Wake")
                    }
                }
                if (requiresHostAddress) {
                    if (isConnected) {
                        Button(
                            onClick = onDisconnect,
                            colors =
                            ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF3A4352),
                                contentColor = Color.White
                            )
                        ) {
                            Text("Disconnect")
                        }
                    } else {
                        Button(onClick = onConnect) {
                            Text("Connect")
                        }
                    }
                }
            }

            if (certMismatchHost != null) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF2A2118),
                    border = BorderStroke(1.dp, Color(0xFF6B5325))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "This TV's security certificate changed. Re-trust it to reconnect.",
                            color = Color(0xFFFFCC80),
                            fontSize = 12.sp,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { onRetrustTv(certMismatchHost) }) {
                            Text("Re-trust")
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(2.dp))

            if (supportsTextInput) {
                TextEntryRow(
                    enabled = isConnected,
                    onSendText = onSendText
                )
            }

            RemoteBody(
                style = remoteStyle,
                onKeyPress = onKeyPress,
                onAppLaunch = onAppLaunch
            )

            Spacer(modifier = Modifier.height(6.dp))
        }
    }

    if (showPicker) {
        TvPickerSheet(
            initialTab = pickerInitialTab,
            selectedBrand = brand,
            selectedStyle = remoteStyle,
            hasIrHardware = hasIrHardware,
            isScanning = isScanning,
            scanMessage = scanMessage,
            discoveredTvs = discoveredTvs,
            savedTvs = savedTvs,
            onSelectStyle = onSelectStyle,
            onSelectBrand = onSelectBrand,
            onScanClick = onScanWifi,
            onSelectDiscoveredTv = onSelectDiscoveredTv,
            onForgetSavedTv = onForgetSavedTv
        ) { showPicker = false }
    }

    if (requiresPinPairing) {
        AlertDialog(
            onDismissRequest = onDisconnect,
            containerColor = Color(0xFF1B2029),
            titleContentColor = Color.White,
            textContentColor = Color(0xFFB0BAC9),
            title = { Text("Pair ${brand.displayName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text =
                        pinPromptMessage
                            ?: "Enter the code shown on your TV screen, then tap Pair. " +
                            "If no code appears, allow the connection prompt on the TV first.",
                        fontSize = 13.sp
                    )
                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = { if (it.length <= 6) pinInput = it.uppercase() },
                        singleLine = true,
                        label = { Text("6-character hex code") },
                        textStyle = TextStyle(color = Color.White),
                        keyboardOptions =
                        KeyboardOptions(
                            capitalization = KeyboardCapitalization.Characters,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions =
                        KeyboardActions(
                            onDone = { onSubmitPin(pinInput) }
                        )
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { onSubmitPin(pinInput) },
                    enabled = pinInput.trim().length == 6
                ) {
                    Text("Pair")
                }
            },
            dismissButton = {
                TextButton(onClick = onDisconnect) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showWakeDialog) {
        AlertDialog(
            onDismissRequest = { showWakeDialog = false },
            containerColor = Color(0xFF1B2029),
            titleContentColor = Color.White,
            textContentColor = Color(0xFFB0BAC9),
            title = { Text("Wake TV (Wake-on-LAN)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Wake-on-LAN broadcasts a magic packet to your TV's MAC address. It only " +
                            "works if the TV keeps its network card powered while off — many TVs " +
                            "(especially over Wi-Fi) don't listen in standby, in which case use " +
                            "the TV's own power button.",
                        fontSize = 13.sp
                    )
                    OutlinedTextField(
                        value = tvMac,
                        onValueChange = onTvMacChange,
                        singleLine = true,
                        label = { Text("MAC (e.g. AA:BB:CC:DD:EE:FF)") },
                        textStyle = TextStyle(color = Color.White)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onWakeTv()
                        showWakeDialog = false
                    }
                ) {
                    Text("Send Wake")
                }
            },
            dismissButton = {
                TextButton(onClick = { showWakeDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Preview(name = "Remote Screen")
@Composable
private fun RemoteScreenPreview() {
    UniversalRemoteTheme(darkTheme = true) {
        RemoteScreen(
            brand = TvBrand.ANDROID_TV,
            remoteStyle = RemoteStyle.ANDROID_TV_PILL,
            tvIp = "192.168.1.70",
            tvMac = "",
            irProfile = IrProfile.SAMSUNG,
            hasIrHardware = false,
            requiresHostAddress = true,
            lastCommand = "Ready",
            status = "Disconnected",
            isConnected = false,
            supportsWakeOnLan = true,
            supportsTextInput = true,
            certMismatchHost = null,
            requiresPinPairing = false,
            pinPromptMessage = null,
            isScanning = false,
            scanMessage = null,
            discoveredTvs = emptyList(),
            savedTvs = emptyList(),
            onTvIpChange = {},
            onTvMacChange = {},
            onSelectIrProfile = {},
            onSelectStyle = {},
            onSelectBrand = {},
            onScanWifi = {},
            onSelectDiscoveredTv = { (_, _, _) -> },
            onForgetSavedTv = {},
            onConnect = {},
            onDisconnect = {},
            onSubmitPin = {},
            onWakeTv = {},
            onKeyPress = {},
            onAppLaunch = {},
            onSendText = {},
            onRetrustTv = {}
        )
    }
}
