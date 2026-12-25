package io.stargaze.explorer.ui.screens.spots

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.stargaze.explorer.data.model.StargazingPlace
import io.stargaze.explorer.ui.theme.*
import io.stargaze.explorer.ui.viewmodel.MainViewModel

@Composable
fun StargazingSpotsScreen(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val places by viewModel.allPlaces.collectAsState()
    val activePlaceId by viewModel.selectedPlaceId.collectAsState()
    val activeReviews by viewModel.selectedPlaceReviews.collectAsState()

    var showWriteReview by rememberSaveable { mutableStateOf(false) }
    var reviewContent by rememberSaveable { mutableStateOf("") }
    var reviewRating by rememberSaveable { mutableStateOf(5f) }

    BackHandler(enabled = showWriteReview) { showWriteReview = false }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(DeepSpaceBlack)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Header panel
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 45.dp, start = 16.dp, end = 16.dp, bottom = 12.dp)
            ) {
                Text(
                    text = "별자리 관측 명소",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = StarWhite
                )
                Text(
                    text = "앱에 담아 둔 국내 관측 명소 4곳",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }

            // Places Horizontal slider
            LazyColumn(
                contentPadding = PaddingValues(bottom = 100.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 16.dp)
            ) {
                items(places) { place ->
                    val isSelected = activePlaceId == place.id
                    
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = if (isSelected) CosmicSlate else CosmicDarkBlue
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) CosmicCyan else Color(0x11FFFFFF),
                                shape = RoundedCornerShape(16.dp)
                            )
                            .clickable { viewModel.selectedPlaceId.value = place.id }
                    ) {
                        Column {
                            // Cover spot picture
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(72.dp)
                            ) {
                                // No photo of the place is bundled, so the header is a plain gradient
                                // instead of an unrelated stock picture.
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.verticalGradient(
                                                listOf(NebulaDeepPurple, Color(0xFF03030F))
                                            )
                                        )
                                )

                                Row(
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.LocationOn, contentDescription = "Spot Loc", tint = CosmicCyan, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = place.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = StarWhite
                                    )
                                }

                                // Rating Badge
                                Surface(
                                    color = CardBackground,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(12.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Default.Star, contentDescription = "Avg Rating", tint = StarlightGold, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = if (place.ratingCount > 0) String.format("내 별점 %.1f", place.averageRating) else "별점 없음",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Bold,
                                            color = StarWhite
                                        )
                                    }
                                }
                            }

                            // Body details of the spot
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(
                                    text = place.description,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextPrimary,
                                    lineHeight = 20.sp
                                )

                                Spacer(modifier = Modifier.height(12.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    // Info tag 1: Altitude
                                    AssistChip(
                                        onClick = {},
                                        label = { Text(place.altitude, fontSize = 11.sp, color = StarWhite) },
                                        leadingIcon = { Icon(Icons.Default.FilterHdr, null, tint = CosmicCyan, modifier = Modifier.size(12.dp)) },
                                        colors = AssistChipDefaults.assistChipColors(containerColor = CosmicDarkBlue)
                                    )
                                    // Info tag 2: Light pollution
                                    AssistChip(
                                        onClick = {},
                                        label = { Text(place.lightPollution, fontSize = 11.sp, color = StarWhite) },
                                        leadingIcon = { Icon(Icons.Default.BrightnessLow, null, tint = StarlightGold, modifier = Modifier.size(12.dp)) },
                                        colors = AssistChipDefaults.assistChipColors(containerColor = CosmicDarkBlue)
                                    )
                                }

                                // Display reviews section dynamically if active!
                                AnimatedVisibility(visible = isSelected) {
                                    Column(modifier = Modifier.padding(top = 16.dp)) {
                                        HorizontalDivider(color = Color(0x11FFFFFF))
                                        Spacer(modifier = Modifier.height(12.dp))
                                        
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "내 후기 (${activeReviews.size}) · 이 기기에만 저장",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = CosmicCyan
                                            )
                                            TextButton(
                                                onClick = { showWriteReview = true },
                                                colors = ButtonDefaults.textButtonColors(contentColor = CosmicCyan)
                                            ) {
                                                Icon(Icons.Default.RateReview, contentDescription = "Write", modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("후기 쓰기", fontSize = 12.sp)
                                            }
                                        }

                                        Spacer(modifier = Modifier.height(8.dp))
                                        if (activeReviews.isEmpty()) {
                                            Text(
                                                text = "아직 남긴 후기가 없습니다. 다녀온 뒤 별점과 메모를 남겨 둘 수 있습니다.",
                                                fontSize = 11.sp,
                                                color = TextSecondary,
                                                modifier = Modifier.padding(vertical = 12.dp)
                                            )
                                        } else {
                                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                activeReviews.forEach { review ->
                                                    Surface(
                                                        color = CosmicDarkBlue.copy(alpha = 0.5f),
                                                        shape = RoundedCornerShape(8.dp),
                                                        modifier = Modifier.fillMaxWidth()
                                                    ) {
                                                        Column(modifier = Modifier.padding(10.dp)) {
                                                            Row(
                                                                modifier = Modifier.fillMaxWidth(),
                                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                                verticalAlignment = Alignment.CenterVertically
                                                            ) {
                                                                Text(
                                                                    text = review.authorName,
                                                                    fontSize = 11.sp,
                                                                    fontWeight = FontWeight.Bold,
                                                                    color = StarWhite
                                                                )
                                                                Row {
                                                                    repeat(review.rating.toInt()) {
                                                                        Icon(Icons.Default.Star, "rating star", tint = StarlightGold, modifier = Modifier.size(10.dp))
                                                                    }
                                                                }
                                                            }
                                                            Spacer(modifier = Modifier.height(4.dp))
                                                            Text(
                                                                text = review.content,
                                                                fontSize = 12.sp,
                                                                color = TextPrimary
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Write Review Dialog Sheets
        if (showWriteReview) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable { showWriteReview = false }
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
                    Column(modifier = Modifier.padding(20.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("명소 후기 쓰기", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = StarWhite)
                            IconButton(onClick = { showWriteReview = false }) {
                                Icon(Icons.Default.Close, contentDescription = "Close", tint = StarWhite)
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))
                        Text("오늘 밤하늘은 만족스러우셨나요?", fontSize = 12.sp, color = TextSecondary)
                        Spacer(modifier = Modifier.height(6.dp))

                        // Star ratings selector
                        Row(
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            repeat(5) { starIdx ->
                                val currentVal = (starIdx + 1).toFloat()
                                Icon(
                                    imageVector = if (reviewRating >= currentVal) Icons.Default.Star else Icons.Default.StarBorder,
                                    contentDescription = "Rating choice",
                                    tint = StarlightGold,
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clickable { reviewRating = currentVal }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))
                        OutlinedTextField(
                            value = reviewContent,
                            onValueChange = { reviewContent = it },
                            placeholder = { Text("빛공해가 적어 아주 잘 보여요! 밤길 비포장로가 험하니 안전운전 필요합니다.") },
                            minLines = 3,
                            colors = OutlinedTextFieldDefaults.colors(focusedTextColor = StarWhite, unfocusedTextColor = StarWhite),
                            modifier = Modifier.fillMaxWidth().testTag("review_input_field")
                        )

                        Spacer(modifier = Modifier.height(20.dp))
                        Button(
                            onClick = {
                                if (reviewContent.trim().isEmpty()) {
                                    Toast.makeText(context, "후기 내용을 한 줄 이상 적어 주세요.", Toast.LENGTH_SHORT).show()
                                    return@Button
                                }
                                val pId = activePlaceId ?: 1
                                viewModel.submitPlaceReview(pId, reviewContent.trim(), reviewRating)
                                Toast.makeText(context, "후기를 이 기기에 저장했습니다.", Toast.LENGTH_SHORT).show()
                                showWriteReview = false
                                reviewContent = ""
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = CosmicCyan),
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("후기 저장", color = DeepSpaceBlack, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
