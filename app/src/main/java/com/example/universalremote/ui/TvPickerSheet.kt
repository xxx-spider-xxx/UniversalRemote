package com.example.universalremote.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.universalremote.tv.DiscoveredTv
import com.example.universalremote.tv.RemoteStyle
import com.example.universalremote.tv.SavedTv
import com.example.universalremote.tv.TvBrand

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TvPickerSheet(
    initialTab: Int,
    selectedBrand: TvBrand,
    selectedStyle: RemoteStyle,
    hasIrHardware: Boolean,
    isScanning: Boolean,
    scanMessage: String?,
    discoveredTvs: List<DiscoveredTv>,
    savedTvs: List<SavedTv> = emptyList(),
    onSelectStyle: (RemoteStyle) -> Unit,
    onSelectBrand: (TvBrand) -> Unit,
    onScanClick: () -> Unit,
    onSelectDiscoveredTv: (DiscoveredTv) -> Unit,
    onForgetSavedTv: (SavedTv) -> Unit = {},
    onDismiss: () -> Unit
) {
    var activeTab by remember(initialTab) { mutableIntStateOf(initialTab) }
    val tabs = listOf("Remote Look", "Brand", "Scan Wi-Fi")

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF171B23),
        contentColor = Color.White
    ) {
        Column(
            modifier =
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 28.dp)
        ) {
            Text(
                text = "Choose Your TV Remote",
                fontSize = 19.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))

            PrimaryTabRow(
                selectedTabIndex = activeTab,
                containerColor = Color(0xFF171B23),
                contentColor = Color(0xFF90CAF9)
            ) {
                tabs.forEachIndexed { index, title ->
                    Tab(
                        selected = activeTab == index,
                        onClick = {
                            activeTab = index
                            if ((index == 2) && !isScanning && discoveredTvs.isEmpty() && savedTvs.isEmpty()) {
                                onScanClick()
                            }
                        },
                        text = { Text(title, maxLines = 1) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            when (activeTab) {
                0 ->
                    RemoteLookTab(
                        selectedStyle = selectedStyle
                    ) { style ->
                        onSelectStyle(style)
                        onDismiss()
                    }
                1 ->
                    BrandListTab(
                        selectedBrand = selectedBrand,
                        hasIrHardware = hasIrHardware
                    ) { brand ->
                        onSelectBrand(brand)
                        onDismiss()
                    }
                2 ->
                    ScanWifiTab(
                        isScanning = isScanning,
                        scanMessage = scanMessage,
                        discoveredTvs = discoveredTvs,
                        savedTvs = savedTvs,
                        onScanClick = onScanClick,
                        onSelectDiscoveredTv = onSelectDiscoveredTv,
                        onForgetSavedTv = onForgetSavedTv
                    ) { tv ->
                        onSelectDiscoveredTv(tv)
                        onDismiss()
                    }
            }
        }
    }
}

@Composable
private fun RemoteLookTab(selectedStyle: RemoteStyle, onSelectStyle: (RemoteStyle) -> Unit) {
    val rows = RemoteStyle.entries.chunked(2)
    Column(
        modifier =
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Tap the remote that looks most like yours:",
            color = Color(0xFFB0BAC9),
            fontSize = 13.sp,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        rows.forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                rowItems.forEach { style ->
                    val isSelected = style == selectedStyle
                    Surface(
                        modifier =
                        Modifier
                            .weight(1f)
                            .clickable { onSelectStyle(style) },
                        shape = RoundedCornerShape(18.dp),
                        color = if (isSelected) Color(0xFF212B3B) else Color(0xFF1D222C),
                        border =
                        BorderStroke(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = if (isSelected) Color(0xFF64B5F6) else Color(0xFF313947)
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            RemoteSilhouettePreview(style)
                            Text(
                                text = style.displayName,
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = style.subtitle,
                                color = Color(0xFF9AA6B8),
                                fontSize = 11.sp,
                                textAlign = TextAlign.Center,
                                lineHeight = 14.sp
                            )
                        }
                    }
                }
                if (rowItems.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun RemoteSilhouettePreview(style: RemoteStyle) {
    val bodyColor: Color
    val accentColor: Color
    val ringShape: RoundedCornerShape
    when (style) {
        RemoteStyle.SAMSUNG_SLIM -> {
            bodyColor = Color(0xFF111419)
            accentColor = Color(0xFF455066)
            ringShape = RoundedCornerShape(14.dp)
        }
        RemoteStyle.ROKU_SIMPLE -> {
            bodyColor = Color(0xFF281745)
            accentColor = Color(0xFF7D4AD1)
            ringShape = RoundedCornerShape(18.dp)
        }
        RemoteStyle.LG_MAGIC -> {
            bodyColor = Color(0xFF1B2028)
            accentColor = Color(0xFFAD1457)
            ringShape = RoundedCornerShape(20.dp)
        }
        RemoteStyle.ANDROID_TV_PILL -> {
            bodyColor = Color(0xFFE9ECF1)
            accentColor = Color(0xFFCFD6E2)
            ringShape = RoundedCornerShape(24.dp)
        }
        RemoteStyle.CLASSIC -> {
            bodyColor = Color(0xFF202630)
            accentColor = Color(0xFF1E5AA8)
            ringShape = RoundedCornerShape(10.dp)
        }
    }

    Box(
        modifier =
        Modifier
            .size(width = 48.dp, height = 84.dp)
            .background(bodyColor, ringShape)
            .padding(vertical = 8.dp, horizontal = 8.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box(modifier = Modifier.size(8.dp).background(Color(0xFFD32F2F), CircleShape))
                Box(
                    modifier =
                    Modifier
                        .size(width = 12.dp, height = 6.dp)
                        .background(
                            if (style == RemoteStyle.ANDROID_TV_PILL) Color(0xFF9EA8B8) else Color(0xFF495264),
                            RoundedCornerShape(3.dp)
                        )
                )
            }
            if (style == RemoteStyle.ROKU_SIMPLE) {
                Box(modifier = Modifier.size(22.dp).background(accentColor, RoundedCornerShape(6.dp)))
            } else {
                Box(modifier = Modifier.size(22.dp).background(accentColor, CircleShape))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                val pillColor = if (style == RemoteStyle.ANDROID_TV_PILL) Color(0xFFBCC5D3) else Color(0xFF3B4352)
                Box(
                    modifier = Modifier.size(
                        width = 8.dp,
                        height = 18.dp
                    ).background(pillColor, RoundedCornerShape(4.dp))
                )
                Box(
                    modifier = Modifier.size(
                        width = 8.dp,
                        height = 18.dp
                    ).background(pillColor, RoundedCornerShape(4.dp))
                )
            }
        }
    }
}

@Composable
private fun BrandListTab(selectedBrand: TvBrand, hasIrHardware: Boolean, onSelectBrand: (TvBrand) -> Unit) {
    Column(
        modifier =
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        TvBrand.entries.forEach { brand ->
            val isSelected = brand == selectedBrand
            val subtitle =
                if ((brand == TvBrand.IR_BLASTER) && !hasIrHardware) {
                    "No IR blaster detected on this phone"
                } else {
                    brand.protocolNote
                }
            Surface(
                modifier =
                Modifier
                    .fillMaxWidth()
                    .clickable { onSelectBrand(brand) },
                shape = RoundedCornerShape(14.dp),
                color = if (isSelected) Color(0xFF212B3B) else Color(0xFF1D222C),
                border =
                BorderStroke(
                    width = if (isSelected) 2.dp else 1.dp,
                    color = if (isSelected) Color(0xFF64B5F6) else Color(0xFF313947)
                )
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(brand.displayName, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                        Text(subtitle, color = Color(0xFF9AA6B8), fontSize = 13.sp)
                    }
                    if (isSelected) {
                        Text("Selected", color = Color(0xFF64B5F6), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }
}

@Composable
private fun ScanWifiTab(
    isScanning: Boolean,
    scanMessage: String?,
    discoveredTvs: List<DiscoveredTv>,
    savedTvs: List<SavedTv>,
    onScanClick: () -> Unit,
    onSelectDiscoveredTv: (DiscoveredTv) -> Unit,
    onForgetSavedTv: (SavedTv) -> Unit,
    onSelectDiscoveredTvAndDismiss: (DiscoveredTv) -> Unit
) {
    Column(
        modifier =
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                if (isScanning) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = Color(0xFF64B5F6)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                }
                Text(
                    text = scanMessage ?: "Find Samsung, Roku, LG, and Android TVs on your Wi-Fi",
                    color = Color(0xFFB0BAC9),
                    fontSize = 13.sp
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Button(onClick = onScanClick, enabled = !isScanning) {
                Text(if (isScanning) "Scanning" else "Scan")
            }
        }

        // Saved TVs that are also in the current scan results are shown in
        // "Found on this scan" instead, so nothing is listed twice.
        val savedNotFoundNow =
            savedTvs.filterNot { saved ->
                discoveredTvs.any { it.host.equals(saved.host, ignoreCase = true) }
            }

        if (savedNotFoundNow.isNotEmpty()) {
            Text(
                text =
                if (discoveredTvs.isEmpty()) {
                    "Saved TVs"
                } else {
                    "Saved from earlier (not found on this scan)"
                },
                color = Color(0xFF64B5F6),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "Kept on this phone — tap to connect without rescanning.",
                color = Color(0xFF8390A3),
                fontSize = 12.sp
            )
            savedNotFoundNow.forEach { tv ->
                Surface(
                    modifier =
                    Modifier
                        .fillMaxWidth()
                        .clickable { onSelectDiscoveredTvAndDismiss(tv.toDiscoveredTv()) },
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFF212B3B),
                    border = BorderStroke(1.dp, Color(0xFF64B5F6))
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(tv.name, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                            Text(
                                text =
                                "${tv.brand.displayName} · ${tv.host}" +
                                    (
                                        tv.style?.let {
                                            " · ${RemoteStyle.entries
                                                .firstOrNull { s ->
                                                    s.name == it
                                                }?.displayName ?: it }"
                                        }
                                            ?: ""
                                        ),
                                color = Color(0xFF9AA6B8),
                                fontSize = 12.sp
                            )
                        }
                        Text(
                            text = "Forget",
                            color = Color(0xFFEF9A9A),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.clickable { onForgetSavedTv(tv) }
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
        }

        if (discoveredTvs.isEmpty() && savedNotFoundNow.isEmpty()) {
            Text(
                text =
                "No TVs found yet. Make sure your phone and TV are on the same Wi-Fi, " +
                    "or enter the TV IP manually.",
                color = Color(0xFF8390A3),
                fontSize = 13.sp,
                modifier = Modifier.padding(vertical = 8.dp)
            )
        } else if (discoveredTvs.isNotEmpty()) {
            Text(
                text = "Found on this scan",
                color = Color(0xFFB0BAC9),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
            discoveredTvs.forEach { tv ->
                Surface(
                    modifier =
                    Modifier
                        .fillMaxWidth()
                        .clickable { onSelectDiscoveredTvAndDismiss(tv) },
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFF1D222C),
                    border = BorderStroke(1.dp, Color(0xFF313947))
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(tv.name, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                            Text(tv.brand.displayName, color = Color(0xFF9AA6B8), fontSize = 12.sp)
                        }
                        Text("Use", color = Color(0xFF64B5F6), fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}
