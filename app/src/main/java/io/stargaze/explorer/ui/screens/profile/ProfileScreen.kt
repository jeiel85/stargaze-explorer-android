package io.stargaze.explorer.ui.screens.profile

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import io.stargaze.explorer.notify.StargazeNotifier
import io.stargaze.explorer.ui.theme.*
import io.stargaze.explorer.ui.viewmodel.MainViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private const val MIN_ALERT_HOUR = 18
private const val MAX_ALERT_HOUR = 23
private const val MAX_NICKNAME_LENGTH = 20

// What to do once the notification permission question has been answered.
private const val ACTION_ENABLE_ALERT = "alert"
private const val ACTION_SHOW_NOW = "now"
private const val ACTION_EVENT_PREFIX = "event:"

@Composable
fun ProfileScreen(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val profile by viewModel.userProfile.collectAsState()
    val logs by viewModel.allLogs.collectAsState()
    val isAlertOn by viewModel.isAlertEnabled.collectAsState()
    val alertHour by viewModel.selectedAlertHour.collectAsState()
    val currentPlaceName by viewModel.currentLocationName.collectAsState()
    val events by viewModel.astronomicalEvents.collectAsState()

    var showEditProfile by rememberSaveable { mutableStateOf(false) }
    var editNickname by rememberSaveable { mutableStateOf("") }
    var editAvatarKey by rememberSaveable { mutableStateOf("nebula") }
    var pendingAction by rememberSaveable { mutableStateOf<String?>(null) }
    var showNotificationSettingsDialog by rememberSaveable { mutableStateOf(false) }

    fun runNotificationAction(action: String) {
        when {
            action == ACTION_ENABLE_ALERT -> viewModel.setAlertEnabled(true)
            action == ACTION_SHOW_NOW -> {
                val shown = viewModel.notifyCurrentConditions()
                val text = if (shown) {
                    "지금 하늘 상태를 알림으로 표시했습니다."
                } else {
                    "날씨를 아직 불러오지 못해 알림을 만들지 못했습니다."
                }
                Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
            }
            action.startsWith(ACTION_EVENT_PREFIX) -> {
                val scheduled = viewModel.setEventSubscribed(action.removePrefix(ACTION_EVENT_PREFIX), true)
                if (!scheduled) {
                    Toast.makeText(context, "알림 시각이 이미 지나 예약하지 못했습니다.", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ ->
        val action = pendingAction
        pendingAction = null
        if (action != null) {
            if (StargazeNotifier.canPost(context)) {
                runNotificationAction(action)
            } else {
                showNotificationSettingsDialog = true
            }
        }
    }

    // Notifications are asked for at the moment the user turns on something that needs them,
    // never together with the location request at first launch.
    fun withNotifications(action: String) {
        val needsRuntimePermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        when {
            StargazeNotifier.canPost(context) -> runNotificationAction(action)
            needsRuntimePermission -> {
                pendingAction = action
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            else -> showNotificationSettingsDialog = true
        }
    }

    BackHandler(enabled = showEditProfile) { showEditProfile = false }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(DeepSpaceBlack)
    ) {
        LazyColumn(
            contentPadding = PaddingValues(top = 45.dp, bottom = 100.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp)
        ) {
            item {
                Column {
                    Text(
                        text = "관측 알림 & 프로필",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = StarWhite
                    )
                    Text(
                        text = "프로필과 알림 설정은 이 기기에 저장됩니다",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }

            // 1. Profile card with badges computed from the journal
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = CosmicDarkBlue),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, Color(0x11FFFFFF), RoundedCornerShape(16.dp))
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Box(
                                    modifier = Modifier
                                        .size(60.dp)
                                        .clip(CircleShape)
                                        .background(CosmicSlate),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = avatarIcon(profile.avatar),
                                        contentDescription = null,
                                        tint = CosmicCyan,
                                        modifier = Modifier.size(36.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(16.dp))
                                Column {
                                    Text(
                                        text = profile.nickname,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = StarWhite
                                    )
                                    Text(
                                        text = profile.title,
                                        fontSize = 12.sp,
                                        color = CosmicCyan,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            IconButton(
                                onClick = {
                                    editNickname = profile.nickname
                                    editAvatarKey = profile.avatar
                                    showEditProfile = true
                                },
                                modifier = Modifier
                                    .background(CosmicSlate, CircleShape)
                                    .testTag("edit_profile_button")
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = "프로필 편집", tint = StarWhite, modifier = Modifier.size(18.dp))
                            }
                        }

                        Spacer(modifier = Modifier.height(18.dp))
                        HorizontalDivider(color = Color(0x0aFFFFFF))
                        Spacer(modifier = Modifier.height(12.dp))

                        val loggedCount = logs.size
                        Text(
                            text = "나의 관측 기록 배지",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = StarlightGold
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            BadgeTag(
                                title = "첫 관측 기록",
                                isUnlocked = loggedCount > 0,
                                modifier = Modifier.weight(1f)
                            )
                            BadgeTag(
                                title = "기록 3개",
                                isUnlocked = loggedCount >= 3,
                                modifier = Modifier.weight(1f)
                            )
                            val hasAnbandegiLog = logs.any { it.location.contains("안반데기") || it.location.contains("강릉") }
                            BadgeTag(
                                title = "안반데기 관측",
                                isUnlocked = hasAnbandegiLog,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // 2. Nightly clear-sky reminder (WorkManager)
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = CosmicDarkBlue),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, Color(0x11FFFFFF), RoundedCornerShape(16.dp))
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text(
                            text = "맑은 밤 알림",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = CosmicCyan
                        )
                        Text(
                            text = "켜 두면 매일 정한 시각 무렵에 마지막으로 본 위치의 구름량을 Open-Meteo에서 확인하고, " +
                                "구름이 30% 이하일 때만 알림을 보냅니다. 기기 절전 상태에 따라 늦어질 수 있고, " +
                                "인터넷이 없거나 날씨를 받지 못한 날은 보내지 않습니다.",
                            fontSize = 11.sp,
                            color = TextSecondary,
                            lineHeight = 16.sp
                        )

                        Spacer(modifier = Modifier.height(16.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("맑은 밤에 알림 받기", fontSize = 14.sp, color = StarWhite, fontWeight = FontWeight.Bold)
                                Text("확인할 위치: $currentPlaceName", fontSize = 11.sp, color = TextSecondary)
                            }
                            Switch(
                                checked = isAlertOn,
                                onCheckedChange = { wantOn ->
                                    if (wantOn) withNotifications(ACTION_ENABLE_ALERT) else viewModel.setAlertEnabled(false)
                                },
                                colors = SwitchDefaults.colors(checkedThumbColor = CosmicCyan, checkedTrackColor = CosmicSlate),
                                modifier = Modifier.testTag("night_alert_switch")
                            )
                        }

                        AnimatedVisibility(visible = isAlertOn) {
                            Column(modifier = Modifier.padding(top = 16.dp)) {
                                val savedHour = alertHour.coerceIn(MIN_ALERT_HOUR, MAX_ALERT_HOUR)
                                // The schedule is rebuilt once when the thumb is released, not on every tick.
                                var sliderHour by remember(savedHour) { mutableStateOf(savedHour.toFloat()) }
                                Text(
                                    text = "확인 시각: 매일 ${sliderHour.roundToInt()}시 무렵",
                                    fontSize = 12.sp,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                                Slider(
                                    value = sliderHour,
                                    onValueChange = { sliderHour = it },
                                    onValueChangeFinished = { viewModel.setAlertHour(sliderHour.roundToInt()) },
                                    valueRange = MIN_ALERT_HOUR.toFloat()..MAX_ALERT_HOUR.toFloat(),
                                    steps = MAX_ALERT_HOUR - MIN_ALERT_HOUR - 1,
                                    colors = SliderDefaults.colors(thumbColor = CosmicCyan, activeTrackColor = CosmicCyan),
                                    modifier = Modifier.testTag("night_alert_hour_slider")
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedButton(
                            onClick = { withNotifications(ACTION_SHOW_NOW) },
                            border = BorderStroke(1.dp, CosmicCyan.copy(alpha = 0.4f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = CosmicCyan),
                            modifier = Modifier.fillMaxWidth().testTag("show_conditions_now_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("지금 하늘 상태를 알림으로 보기", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // 3. Upcoming meteor shower peaks with a reminder on the evening before
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = CosmicDarkBlue),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, Color(0x11FFFFFF), RoundedCornerShape(16.dp))
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text(
                            text = "다가오는 유성우",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = StarlightGold
                        )
                        Text(
                            text = "주요 유성우 7개의 앞으로 1년 극대 시각입니다. 국제유성기구(IMO) 유성우 달력의 태양황경 값으로 " +
                                "기기에서 계산한 예측이며, 실제 극대는 몇 시간씩 다를 수 있습니다. 일식·월식 같은 다른 천문 현상은 다루지 않습니다.",
                            fontSize = 11.sp,
                            color = TextSecondary,
                            lineHeight = 16.sp
                        )

                        Spacer(modifier = Modifier.height(16.dp))

                        val reminderFormat = remember { SimpleDateFormat("M월 d일 H시", Locale.KOREAN) }
                        events.forEach { event ->
                            val reminderPassed = event.reminderMillis <= System.currentTimeMillis()
                            Card(
                                colors = CardDefaults.cardColors(containerColor = CosmicSlate),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 5.dp)
                                    .border(1.dp, if (event.isSubscribed) CosmicCyan.copy(alpha = 0.3f) else Color.Transparent, RoundedCornerShape(12.dp))
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = event.title,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = StarWhite
                                        )
                                        if (event.isThisMonth) {
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Surface(
                                                color = CosmicCyan.copy(alpha = 0.2f),
                                                shape = RoundedCornerShape(4.dp),
                                                border = BorderStroke(0.5.dp, CosmicCyan.copy(alpha = 0.6f))
                                            ) {
                                                Text(
                                                    text = "이번 달",
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = CosmicCyan,
                                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = event.date,
                                        fontSize = 11.sp,
                                        color = CosmicCyan,
                                        fontWeight = FontWeight.Bold
                                    )

                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = event.description,
                                        fontSize = 11.sp,
                                        color = TextSecondary,
                                        lineHeight = 15.sp
                                    )

                                    Spacer(modifier = Modifier.height(10.dp))
                                    Button(
                                        onClick = {
                                            if (event.isSubscribed) {
                                                viewModel.setEventSubscribed(event.key, false)
                                            } else {
                                                withNotifications(ACTION_EVENT_PREFIX + event.key)
                                            }
                                        },
                                        enabled = event.isSubscribed || !reminderPassed,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (event.isSubscribed) Color(0xFF135A3F) else Color(0x15FFFFFF),
                                            contentColor = if (event.isSubscribed) StarWhite else CosmicCyan
                                        ),
                                        shape = RoundedCornerShape(8.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp).testTag("event_reminder_button")
                                    ) {
                                        Icon(
                                            imageVector = if (event.isSubscribed) Icons.Default.CheckCircle else Icons.Default.AddAlert,
                                            contentDescription = null,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        val reminderText = reminderFormat.format(Date(event.reminderMillis))
                                        Text(
                                            text = when {
                                                event.isSubscribed -> "$reminderText 알림 예약됨 · 눌러서 취소"
                                                reminderPassed -> "알림 시각이 지났습니다"
                                                else -> "$reminderText 알림 받기"
                                            },
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Edit profile overlay
        if (showEditProfile) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable { showEditProfile = false }
                    .background(Color.Black.copy(alpha = 0.6f))
            ) {
                Surface(
                    color = CosmicDarkBlue,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.Center)
                        .padding(24.dp)
                        .imePadding()
                        .clickable(enabled = false) {}
                ) {
                    Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("프로필 편집", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = StarWhite)
                            IconButton(onClick = { showEditProfile = false }) {
                                Icon(Icons.Default.Close, contentDescription = "닫기", tint = StarWhite)
                            }
                        }

                        Column {
                            Text("닉네임", fontSize = 12.sp, color = TextSecondary)
                            Spacer(modifier = Modifier.height(6.dp))
                            OutlinedTextField(
                                value = editNickname,
                                onValueChange = { editNickname = it.take(MAX_NICKNAME_LENGTH) },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(focusedTextColor = StarWhite, unfocusedTextColor = StarWhite),
                                modifier = Modifier.fillMaxWidth().testTag("profile_nickname_field")
                            )
                        }

                        Column {
                            Text("프로필 아이콘", fontSize = 12.sp, color = TextSecondary)
                            Spacer(modifier = Modifier.height(6.dp))
                            val avatarOptions = listOf("nebula" to "성운", "comet" to "혜성", "supernova" to "초신성")
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                avatarOptions.forEach { (avatar, text) ->
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { editAvatarKey = avatar }
                                            .background(if (editAvatarKey == avatar) CosmicCyan else CosmicSlate)
                                            .padding(10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Icon(
                                                imageVector = avatarIcon(avatar),
                                                contentDescription = null,
                                                tint = if (editAvatarKey == avatar) DeepSpaceBlack else StarWhite,
                                                modifier = Modifier.size(24.dp)
                                            )
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(text, fontSize = 11.sp, color = if (editAvatarKey == avatar) DeepSpaceBlack else StarWhite, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }

                        Text(
                            text = "로그인이나 계정은 없습니다. 닉네임은 이 기기에만 저장되어 내 관측 기록과 명소 후기에 표시됩니다.",
                            fontSize = 11.sp,
                            color = TextSecondary,
                            lineHeight = 16.sp
                        )

                        Button(
                            onClick = {
                                if (editNickname.trim().isEmpty()) {
                                    Toast.makeText(context, "닉네임을 입력해 주세요.", Toast.LENGTH_SHORT).show()
                                    return@Button
                                }
                                viewModel.saveProfile(editNickname, editAvatarKey)
                                showEditProfile = false
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = CosmicCyan),
                            modifier = Modifier.fillMaxWidth().testTag("save_profile_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("저장", color = DeepSpaceBlack, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    if (showNotificationSettingsDialog) {
        AlertDialog(
            onDismissRequest = { showNotificationSettingsDialog = false },
            containerColor = CosmicDarkBlue,
            title = { Text("알림이 꺼져 있습니다", color = StarWhite, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "이 앱의 알림 권한이 없어 알림을 켜지 못했습니다. 알림 설정에서 허용한 뒤 다시 시도해 주세요.",
                    color = TextPrimary
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showNotificationSettingsDialog = false
                    openNotificationSettings(context)
                }) { Text("알림 설정 열기", color = CosmicCyan) }
            },
            dismissButton = {
                TextButton(onClick = { showNotificationSettingsDialog = false }) { Text("닫기", color = TextSecondary) }
            }
        )
    }
}

private fun openNotificationSettings(context: Context) {
    val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    } else {
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
    }
    context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

private fun avatarIcon(avatar: String): ImageVector {
    return when (avatar) {
        "comet" -> Icons.Default.TravelExplore
        "nebula" -> Icons.Default.SettingsBrightness
        "supernova" -> Icons.Default.BlurCircular
        else -> Icons.Default.TagFaces
    }
}

@Composable
fun BadgeTag(
    title: String,
    isUnlocked: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        color = if (isUnlocked) CosmicSlate else Color(0x05FFFFFF),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, if (isUnlocked) CosmicCyan.copy(alpha = 0.5f) else Color(0x05FFFFFF)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = title,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = if (isUnlocked) StarWhite else TextSecondary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = if (isUnlocked) "달성" else "미달성",
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = if (isUnlocked) CosmicCyan else TextSecondary
            )
        }
    }
}
