package io.stargaze.explorer.ui.screens.journal

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import io.stargaze.explorer.data.model.Constellation
import io.stargaze.explorer.data.model.ObservationLog
import io.stargaze.explorer.data.photo.JournalPhotoStore
import io.stargaze.explorer.ui.theme.*
import io.stargaze.explorer.ui.viewmodel.MainViewModel
import kotlinx.coroutines.launch

private val WEATHER_OPTIONS = listOf("맑음 🌌", "구름 조금 🌤️", "안개 자욱 🌫️", "아주 깜깜함 🌑")

@Composable
fun JournalScreen(
    viewModel: MainViewModel,
    preSelectedConstellationName: String?,
    onClearPreSelection: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var activeSubTab by rememberSaveable { mutableStateOf(0) } // 0: catalogue, 1: journal entries
    val logs by viewModel.allLogs.collectAsState()
    val currentLocationName by viewModel.currentLocationName.collectAsState()
    val hasResolvedLocation by viewModel.hasResolvedLocation.collectAsState()

    var showForm by rememberSaveable { mutableStateOf(false) }
    var editingLogId by rememberSaveable { mutableStateOf<Int?>(null) }
    var detailConstellationName by rememberSaveable { mutableStateOf<String?>(null) }
    var deleteLogId by rememberSaveable { mutableStateOf<Int?>(null) }

    // Form inputs. Saveable so a rotation or a trip to the photo picker keeps what was typed.
    var formConstellation by rememberSaveable { mutableStateOf(Constellation.ALL.first().name) }
    var formLocation by rememberSaveable { mutableStateOf("") }
    var formNotes by rememberSaveable { mutableStateOf("") }
    var formRating by rememberSaveable { mutableStateOf(5f) }
    var formWeather by rememberSaveable { mutableStateOf(WEATHER_OPTIONS.first()) }
    var formPhotoName by rememberSaveable { mutableStateOf<String?>(null) }
    // Photo value of the entry being edited; a form photo that differs from it is an unsaved draft.
    var formOriginalPhoto by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingCaptureName by rememberSaveable { mutableStateOf<String?>(null) }

    fun setFormPhoto(name: String?) {
        val previous = formPhotoName
        formPhotoName = name
        if (previous != null && previous != name && previous != formOriginalPhoto) {
            viewModel.discardPhotoFile(previous)
        }
    }

    fun closeForm(saved: Boolean) {
        if (!saved && formPhotoName != null && formPhotoName != formOriginalPhoto) {
            viewModel.discardPhotoFile(formPhotoName)
        }
        showForm = false
        editingLogId = null
        formLocation = ""
        formNotes = ""
        formRating = 5f
        formWeather = WEATHER_OPTIONS.first()
        formPhotoName = null
        formOriginalPhoto = null
    }

    fun openNewForm(constellationName: String?) {
        if (showForm) closeForm(saved = false)
        if (constellationName != null) formConstellation = constellationName
        showForm = true
    }

    fun openEditForm(log: ObservationLog) {
        if (showForm) closeForm(saved = false)
        editingLogId = log.id
        formConstellation = log.constellationName
        formLocation = log.location
        formNotes = log.notes
        formRating = log.rating
        formWeather = log.weather
        formOriginalPhoto = log.photoUri
        formPhotoName = log.photoUri?.takeIf { JournalPhotoStore.isStoredPhotoName(it) }
        showForm = true
    }

    val pickPhotoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                val stored = JournalPhotoStore.importFromUri(context, uri)
                if (stored != null) {
                    setFormPhoto(stored)
                } else {
                    Toast.makeText(context, "사진을 불러오지 못했습니다.", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val takePhotoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        val name = pendingCaptureName
        pendingCaptureName = null
        if (name != null) {
            if (saved && JournalPhotoStore.resolve(context.filesDir, name) != null) {
                setFormPhoto(name)
            } else {
                viewModel.discardPhotoFile(name)
            }
        }
    }

    fun launchCamera() {
        val file = JournalPhotoStore.newFile(context.filesDir)
        pendingCaptureName = file.name
        try {
            takePhotoLauncher.launch(JournalPhotoStore.captureUri(context, file))
        } catch (e: ActivityNotFoundException) {
            pendingCaptureName = null
            Toast.makeText(context, "사진을 찍을 카메라 앱을 찾지 못했습니다.", Toast.LENGTH_SHORT).show()
        }
    }

    // The manifest declares CAMERA, so the system camera app can only be opened once it is granted.
    val cameraPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            launchCamera()
        } else {
            Toast.makeText(context, "카메라 권한이 없어 사진을 찍을 수 없습니다. 앱 설정에서 허용할 수 있습니다.", Toast.LENGTH_LONG).show()
        }
    }

    // Prefill the location of a new entry with the resolved GPS place. Only while the field
    // is empty, so manual edits are never overwritten by later GPS refreshes.
    LaunchedEffect(showForm, hasResolvedLocation) {
        if (showForm && editingLogId == null && formLocation.isBlank() && hasResolvedLocation) {
            formLocation = currentLocationName
        }
    }

    // A constellation picked on the sky chart opens a new entry for it.
    LaunchedEffect(preSelectedConstellationName) {
        if (!preSelectedConstellationName.isNullOrEmpty()) {
            openNewForm(preSelectedConstellationName)
            onClearPreSelection()
        }
    }

    BackHandler(enabled = showForm) { closeForm(saved = false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(DeepSpaceBlack)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {

            // Header
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 45.dp, start = 16.dp, end = 16.dp, bottom = 12.dp)
            ) {
                Text(
                    text = "관측 기록장 & 도감",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = StarWhite
                )
                Text(
                    text = "기록과 사진은 이 기기에만 저장됩니다",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }

            TabRow(
                selectedTabIndex = activeSubTab,
                containerColor = DeepSpaceBlack,
                contentColor = CosmicCyan,
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Tab(
                    selected = activeSubTab == 0,
                    onClick = { activeSubTab = 0 },
                    text = { Text("별자리 도감", fontWeight = FontWeight.Bold, fontSize = 14.sp) }
                )
                Tab(
                    selected = activeSubTab == 1,
                    onClick = { activeSubTab = 1 },
                    text = { Text("관측 일기장 (${logs.size})", fontWeight = FontWeight.Bold, fontSize = 14.sp) }
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 16.dp)
            ) {
                if (activeSubTab == 0) {
                    CatalogueGrid(
                        logs = logs,
                        onOpen = { detailConstellationName = it.name }
                    )
                } else {
                    JournalList(
                        logs = logs,
                        onEdit = { openEditForm(it) },
                        onDelete = { deleteLogId = it.id }
                    )
                }
            }
        }

        FloatingActionButton(
            onClick = { openNewForm(null) },
            containerColor = CosmicCyan,
            contentColor = DeepSpaceBlack,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(bottom = 90.dp, end = 16.dp)
                .testTag("add_log_button")
        ) {
            Icon(Icons.Default.Add, contentDescription = "관측 일지 쓰기")
        }

        // New entry / edit form
        if (showForm) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable { closeForm(saved = false) }
                    .background(Color.Black.copy(alpha = 0.5f))
            ) {
                Surface(
                    color = CosmicDarkBlue,
                    shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .imePadding()
                        .clickable(enabled = false) {} // keep taps on the sheet from closing it
                ) {
                    LazyColumn(
                        modifier = Modifier
                            .padding(20.dp)
                            .fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        item {
                            Row(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = if (editingLogId == null) "관측 일지 기록하기" else "관측 일지 고치기",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = StarWhite
                                )
                                IconButton(onClick = { closeForm(saved = false) }) {
                                    Icon(Icons.Default.Close, contentDescription = "닫기", tint = StarWhite)
                                }
                            }
                        }

                        item {
                            Text("관측한 별자리", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = StarlightGold)
                            var customExpanded by remember { mutableStateOf(false) }
                            Box(modifier = Modifier.fillMaxWidth()) {
                                OutlinedButton(
                                    onClick = { customExpanded = true },
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = StarWhite)
                                ) {
                                    Row(
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(formConstellation)
                                        Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                                    }
                                }
                                DropdownMenu(
                                    expanded = customExpanded,
                                    onDismissRequest = { customExpanded = false },
                                    modifier = Modifier.fillMaxWidth().background(CosmicSlate)
                                ) {
                                    Constellation.ALL.map { it.name }.forEach { constellation ->
                                        DropdownMenuItem(
                                            text = { Text(constellation, color = StarWhite) },
                                            onClick = {
                                                formConstellation = constellation
                                                customExpanded = false
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        item {
                            Text("관측 장소", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = StarlightGold)
                            OutlinedTextField(
                                value = formLocation,
                                onValueChange = { formLocation = it },
                                placeholder = { Text("장소 이름이나 주소를 입력하세요") },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(focusedTextColor = StarWhite, unfocusedTextColor = StarWhite),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        item {
                            Text("관측 메모", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = StarlightGold)
                            OutlinedTextField(
                                value = formNotes,
                                onValueChange = { formNotes = it },
                                placeholder = { Text("무엇을 보았는지, 하늘 상태가 어땠는지 적어 주세요") },
                                minLines = 3,
                                colors = OutlinedTextFieldDefaults.colors(focusedTextColor = StarWhite, unfocusedTextColor = StarWhite),
                                modifier = Modifier.fillMaxWidth().testTag("notes_input_field")
                            )
                        }

                        item {
                            Text("관측 당시 하늘 상태", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = StarlightGold)
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                WEATHER_OPTIONS.forEach { option ->
                                    FilterChip(
                                        selected = formWeather == option,
                                        onClick = { formWeather = option },
                                        label = { Text(option) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = CosmicCyan,
                                            selectedLabelColor = DeepSpaceBlack,
                                            labelColor = StarWhite
                                        )
                                    )
                                }
                            }
                        }

                        // Photo: picked with the system photo picker or taken with the camera app,
                        // then kept as a file in app storage.
                        item {
                            Text("관측 사진 (선택)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = StarlightGold)
                            val photoFile = remember(formPhotoName) {
                                JournalPhotoStore.resolve(context.filesDir, formPhotoName)
                            }
                            if (photoFile != null) {
                                Spacer(modifier = Modifier.height(6.dp))
                                AsyncImage(
                                    model = photoFile,
                                    contentDescription = "첨부한 관측 사진",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(140.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .testTag("form_photo_preview")
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        pickPhotoLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = StarWhite),
                                    modifier = Modifier.testTag("pick_photo_button")
                                ) {
                                    Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("사진 고르기")
                                }
                                if (context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)) {
                                    OutlinedButton(
                                        onClick = {
                                            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                                                PackageManager.PERMISSION_GRANTED
                                            if (granted) launchCamera() else cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                        },
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = StarWhite),
                                        modifier = Modifier.testTag("take_photo_button")
                                    ) {
                                        Icon(Icons.Default.PhotoCamera, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("사진 찍기")
                                    }
                                }
                                if (formPhotoName != null) {
                                    TextButton(onClick = { setFormPhoto(null) }) {
                                        Text("사진 빼기", color = NebulaPink)
                                    }
                                }
                            }
                            Text(
                                text = "고른 사진은 앱 저장 공간에 복사해 이 기기에만 보관합니다.",
                                fontSize = 11.sp,
                                color = TextSecondary
                            )
                        }

                        item {
                            Text("하늘 상태 별점", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = StarlightGold)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                repeat(5) { starIdx ->
                                    val currentStarVal = (starIdx + 1).toFloat()
                                    Icon(
                                        imageVector = if (formRating >= currentStarVal) Icons.Default.Star else Icons.Default.StarBorder,
                                        contentDescription = "별점 ${starIdx + 1}점",
                                        tint = StarlightGold,
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clickable { formRating = currentStarVal }
                                            .padding(4.dp)
                                    )
                                }
                            }
                        }

                        item {
                            Spacer(modifier = Modifier.height(10.dp))
                            Button(
                                onClick = {
                                    if (formNotes.trim().isEmpty()) {
                                        Toast.makeText(context, "관측 메모를 한 줄 이상 적어 주세요.", Toast.LENGTH_SHORT).show()
                                        return@Button
                                    }
                                    val editingId = editingLogId
                                    if (editingId == null) {
                                        viewModel.addObservationLog(
                                            constellation = formConstellation,
                                            location = formLocation.trim(),
                                            notes = formNotes.trim(),
                                            rating = formRating,
                                            weather = formWeather,
                                            photoUri = formPhotoName
                                        )
                                        Toast.makeText(context, "관측 일지를 저장했습니다.", Toast.LENGTH_SHORT).show()
                                        closeForm(saved = true)
                                    } else {
                                        val original = logs.firstOrNull { it.id == editingId }
                                        if (original == null) {
                                            Toast.makeText(context, "고칠 기록을 찾지 못했습니다. 이미 삭제된 기록일 수 있습니다.", Toast.LENGTH_LONG).show()
                                            closeForm(saved = false)
                                        } else {
                                            viewModel.updateObservationLog(
                                                original = original,
                                                constellation = formConstellation,
                                                location = formLocation.trim(),
                                                notes = formNotes.trim(),
                                                rating = formRating,
                                                weather = formWeather,
                                                photoUri = formPhotoName
                                            )
                                            Toast.makeText(context, "관측 일지를 고쳤습니다.", Toast.LENGTH_SHORT).show()
                                            closeForm(saved = true)
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = CosmicCyan),
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("save_log_button"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(
                                    text = if (editingLogId == null) "관측 일지 저장하기" else "고친 내용 저장하기",
                                    color = DeepSpaceBlack,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(modifier = Modifier.height(60.dp))
                        }
                    }
                }
            }
        }
    }

    // Catalogue card detail: season, brightest star, description and myth.
    Constellation.ALL.firstOrNull { it.name == detailConstellationName }?.let { constellation ->
        AlertDialog(
            onDismissRequest = { detailConstellationName = null },
            containerColor = CosmicDarkBlue,
            title = { Text(constellation.name, color = StarWhite, fontWeight = FontWeight.Bold) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        text = "잘 보이는 계절: ${constellation.bestSeason} · 가장 밝은 별: ${constellation.brightestStar} · 약어: ${constellation.abbreviation}",
                        style = MaterialTheme.typography.bodySmall,
                        color = StarlightGold
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(constellation.description, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("그리스 로마 신화", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = StarlightGold)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(constellation.mythology, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    detailConstellationName = null
                    openNewForm(constellation.name)
                }) { Text("이 별자리 일지 쓰기", color = CosmicCyan) }
            },
            dismissButton = {
                TextButton(onClick = { detailConstellationName = null }) { Text("닫기", color = TextSecondary) }
            },
            modifier = Modifier.testTag("constellation_detail_dialog")
        )
    }

    // Deleting an entry cannot be undone, so it is confirmed first.
    logs.firstOrNull { it.id == deleteLogId }?.let { log ->
        AlertDialog(
            onDismissRequest = { deleteLogId = null },
            containerColor = CosmicDarkBlue,
            title = { Text("이 기록을 삭제할까요?", color = StarWhite, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "${log.date} ${log.constellationName} 기록과 첨부한 사진이 이 기기에서 지워지며 되돌릴 수 없습니다.",
                    color = TextPrimary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        deleteLogId = null
                        if (editingLogId == log.id) closeForm(saved = false)
                        viewModel.deleteObservationLog(log)
                    },
                    modifier = Modifier.testTag("confirm_delete_button")
                ) { Text("삭제", color = NebulaPink) }
            },
            dismissButton = {
                TextButton(onClick = { deleteLogId = null }) { Text("취소", color = TextSecondary) }
            }
        )
    }
}

@Composable
private fun CatalogueGrid(logs: List<ObservationLog>, onOpen: (Constellation) -> Unit) {
    val context = LocalContext.current
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        contentPadding = PaddingValues(top = 12.dp, bottom = 80.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        items(Constellation.ALL) { constellation ->
            val matchingLog = logs.firstOrNull { it.constellationName == constellation.name }
            val isRecorded = matchingLog != null
            // The newest entry of this constellation that has a photo supplies the card picture.
            val photoFile = remember(logs, constellation.name) {
                logs.asSequence()
                    .filter { it.constellationName == constellation.name }
                    .mapNotNull { JournalPhotoStore.resolve(context.filesDir, it.photoUri) }
                    .firstOrNull()
            }

            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (isRecorded) CosmicSlate else CosmicDarkBlue.copy(alpha = 0.5f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        width = if (isRecorded) 1.5.dp else 1.dp,
                        color = if (isRecorded) CosmicCyan.copy(alpha = 0.6f) else Color(0x11FFFFFF),
                        shape = RoundedCornerShape(12.dp)
                    )
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClickLabel = "${constellation.name} 설명 보기") { onOpen(constellation) }
                    .testTag("catalogue_card")
            ) {
                Column {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(80.dp)
                            .background(
                                Brush.verticalGradient(listOf(Color(0x334FF3FF), Color(0x66141332)))
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (photoFile != null) {
                            AsyncImage(
                                model = photoFile,
                                contentDescription = "${constellation.name} 관측 사진",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                imageVector = if (isRecorded) Icons.Default.Stars else Icons.Default.StarBorder,
                                contentDescription = null,
                                tint = if (isRecorded) StarlightGold else TextSecondary,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }

                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = constellation.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = if (isRecorded) StarWhite else TextSecondary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${constellation.bestSeason}철 · 밝은 별 ${constellation.brightestStar}",
                            fontSize = 11.sp,
                            color = TextSecondary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        if (matchingLog != null) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.CalendarToday, contentDescription = null, tint = CosmicCyan, modifier = Modifier.size(10.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "${matchingLog.date} 기록",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = CosmicCyan
                                )
                            }
                        } else {
                            Text(
                                text = "아직 기록 없음",
                                fontSize = 11.sp,
                                color = NebulaPink,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun JournalList(
    logs: List<ObservationLog>,
    onEdit: (ObservationLog) -> Unit,
    onDelete: (ObservationLog) -> Unit
) {
    val context = LocalContext.current
    if (logs.isEmpty()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(vertical = 50.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Default.EditCalendar,
                contentDescription = null,
                tint = TextSecondary,
                modifier = Modifier
                    .size(64.dp)
                    .alpha(0.5f)
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "아직 관측 일기가 없습니다.",
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "오른쪽 아래 + 버튼으로 첫 기록을 남길 수 있습니다.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }
        return
    }

    LazyColumn(
        contentPadding = PaddingValues(top = 12.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        items(logs, key = { it.id }) { log ->
            Card(
                colors = CardDefaults.cardColors(containerColor = CosmicDarkBlue),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, Color(0x11FFFFFF), RoundedCornerShape(12.dp))
            ) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = log.constellationName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = StarWhite
                            )
                            if (log.location.isNotBlank()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(top = 2.dp)
                                ) {
                                    Icon(Icons.Default.LocationOn, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(12.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(log.location, fontSize = 11.sp, color = TextSecondary)
                                }
                            }
                        }

                        Row {
                            val filled = log.rating.toInt().coerceIn(0, 5)
                            repeat(filled) {
                                Icon(Icons.Default.Star, contentDescription = null, tint = StarlightGold, modifier = Modifier.size(14.dp))
                            }
                            repeat(5 - filled) {
                                Icon(Icons.Default.StarBorder, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(14.dp))
                            }
                        }
                    }

                    val photoFile = remember(log.photoUri) {
                        JournalPhotoStore.resolve(context.filesDir, log.photoUri)
                    }
                    if (photoFile != null) {
                        AsyncImage(
                            model = photoFile,
                            contentDescription = "${log.constellationName} 관측 사진",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp)
                        )
                    }

                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = log.notes,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary
                        )

                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${log.date} ${log.time} · ${log.weather}",
                                fontSize = 11.sp,
                                color = TextSecondary,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { onEdit(log) }, modifier = Modifier.testTag("edit_log_button")) {
                                Icon(Icons.Default.Edit, contentDescription = "기록 고치기", tint = CosmicCyan, modifier = Modifier.size(20.dp))
                            }
                            IconButton(onClick = { onDelete(log) }, modifier = Modifier.testTag("delete_log_button")) {
                                Icon(Icons.Default.Delete, contentDescription = "기록 삭제", tint = NebulaPink, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
