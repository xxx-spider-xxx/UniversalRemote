package com.example.universalremote.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.universalremote.tv.RemoteKey
import com.example.universalremote.tv.RemoteStyle
import com.example.universalremote.tv.TvApp

private enum class ChevronDirection(val label: String) {
    UP("Up"),
    DOWN("Down"),
    LEFT("Left"),
    RIGHT("Right")
}

@Composable
fun RemoteBody(
    style: RemoteStyle,
    onKeyPress: (RemoteKey) -> Unit,
    onAppLaunch: (TvApp) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    val press: (RemoteKey) -> Unit = { key ->
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        onKeyPress(key)
    }
    val launch: (TvApp) -> Unit = { app ->
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        onAppLaunch(app)
    }

    when (style) {
        RemoteStyle.CLASSIC -> ClassicRemoteLayout(press, launch, modifier)
        RemoteStyle.SAMSUNG_SLIM -> SamsungSlimRemoteLayout(press, launch, modifier)
        RemoteStyle.ROKU_SIMPLE -> RokuCompactRemoteLayout(press, launch, modifier)
        RemoteStyle.LG_MAGIC -> LgSleekRemoteLayout(press, launch, modifier)
        RemoteStyle.ANDROID_TV_PILL -> AndroidTvPillRemoteLayout(press, launch, modifier)
    }
}

@Composable
private fun ClassicRemoteLayout(
    onKeyPress: (RemoteKey) -> Unit,
    onAppLaunch: (TvApp) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            KeyButton(RemoteKey.POWER.label, Color(0xFFB3261E), Modifier.weight(1f)) {
                onKeyPress(RemoteKey.POWER)
            }
            KeyButton(RemoteKey.MUTE.label, Color(0xFF2B3340), Modifier.weight(1f)) {
                onKeyPress(RemoteKey.MUTE)
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ChevronButton(ChevronDirection.UP, Color(0xFF252C37), Modifier.size(width = 104.dp, height = 58.dp)) {
                onKeyPress(RemoteKey.UP)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ChevronButton(ChevronDirection.LEFT, Color(0xFF252C37), Modifier.size(width = 92.dp, height = 58.dp)) {
                    onKeyPress(RemoteKey.LEFT)
                }
                KeyButton("OK", Color(0xFF1E5AA8), Modifier.size(width = 92.dp, height = 58.dp)) {
                    onKeyPress(RemoteKey.OK)
                }
                ChevronButton(ChevronDirection.RIGHT, Color(0xFF252C37), Modifier.size(width = 92.dp, height = 58.dp)) {
                    onKeyPress(RemoteKey.RIGHT)
                }
            }
            ChevronButton(ChevronDirection.DOWN, Color(0xFF252C37), Modifier.size(width = 104.dp, height = 58.dp)) {
                onKeyPress(RemoteKey.DOWN)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            KeyButton(RemoteKey.BACK.label, Color(0xFF2B3340), Modifier.weight(1f)) {
                onKeyPress(RemoteKey.BACK)
            }
            KeyButton(RemoteKey.HOME.label, Color(0xFF2B3340), Modifier.weight(1f)) {
                onKeyPress(RemoteKey.HOME)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                KeyButton(RemoteKey.VOLUME_UP.label, Color(0xFF252C37), Modifier.fillMaxWidth()) {
                    onKeyPress(RemoteKey.VOLUME_UP)
                }
                KeyButton(RemoteKey.VOLUME_DOWN.label, Color(0xFF252C37), Modifier.fillMaxWidth()) {
                    onKeyPress(RemoteKey.VOLUME_DOWN)
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                KeyButton(RemoteKey.CHANNEL_UP.label, Color(0xFF252C37), Modifier.fillMaxWidth()) {
                    onKeyPress(RemoteKey.CHANNEL_UP)
                }
                KeyButton(RemoteKey.CHANNEL_DOWN.label, Color(0xFF252C37), Modifier.fillMaxWidth()) {
                    onKeyPress(RemoteKey.CHANNEL_DOWN)
                }
            }
        }

        AppShortcutsGrid(onAppLaunch = onAppLaunch, buttonColor = Color(0xFF1D232D))
    }
}

@Composable
private fun SamsungSlimRemoteLayout(
    onKeyPress: (RemoteKey) -> Unit,
    onAppLaunch: (TvApp) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier =
        modifier
            .widthIn(max = 290.dp)
            .fillMaxWidth(),
        shape = RoundedCornerShape(36.dp),
        color = Color(0xFF151920),
        border = BorderStroke(1.dp, Color(0xFF2D3542))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 22.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                PowerButton(Color(0xFFC62828), Modifier.size(52.dp)) {
                    onKeyPress(RemoteKey.POWER)
                }
                KeyButton(
                    "Mute",
                    Color(0xFF252B36),
                    Modifier.size(width = 76.dp, height = 48.dp),
                    RoundedCornerShape(24.dp)
                ) {
                    onKeyPress(RemoteKey.MUTE)
                }
            }

            CircularDPad(
                ringColor = Color(0xFF232933),
                okColor = Color(0xFF343D4C),
                onKeyPress = onKeyPress
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                KeyButton(
                    "Back",
                    Color(0xFF232933),
                    Modifier.size(width = 88.dp, height = 48.dp),
                    RoundedCornerShape(24.dp)
                ) {
                    onKeyPress(RemoteKey.BACK)
                }
                KeyButton(
                    "Home",
                    Color(0xFF232933),
                    Modifier.size(width = 88.dp, height = 48.dp),
                    RoundedCornerShape(24.dp)
                ) {
                    onKeyPress(RemoteKey.HOME)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                VerticalRocker(
                    label = "VOL",
                    containerColor = Color(0xFF232933),
                    upDescription = "Volume up",
                    downDescription = "Volume down",
                    onUp = { onKeyPress(RemoteKey.VOLUME_UP) }
                ) { onKeyPress(RemoteKey.VOLUME_DOWN) }
                VerticalRocker(
                    label = "CH",
                    containerColor = Color(0xFF232933),
                    upDescription = "Channel up",
                    downDescription = "Channel down",
                    onUp = { onKeyPress(RemoteKey.CHANNEL_UP) }
                ) { onKeyPress(RemoteKey.CHANNEL_DOWN) }
            }

            AppShortcutsGrid(
                onAppLaunch = onAppLaunch,
                buttonColor = Color(0xFF232933),
                shape = RoundedCornerShape(10.dp)
            )
        }
    }
}

@Composable
private fun RokuCompactRemoteLayout(
    onKeyPress: (RemoteKey) -> Unit,
    onAppLaunch: (TvApp) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier =
        modifier
            .widthIn(max = 300.dp)
            .fillMaxWidth(),
        shape = RoundedCornerShape(42.dp),
        color = Color(0xFF1F162E),
        border = BorderStroke(1.5.dp, Color(0xFF5D3A9B))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 22.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                PowerButton(Color(0xFFB3261E), Modifier.size(50.dp)) {
                    onKeyPress(RemoteKey.POWER)
                }
                Text(
                    text = "COMPACT",
                    color = Color(0xFFCBB2F6),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.5.sp
                )
                KeyButton(
                    "Mute",
                    Color(0xFF3E2866),
                    Modifier.size(width = 72.dp, height = 48.dp),
                    RoundedCornerShape(24.dp)
                ) {
                    onKeyPress(RemoteKey.MUTE)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                KeyButton(
                    "Back",
                    Color(0xFF362259),
                    Modifier.size(width = 104.dp, height = 48.dp),
                    RoundedCornerShape(24.dp)
                ) {
                    onKeyPress(RemoteKey.BACK)
                }
                KeyButton(
                    "Home",
                    Color(0xFF362259),
                    Modifier.size(width = 104.dp, height = 48.dp),
                    RoundedCornerShape(24.dp)
                ) {
                    onKeyPress(RemoteKey.HOME)
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                ChevronButton(
                    ChevronDirection.UP,
                    Color(0xFF6B39B8),
                    Modifier.size(width = 66.dp, height = 62.dp),
                    RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 8.dp, bottomEnd = 8.dp)
                ) { onKeyPress(RemoteKey.UP) }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ChevronButton(
                        ChevronDirection.LEFT,
                        Color(0xFF6B39B8),
                        Modifier.size(width = 66.dp, height = 62.dp),
                        RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp, topEnd = 8.dp, bottomEnd = 8.dp)
                    ) { onKeyPress(RemoteKey.LEFT) }
                    KeyButton("OK", Color(0xFF834EE0), Modifier.size(62.dp), CircleShape) {
                        onKeyPress(RemoteKey.OK)
                    }
                    ChevronButton(
                        ChevronDirection.RIGHT,
                        Color(0xFF6B39B8),
                        Modifier.size(width = 66.dp, height = 62.dp),
                        RoundedCornerShape(topEnd = 20.dp, bottomEnd = 20.dp, topStart = 8.dp, bottomStart = 8.dp)
                    ) { onKeyPress(RemoteKey.RIGHT) }
                }
                ChevronButton(
                    ChevronDirection.DOWN,
                    Color(0xFF6B39B8),
                    Modifier.size(width = 66.dp, height = 62.dp),
                    RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp, topStart = 8.dp, topEnd = 8.dp)
                ) { onKeyPress(RemoteKey.DOWN) }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                KeyButton("Vol −", Color(0xFF362259), Modifier.weight(1f), RoundedCornerShape(24.dp)) {
                    onKeyPress(RemoteKey.VOLUME_DOWN)
                }
                KeyButton("Vol +", Color(0xFF362259), Modifier.weight(1f), RoundedCornerShape(24.dp)) {
                    onKeyPress(RemoteKey.VOLUME_UP)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                KeyButton("Ch −", Color(0xFF2D1C4A), Modifier.weight(1f), RoundedCornerShape(24.dp)) {
                    onKeyPress(RemoteKey.CHANNEL_DOWN)
                }
                KeyButton("Ch +", Color(0xFF2D1C4A), Modifier.weight(1f), RoundedCornerShape(24.dp)) {
                    onKeyPress(RemoteKey.CHANNEL_UP)
                }
            }

            AppShortcutsGrid(
                onAppLaunch = onAppLaunch,
                buttonColor = Color(0xFF332054),
                shape = RoundedCornerShape(14.dp)
            )
        }
    }
}

@Composable
private fun LgSleekRemoteLayout(
    onKeyPress: (RemoteKey) -> Unit,
    onAppLaunch: (TvApp) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier =
        modifier
            .widthIn(max = 296.dp)
            .fillMaxWidth(),
        shape = RoundedCornerShape(48.dp),
        color = Color(0xFF1A1E24),
        border = BorderStroke(1.dp, Color(0xFF3D4552))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 22.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                PowerButton(Color(0xFFD32F2F), Modifier.size(50.dp)) {
                    onKeyPress(RemoteKey.POWER)
                }
                KeyButton(
                    "Mute",
                    Color(0xFF2A313C),
                    Modifier.size(width = 76.dp, height = 48.dp),
                    RoundedCornerShape(24.dp)
                ) {
                    onKeyPress(RemoteKey.MUTE)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                VerticalRocker(
                    label = "VOL",
                    containerColor = Color(0xFF2A313C),
                    upDescription = "Volume up",
                    downDescription = "Volume down",
                    onUp = { onKeyPress(RemoteKey.VOLUME_UP) }
                ) { onKeyPress(RemoteKey.VOLUME_DOWN) }
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    KeyButton(
                        "Home",
                        Color(0xFF2A313C),
                        Modifier.size(width = 74.dp, height = 48.dp),
                        RoundedCornerShape(16.dp)
                    ) {
                        onKeyPress(RemoteKey.HOME)
                    }
                    KeyButton(
                        "Back",
                        Color(0xFF2A313C),
                        Modifier.size(width = 74.dp, height = 48.dp),
                        RoundedCornerShape(16.dp)
                    ) {
                        onKeyPress(RemoteKey.BACK)
                    }
                }
                VerticalRocker(
                    label = "CH",
                    containerColor = Color(0xFF2A313C),
                    upDescription = "Channel up",
                    downDescription = "Channel down",
                    onUp = { onKeyPress(RemoteKey.CHANNEL_UP) }
                ) { onKeyPress(RemoteKey.CHANNEL_DOWN) }
            }

            CircularDPad(
                ringColor = Color(0xFF282F3A),
                okColor = Color(0xFFAD1457),
                ringSize = 204.dp,
                onKeyPress = onKeyPress
            )

            AppShortcutsGrid(
                onAppLaunch = onAppLaunch,
                buttonColor = Color(0xFF282F3A),
                shape = RoundedCornerShape(12.dp)
            )
        }
    }
}

@Composable
private fun AndroidTvPillRemoteLayout(
    onKeyPress: (RemoteKey) -> Unit,
    onAppLaunch: (TvApp) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier =
        modifier
            .widthIn(max = 286.dp)
            .fillMaxWidth(),
        shape = RoundedCornerShape(60.dp),
        color = Color(0xFFE9ECF1),
        border = BorderStroke(1.5.dp, Color(0xFFCFD6E2))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 22.dp, vertical = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            CircularDPad(
                ringColor = Color(0xFFF7F9FC),
                okColor = Color(0xFFDDE3EE),
                ringSize = 192.dp,
                contentColor = Color(0xFF1E242E),
                borderColor = Color(0xFFCDD5E1),
                onKeyPress = onKeyPress
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                LightKeyButton("Back", Modifier.size(width = 86.dp, height = 48.dp), CircleShape) {
                    onKeyPress(RemoteKey.BACK)
                }
                LightKeyButton("Home", Modifier.size(width = 86.dp, height = 48.dp), CircleShape) {
                    onKeyPress(RemoteKey.HOME)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                PowerButton(Color(0xFFC62828), Modifier.size(50.dp)) {
                    onKeyPress(RemoteKey.POWER)
                }
                LightKeyButton("Mute", Modifier.size(width = 78.dp, height = 48.dp), RoundedCornerShape(24.dp)) {
                    onKeyPress(RemoteKey.MUTE)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                LightVerticalRocker(
                    label = "VOL",
                    upDescription = "Volume up",
                    downDescription = "Volume down",
                    onUp = { onKeyPress(RemoteKey.VOLUME_UP) }
                ) { onKeyPress(RemoteKey.VOLUME_DOWN) }
                LightVerticalRocker(
                    label = "CH",
                    upDescription = "Channel up",
                    downDescription = "Channel down",
                    onUp = { onKeyPress(RemoteKey.CHANNEL_UP) }
                ) { onKeyPress(RemoteKey.CHANNEL_DOWN) }
            }

            AppShortcutsGrid(
                onAppLaunch = onAppLaunch,
                buttonColor = Color(0xFFFFFFFF),
                shape = RoundedCornerShape(14.dp),
                isLightSurface = true
            )
        }
    }
}

@Composable
private fun CircularDPad(
    ringColor: Color,
    okColor: Color,
    ringSize: Dp = 196.dp,
    contentColor: Color = Color.White,
    borderColor: Color = Color(0xFF3E4858),
    onKeyPress: (RemoteKey) -> Unit
) {
    Box(
        modifier =
        Modifier
            .size(ringSize)
            .background(ringColor, CircleShape)
            .border(1.dp, borderColor, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        ChevronButton(
            direction = ChevronDirection.UP,
            containerColor = Color.Transparent,
            contentColor = contentColor,
            modifier =
            Modifier
                .align(Alignment.TopCenter)
                .padding(top = 6.dp)
                .size(width = 72.dp, height = 52.dp),
            shape = CircleShape
        ) { onKeyPress(RemoteKey.UP) }
        ChevronButton(
            direction = ChevronDirection.DOWN,
            containerColor = Color.Transparent,
            contentColor = contentColor,
            modifier =
            Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 6.dp)
                .size(width = 72.dp, height = 52.dp),
            shape = CircleShape
        ) { onKeyPress(RemoteKey.DOWN) }
        ChevronButton(
            direction = ChevronDirection.LEFT,
            containerColor = Color.Transparent,
            contentColor = contentColor,
            modifier =
            Modifier
                .align(Alignment.CenterStart)
                .padding(start = 6.dp)
                .size(width = 52.dp, height = 72.dp),
            shape = CircleShape
        ) { onKeyPress(RemoteKey.LEFT) }
        ChevronButton(
            direction = ChevronDirection.RIGHT,
            containerColor = Color.Transparent,
            contentColor = contentColor,
            modifier =
            Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 6.dp)
                .size(width = 52.dp, height = 72.dp),
            shape = CircleShape
        ) { onKeyPress(RemoteKey.RIGHT) }
        KeyButton(
            label = "OK",
            containerColor = okColor,
            contentColor = contentColor,
            modifier = Modifier.size(68.dp),
            shape = CircleShape
        ) { onKeyPress(RemoteKey.OK) }
    }
}

@Composable
private fun VerticalRocker(
    label: String,
    containerColor: Color,
    upDescription: String,
    downDescription: String,
    onUp: () -> Unit,
    onDown: () -> Unit
) {
    Column(
        modifier =
        Modifier
            .background(containerColor, RoundedCornerShape(28.dp))
            .padding(vertical = 4.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        KeyButton(
            label = "+",
            containerColor = Color.Transparent,
            modifier =
            Modifier
                .size(width = 62.dp, height = 48.dp)
                .semantics { contentDescription = upDescription },
            shape = CircleShape,
            onClick = onUp
        )
        Text(text = label, color = Color(0xFFB0BAC9), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        KeyButton(
            label = "−",
            containerColor = Color.Transparent,
            modifier =
            Modifier
                .size(width = 62.dp, height = 48.dp)
                .semantics { contentDescription = downDescription },
            shape = CircleShape,
            onClick = onDown
        )
    }
}

@Composable
private fun LightVerticalRocker(
    label: String,
    upDescription: String,
    downDescription: String,
    onUp: () -> Unit,
    onDown: () -> Unit
) {
    Column(
        modifier =
        Modifier
            .background(Color(0xFFFFFFFF), RoundedCornerShape(28.dp))
            .border(1.dp, Color(0xFFD5DCE8), RoundedCornerShape(28.dp))
            .padding(vertical = 4.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        KeyButton(
            label = "+",
            containerColor = Color.Transparent,
            modifier =
            Modifier
                .size(width = 62.dp, height = 48.dp)
                .semantics { contentDescription = upDescription },
            shape = CircleShape,
            contentColor = Color(0xFF1E242E),
            onClick = onUp
        )
        Text(text = label, color = Color(0xFF4B5565), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        KeyButton(
            label = "−",
            containerColor = Color.Transparent,
            modifier =
            Modifier
                .size(width = 62.dp, height = 48.dp)
                .semantics { contentDescription = downDescription },
            shape = CircleShape,
            contentColor = Color(0xFF1E242E),
            onClick = onDown
        )
    }
}

@Composable
private fun ChevronButton(
    direction: ChevronDirection,
    containerColor: Color,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(14.dp),
    contentColor: Color = Color.White,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        label = "chevronPressScale"
    )
    Button(
        onClick = onClick,
        interactionSource = interactionSource,
        modifier =
        modifier
            .semantics { contentDescription = direction.label }
            .scale(scale),
        shape = shape,
        contentPadding = PaddingValues(0.dp),
        colors =
        ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor
        )
    ) {
        Canvas(modifier = Modifier.size(16.dp)) {
            val w = size.width
            val h = size.height
            val path =
                Path().apply {
                    when (direction) {
                        ChevronDirection.UP -> {
                            moveTo(w * 0.15f, h * 0.68f)
                            lineTo(w * 0.50f, h * 0.30f)
                            lineTo(w * 0.85f, h * 0.68f)
                        }
                        ChevronDirection.DOWN -> {
                            moveTo(w * 0.15f, h * 0.32f)
                            lineTo(w * 0.50f, h * 0.70f)
                            lineTo(w * 0.85f, h * 0.32f)
                        }
                        ChevronDirection.LEFT -> {
                            moveTo(w * 0.68f, h * 0.15f)
                            lineTo(w * 0.30f, h * 0.50f)
                            lineTo(w * 0.68f, h * 0.85f)
                        }
                        ChevronDirection.RIGHT -> {
                            moveTo(w * 0.32f, h * 0.15f)
                            lineTo(w * 0.70f, h * 0.50f)
                            lineTo(w * 0.32f, h * 0.85f)
                        }
                    }
                }
            drawPath(
                path = path,
                color = contentColor,
                style =
                Stroke(
                    width = 2.6.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )
        }
    }
}

@Composable
private fun PowerButton(containerColor: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = modifier.semantics { contentDescription = "Power" },
        shape = CircleShape,
        contentPadding = PaddingValues(0.dp),
        colors =
        ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = Color.White
        )
    ) {
        Canvas(modifier = Modifier.size(20.dp)) {
            val strokeWidth = 2.4.dp.toPx()
            val inset = strokeWidth / 2f
            drawArc(
                color = Color.White,
                startAngle = -55f,
                sweepAngle = 290f,
                useCenter = false,
                topLeft = Offset(inset, inset + 1.dp.toPx()),
                size = Size(size.width - strokeWidth, size.height - strokeWidth),
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
            drawLine(
                color = Color.White,
                start = Offset(size.width / 2f, inset),
                end = Offset(size.width / 2f, size.height / 2f),
                strokeWidth = strokeWidth,
                cap = StrokeCap.Round
            )
        }
    }
}

@Composable
private fun LightKeyButton(
    label: String,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(14.dp),
    onClick: () -> Unit
) {
    KeyButton(
        label = label,
        containerColor = Color(0xFFFFFFFF),
        modifier = modifier,
        shape = shape,
        contentColor = Color(0xFF1E242E),
        border = BorderStroke(1.dp, Color(0xFFD5DCE8)),
        onClick = onClick
    )
}

@Composable
private fun KeyButton(
    label: String,
    containerColor: Color,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(14.dp),
    contentColor: Color = Color.White,
    border: BorderStroke? = null,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        label = "keyPressScale"
    )
    Button(
        onClick = onClick,
        interactionSource = interactionSource,
        modifier =
        modifier
            .height(54.dp)
            .scale(scale),
        shape = shape,
        border = border,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
        colors =
        ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor
        )
    ) {
        Text(text = label, fontSize = 15.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun AppShortcutsGrid(
    onAppLaunch: (TvApp) -> Unit,
    buttonColor: Color,
    shape: Shape = RoundedCornerShape(12.dp),
    isLightSurface: Boolean = false
) {
    val netflixColor = if (isLightSurface) Color(0xFFB8121B) else Color(0xFFFF5259)
    val youtubeColor = if (isLightSurface) Color(0xFFC62828) else Color(0xFFFF6B6B)
    val primeColor = if (isLightSurface) Color(0xFF006D9E) else Color(0xFF33C4F5)
    val disneyColor = if (isLightSurface) Color(0xFF124E96) else Color(0xFF7CB9FF)
    val border = if (isLightSurface) BorderStroke(1.dp, Color(0xFFD5DCE8)) else null

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AppShortcutButton(TvApp.NETFLIX, netflixColor, buttonColor, shape, border, Modifier.weight(1f), onAppLaunch)
            AppShortcutButton(TvApp.YOUTUBE, youtubeColor, buttonColor, shape, border, Modifier.weight(1f), onAppLaunch)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AppShortcutButton(
                TvApp.PRIME_VIDEO,
                primeColor,
                buttonColor,
                shape,
                border,
                Modifier.weight(1f),
                onAppLaunch
            )
            AppShortcutButton(
                TvApp.DISNEY_PLUS,
                disneyColor,
                buttonColor,
                shape,
                border,
                Modifier.weight(1f),
                onAppLaunch
            )
        }
    }
}

@Composable
private fun AppShortcutButton(
    app: TvApp,
    accentColor: Color,
    containerColor: Color,
    shape: Shape,
    border: BorderStroke?,
    modifier: Modifier = Modifier,
    onClick: (TvApp) -> Unit
) {
    Button(
        onClick = { onClick(app) },
        modifier = modifier.height(48.dp),
        shape = shape,
        border = border,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
        colors =
        ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = accentColor
        )
    ) {
        Text(
            text = app.label,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}
