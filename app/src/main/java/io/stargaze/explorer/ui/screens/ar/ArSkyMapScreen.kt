package io.stargaze.explorer.ui.screens.ar

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.stargaze.explorer.data.model.Constellation
import io.stargaze.explorer.ui.theme.*
import io.stargaze.explorer.ui.viewmodel.MainViewModel
import io.stargaze.explorer.ui.viewmodel.WeatherStatus
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.isGranted
import com.google.accompanist.permissions.rememberPermissionState
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

// The chart was laid out in raw pixels for a ~2.6x screen. Everything is scaled by
// density / CHART_REFERENCE_DENSITY so it has the same physical size on every screen.
private const val CHART_REFERENCE_DENSITY = 2.6f
private const val CHART_SPREAD = 600f
private val TAP_TARGET_SIZE = 96.dp

@OptIn(ExperimentalPermissionsApi::class)
@Composable
fun ArSkyMapScreen(
    viewModel: MainViewModel,
    onNavigateToJournal: (String) -> Unit, // passes the selected constellation name to auto-populate form!
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val currentPlaceIndex by viewModel.selectedLocationIndex.collectAsState()
    val placeName by viewModel.currentLocationName.collectAsState()
    val weatherData by viewModel.currentWeatherData.collectAsState()
    val weatherStatus by viewModel.weatherStatus.collectAsState()
    val tipText by viewModel.recommendationTip.collectAsState()
    val isLoadingTip by viewModel.isLoadingTip.collectAsState()
    
    val isArOn by viewModel.isArCameraOn.collectAsState()
    val dragX by viewModel.skyMapDragX.collectAsState()
    val dragY by viewModel.skyMapDragY.collectAsState()

    var showPlaceSelector by rememberSaveable { mutableStateOf(false) }
    var selectedConstellationName by rememberSaveable { mutableStateOf<String?>(null) }
    val selectedConstellation = Constellation.ALL.firstOrNull { it.name == selectedConstellationName }
    var tipExpanded by rememberSaveable { mutableStateOf(false) }
    var showCameraDeniedDialog by rememberSaveable { mutableStateOf(false) }

    // A denied request (including "don't ask again", where the system shows nothing)
    // ends in a dialog that leads to the app's settings instead of a dead button.
    val cameraPermissionState = rememberPermissionState(Manifest.permission.CAMERA) { granted ->
        if (granted) {
            viewModel.isArCameraOn.value = true
        } else {
            showCameraDeniedDialog = true
        }
    }

    // Back closes whatever is open on top of the chart before leaving the app.
    BackHandler(enabled = showPlaceSelector) { showPlaceSelector = false }
    BackHandler(enabled = selectedConstellation != null) { selectedConstellationName = null }

    Box(modifier = modifier.fillMaxSize().background(DeepSpaceBlack)) {
        
        // 1. Background: camera picture (decoration only, the chart is not aligned to it) or gradient
        if (isArOn && cameraPermissionState.status.isGranted) {
            CameraPreview(modifier = Modifier.fillMaxSize())
            // Semi-transparent blue scrim overlay to make starry grid clearly legible
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(listOf(Color(0x7703030F), Color(0x990C0D21))))
            )
        } else {
            // High-fidelity nebulous background using color gradients
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(NebulaDeepPurple, DeepSpaceBlack),
                            center = Offset(300f, 400f),
                            radius = 1200f
                        )
                    )
            )
        }

        // 2. Interactive Interactive Celestial Sky-Map (Custom Canvas)
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        viewModel.skyMapDragX.value += dragAmount.x
                        viewModel.skyMapDragY.value += dragAmount.y
                    }
                }
        ) {
            val textMeasurer = rememberTextMeasurer()
            
            val density = androidx.compose.ui.platform.LocalDensity.current
            val screenWidthPx = with(density) { maxWidth.toPx() }
            val screenHeightPx = with(density) { maxHeight.toPx() }
            val centerX = screenWidthPx / 2f + dragX
            val centerY = screenHeightPx / 2f + dragY
            val chartScale = density.density / CHART_REFERENCE_DENSITY
            val tapTargetHalfPx = with(density) { TAP_TARGET_SIZE.toPx() } / 2f

            Canvas(modifier = Modifier.fillMaxSize()) {

                // Draw starry space grid lines (RA & Declination coordinates)
                val gridColor = Color(0x224FF3FF)
                // Concentric circles
                drawCircle(color = gridColor, radius = 200f * chartScale, center = Offset(centerX, centerY), style = androidx.compose.ui.graphics.drawscope.Stroke(1f))
                drawCircle(color = gridColor, radius = 400f * chartScale, center = Offset(centerX, centerY), style = androidx.compose.ui.graphics.drawscope.Stroke(1.5f))
                drawCircle(color = gridColor, radius = 600f * chartScale, center = Offset(centerX, centerY), style = androidx.compose.ui.graphics.drawscope.Stroke(1f))
                drawCircle(color = gridColor, radius = 800f * chartScale, center = Offset(centerX, centerY), style = androidx.compose.ui.graphics.drawscope.Stroke(0.5f))

                // Radial coordinate lines
                for (angle in 0 until 360 step 45) {
                    val angleRad = Math.toRadians(angle.toDouble())
                    val endX = centerX + 1000f * chartScale * cos(angleRad).toFloat()
                    val endY = centerY + 1000f * chartScale * sin(angleRad).toFloat()
                    drawLine(color = gridColor, start = Offset(centerX, centerY), end = Offset(endX, endY), strokeWidth = 1f)
                }

                // PLOT CONSTELLATIONS
                Constellation.ALL.forEach { constellation ->
                    val constX = centerX + constellation.xOffset * CHART_SPREAD * chartScale
                    val constY = centerY + constellation.yOffset * CHART_SPREAD * chartScale

                    val lineColor = if (selectedConstellation == constellation) CosmicCyan else Color(0x55FFFFFF)
                    val strokeW = if (selectedConstellation == constellation) 3.dp.toPx() else 1.5.dp.toPx()

                    val figure = constellationFigure(constellation.name)
                    val starPositions = figure.stars.map {
                        Offset(constX + it.x * chartScale, constY + it.y * chartScale)
                    }

                    // Only the listed star pairs are joined; an open figure stays open.
                    figure.lines.forEach { (from, to) ->
                        drawLine(
                            color = lineColor,
                            start = starPositions[from],
                            end = starPositions[to],
                            strokeWidth = strokeW
                        )
                    }

                    // Render individual glowing star points
                    starPositions.forEachIndexed { idx, pos ->
                        val radius = if (idx == 0) 7.dp.toPx() else 4.dp.toPx()
                        val starColor = if (idx == 0) StarlightGold else StarWhite
                        
                        // Outer glow
                        drawCircle(
                            color = starColor.copy(alpha = 0.4f),
                            radius = radius * 2.5f,
                            center = pos
                        )
                        // Star center Core
                        drawCircle(
                            color = starColor,
                            radius = radius,
                            center = pos
                        )
                    }

                    // Render text label above primary star
                    if (starPositions.isNotEmpty()) {
                        val textPos = starPositions.first()
                        val textStyle = TextStyle(
                            color = StarWhite,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            shadow = Shadow(color = Color.Black, blurRadius = 8f)
                        )
                        drawText(
                            textMeasurer = textMeasurer,
                            text = constellation.name,
                            style = textStyle,
                            topLeft = Offset(textPos.x - 40f * chartScale, textPos.y - 45f * chartScale)
                        )
                    }
                }
            }
            
            // Tap targets, centred on the same pixel position the figure is drawn at.
            Constellation.ALL.forEach { constellation ->
                val constX = centerX + constellation.xOffset * CHART_SPREAD * chartScale
                val constY = centerY + constellation.yOffset * CHART_SPREAD * chartScale
                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                (constX - tapTargetHalfPx).roundToInt(),
                                (constY - tapTargetHalfPx).roundToInt()
                            )
                        }
                        .size(TAP_TARGET_SIZE)
                        .clip(CircleShape)
                        .clickable(onClickLabel = "${constellation.name} 설명 보기") {
                            selectedConstellationName = constellation.name
                        }
                )
            }
        }

        // 3. Header Toolbar: Location dropdown & Weather panel
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 45.dp, start = 16.dp, end = 16.dp)
        ) {
            Surface(
                color = CardBackground,
                shape = RoundedCornerShape(16.dp),
                shadowElevation = 8.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .weight(1f)
                                .clickable { showPlaceSelector = !showPlaceSelector }
                        ) {
                            Icon(Icons.Default.LocationOn, contentDescription = "Location", tint = CosmicCyan, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = placeName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = StarWhite,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Icon(Icons.Default.ArrowDropDown, contentDescription = "Expand", tint = StarWhite)
                        }
                    }

                    // Embedded Weather overview!
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        weatherData?.let { data ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Cloud, contentDescription = "Cloudiness", tint = TextSecondary, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "구름 ${data.cloudCover.toInt()}%",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextPrimary
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Icon(Icons.Default.DeviceThermostat, contentDescription = "Temperature", tint = NebulaPink, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "${data.temperature}°C",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextPrimary
                                )
                            }
                            
                            val stargazingScore = (100 - data.cloudCover).toInt()
                            val scoreStr = when {
                                stargazingScore >= 80 -> "매우 좋음 🌠"
                                stargazingScore >= 50 -> "보통 ⭐️"
                                else -> "흐림 ☁️"
                            }
                            Text(
                                text = "관측지수 $stargazingScore% ($scoreStr)",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (stargazingScore >= 70) CosmicCyan else TextSecondary
                            )
                        } ?: when (weatherStatus) {
                            WeatherStatus.FAILED -> {
                                Text(
                                    text = "날씨를 불러오지 못했습니다. 인터넷 연결을 확인해 주세요.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = NebulaPink,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(
                                    onClick = { viewModel.retryWeather() },
                                    modifier = Modifier.testTag("weather_retry_button")
                                ) {
                                    Text("다시 시도", color = CosmicCyan, fontWeight = FontWeight.Bold)
                                }
                            }
                            WeatherStatus.NO_LOCATION -> {
                                Text(
                                    text = "위치를 알 수 없어 날씨를 표시하지 못했습니다. 위치 이름을 눌러 관측 명소를 고를 수 있습니다.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = { viewModel.retryWeather() }) {
                                    Text("다시 시도", color = CosmicCyan, fontWeight = FontWeight.Bold)
                                }
                            }
                            else -> Text(
                                text = "날씨를 불러오는 중입니다…",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                }
            }
            
            // Rule-based observing tip. Collapsed to two lines so it does not cover the chart.
            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                color = CardBackground.copy(alpha = 0.85f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClickLabel = if (tipExpanded) "안내 접기" else "안내 펼치기") { tipExpanded = !tipExpanded }
                    .testTag("observing_tip")
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = StarlightGold,
                        modifier = Modifier.size(20.dp).padding(top = 2.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    if (isLoadingTip) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = CosmicCyan, strokeWidth = 2.dp)
                    } else {
                        Text(
                            text = tipText,
                            style = MaterialTheme.typography.bodySmall,
                            color = StarWhite,
                            lineHeight = 16.sp,
                            maxLines = if (tipExpanded) Int.MAX_VALUE else 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .then(
                                    if (tipExpanded) {
                                        Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState())
                                    } else {
                                        Modifier
                                    }
                                )
                        )
                        Icon(
                            imageVector = if (tipExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = null,
                            tint = TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // Location Selector menu
        if (showPlaceSelector) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable { showPlaceSelector = false }
                    .background(Color.Black.copy(alpha = 0.4f))
            ) {
                Surface(
                    color = CosmicDarkBlue,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .padding(top = 180.dp, start = 16.dp, end = 16.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("관측 위치 선택", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = StarWhite)
                        Spacer(modifier = Modifier.height(8.dp))
                        val spots = listOf("내 GPS 위치", "강릉 안반데기 (해발 1100m)", "화악산 쌈지공원 (해발 860m)", "양평 벗고개 (터널 포인트)", "함백산 만항재 (해발 1330m)")
                        spots.forEachIndexed { index, spot ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        viewModel.changeLocation(index)
                                        showPlaceSelector = false
                                    }
                                    .padding(vertical = 12.dp, horizontal = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(spot, color = if (currentPlaceIndex == index) CosmicCyan else StarWhite, fontWeight = if (currentPlaceIndex == index) FontWeight.Bold else FontWeight.Normal)
                                if (currentPlaceIndex == index) {
                                    Icon(Icons.Default.Check, contentDescription = "Active", tint = CosmicCyan)
                                }
                            }
                            if (index < spots.size - 1) {
                                HorizontalDivider(color = Color(0x11FFFFFF))
                            }
                        }
                    }
                }
            }
        }

        // 4. Bottom controls: camera backdrop switch and recentre
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(bottom = 90.dp, start = 16.dp, end = 16.dp)
        ) {
            Text(
                text = "손으로 끌어 보는 약식 별자리 그림입니다. 기기 방향이나 실제 하늘 위치와 맞춰지지 않습니다.",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                modifier = Modifier.padding(bottom = 8.dp)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Camera backdrop switch
                FloatingActionButton(
                    onClick = {
                        if (!isArOn) {
                            if (cameraPermissionState.status.isGranted) {
                                viewModel.isArCameraOn.value = true
                            } else {
                                cameraPermissionState.launchPermissionRequest()
                            }
                        } else {
                            viewModel.isArCameraOn.value = false
                        }
                    },
                    containerColor = if (isArOn) CosmicCyan else CosmicSlate,
                    contentColor = if (isArOn) DeepSpaceBlack else StarWhite,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("camera_backdrop_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (isArOn) Icons.Default.Videocam else Icons.Default.VideocamOff,
                            contentDescription = null
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isArOn) "카메라 배경 끄기" else "카메라 배경 켜기",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                }

                // Reset Orientation Pan offsets
                IconButton(
                    onClick = {
                        viewModel.skyMapDragX.value = 0f
                        viewModel.skyMapDragY.value = 0f
                        Toast.makeText(context, "별자리 지도를 중앙으로 맞췄습니다.", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.background(CardBackground, CircleShape)
                ) {
                    Icon(Icons.Default.CenterFocusStrong, contentDescription = "Recenter", tint = StarWhite)
                }
            }
        }

        // 5. Constellation Sheet Dialog overlay when clicked!
        AnimatedVisibility(
            visible = selectedConstellation != null,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 78.dp, start = 8.dp, end = 8.dp)
        ) {
            selectedConstellation?.let { constellation ->
                Surface(
                    color = CosmicDarkBlue,
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 16.dp, bottomEnd = 16.dp),
                    border = CardDefaults.outlinedCardBorder().copy(brush = Brush.linearGradient(listOf(CosmicCyan, NebulaPink))),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = constellation.name,
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = StarWhite
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    SuggestionChip(
                                        onClick = {},
                                        label = { Text(constellation.bestSeason + "철 관측", color = StarlightGold, fontSize = 11.sp) },
                                        colors = SuggestionChipDefaults.suggestionChipColors(containerColor = CosmicSlate)
                                    )
                                }
                                Text(
                                    text = "주성(가장 밝은 별): ${constellation.brightestStar} | 약어: ${constellation.abbreviation}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                            IconButton(onClick = { selectedConstellationName = null }) {
                                Icon(Icons.Default.Close, contentDescription = "Close", tint = StarWhite)
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = constellation.description,
                            style = MaterialTheme.typography.bodyMedium,
                            color = StarWhite,
                            lineHeight = 20.sp
                        )

                        Spacer(modifier = Modifier.height(12.dp))
                        Surface(
                            color = CosmicSlate,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.AutoStories, contentDescription = "Myth", tint = StarlightGold, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("그리스 로마 신화", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = StarlightGold)
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = constellation.mythology,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextPrimary,
                                    lineHeight = 16.sp
                                )
                            }
                        }

                        // Write Journal log prompt for this specific constellation!
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            onClick = {
                                onNavigateToJournal(constellation.name)
                                selectedConstellationName = null
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = CosmicCyan),
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Edit, contentDescription = "Write log", tint = DeepSpaceBlack)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("이 별자리 관측 일지 쓰기", color = DeepSpaceBlack, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCameraDeniedDialog) {
        AlertDialog(
            onDismissRequest = { showCameraDeniedDialog = false },
            containerColor = CosmicDarkBlue,
            title = { Text("카메라 권한이 필요합니다", color = StarWhite, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "카메라 화면을 별자리 그림의 배경으로 쓰려면 카메라 권한이 필요합니다. 권한 요청 창이 뜨지 않으면 앱 설정에서 직접 허용해 주세요.",
                    color = TextPrimary
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showCameraDeniedDialog = false
                    context.startActivity(
                        Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", context.packageName, null)
                        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }) { Text("앱 설정 열기", color = CosmicCyan) }
            },
            dismissButton = {
                TextButton(onClick = { showCameraDeniedDialog = false }) { Text("닫기", color = TextSecondary) }
            }
        )
    }
}

/** A schematic figure: star positions and the pairs of stars joined by a line. */
private class ConstellationFigure(val stars: List<Offset>, val lines: List<Pair<Int, Int>>)

private fun openPath(count: Int): List<Pair<Int, Int>> = (0 until count - 1).map { it to it + 1 }

// Schematic shapes in chart units. The first star is drawn highlighted and carries the label.
private fun constellationFigure(name: String): ConstellationFigure {
    return when (name) {
        "오리온자리" -> ConstellationFigure(
            stars = listOf(
                Offset(-30f, -60f), Offset(30f, -50f), // shoulders
                Offset(-15f, -10f), Offset(0f, -10f), Offset(15f, -10f), // belt
                Offset(-25f, 50f), Offset(25f, 60f) // feet
            ),
            lines = listOf(0 to 1, 0 to 2, 1 to 4, 2 to 3, 3 to 4, 2 to 5, 4 to 6, 5 to 6)
        )
        "큰곰자리" -> ConstellationFigure(
            stars = listOf(
                Offset(-80f, 30f), Offset(-40f, 25f), Offset(-10f, 15f), // handle of the dipper
                Offset(20f, 10f), Offset(30f, -20f), Offset(70f, -25f), Offset(60f, 15f) // bowl
            ),
            lines = openPath(7) + (6 to 3)
        )
        "카시오페아자리" -> ConstellationFigure(
            stars = listOf(Offset(-70f, -20f), Offset(-35f, 20f), Offset(0f, -15f), Offset(35f, 22f), Offset(70f, -10f)),
            lines = openPath(5) // W shape
        )
        "황소자리" -> ConstellationFigure(
            stars = listOf(Offset(-50f, -40f), Offset(-10f, -10f), Offset(40f, 10f), Offset(60f, -20f), Offset(20f, -50f)),
            lines = listOf(0 to 1, 1 to 2, 2 to 3, 1 to 4) // V of the face with two horns
        )
        "사자자리" -> ConstellationFigure(
            stars = listOf(Offset(-40f, 30f), Offset(-20f, -10f), Offset(-10f, -40f), Offset(20f, -40f), Offset(30f, -10f), Offset(10f, 30f)),
            lines = openPath(6) + (5 to 0)
        )
        "백조자리" -> ConstellationFigure(
            stars = listOf(Offset(0f, -70f), Offset(0f, 30f), Offset(-60f, -10f), Offset(60f, -10f)),
            lines = listOf(0 to 1, 2 to 3) // the Northern Cross
        )
        "전갈자리" -> ConstellationFigure(
            stars = listOf(Offset(-50f, -40f), Offset(-15f, -20f), Offset(10f, 0f), Offset(25f, 30f), Offset(15f, 60f), Offset(-15f, 50f)),
            lines = openPath(6) // curved tail
        )
        else -> ConstellationFigure(
            stars = listOf(Offset(-20f, -20f), Offset(20f, -20f), Offset(20f, 20f), Offset(-20f, 20f)),
            lines = openPath(4) + (3 to 0)
        )
    }
}
