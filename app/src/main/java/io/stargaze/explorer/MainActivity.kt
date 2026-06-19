package io.stargaze.explorer

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Map
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import io.stargaze.explorer.data.location.LocationProvider
import io.stargaze.explorer.ui.screens.ar.ArSkyMapScreen
import io.stargaze.explorer.ui.screens.community.CommunityScreen
import io.stargaze.explorer.ui.screens.journal.JournalScreen
import io.stargaze.explorer.ui.screens.profile.ProfileScreen
import io.stargaze.explorer.ui.screens.spots.StargazingSpotsScreen
import io.stargaze.explorer.ui.theme.CosmicCyan
import io.stargaze.explorer.ui.theme.CosmicDarkBlue
import io.stargaze.explorer.ui.theme.DeepSpaceBlack
import io.stargaze.explorer.ui.theme.MyApplicationTheme
import io.stargaze.explorer.ui.theme.StarWhite
import io.stargaze.explorer.ui.theme.TextSecondary
import io.stargaze.explorer.ui.viewmodel.MainViewModel

class MainActivity : ComponentActivity() {

  private val mainViewModel: MainViewModel by viewModels()

  private val requestNotificationPermissionLauncher = registerForActivityResult(
    ActivityResultContracts.RequestPermission()
  ) { _ -> }

  private val requestLocationPermissionLauncher = registerForActivityResult(
    ActivityResultContracts.RequestMultiplePermissions()
  ) { result ->
    val granted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
      result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
    if (granted) {
      mainViewModel.refreshCurrentLocation()
    }
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()

    // Proactively request post notifications permission on Android 13+
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
        requestNotificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
      }
    }

    // Onboard the location permission on first launch so the home screen can show real GPS data.
    if (!LocationProvider.hasLocationPermission(this)) {
      requestLocationPermissionLauncher.launch(
        arrayOf(
          Manifest.permission.ACCESS_FINE_LOCATION,
          Manifest.permission.ACCESS_COARSE_LOCATION,
        )
      )
    } else {
      mainViewModel.refreshCurrentLocation()
    }

    setContent {
      MyApplicationTheme {
        val viewModel: MainViewModel = viewModel()
        
        // Navigation / Tab Controller State
        var selectedScreenTab by remember { mutableStateOf(0) }
        
        // State to link transitioning constellation name from Map view to Journal view form!
        var prePopulatedConstellationName by remember { mutableStateOf<String?>(null) }

        Scaffold(
          bottomBar = {
            NavigationBar(
              containerColor = CosmicDarkBlue,
              tonalElevation = 8.dp,
              modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .testTag("app_navigation_bar")
            ) {
              val items = listOf(
                NavigationItem("지도로 탐험", Icons.Default.Explore, "ar_tab"),
                NavigationItem("나의 도감", Icons.Default.AutoStories, "journal_tab"),
                NavigationItem("관측가이더", Icons.Default.Map, "spots_tab"),
                NavigationItem("커뮤니티", Icons.Default.Groups, "community_tab"),
                NavigationItem("프로필·알림", Icons.Default.AccountCircle, "profile_tab")
              )

              items.forEachIndexed { index, item ->
                NavigationBarItem(
                  selected = selectedScreenTab == index,
                  onClick = { selectedScreenTab = index },
                  icon = { Icon(item.icon, contentDescription = item.label) },
                  label = { Text(item.label, fontSize = 10.sp, maxLines = 1) },
                  colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = DeepSpaceBlack,
                    unselectedIconColor = TextSecondary,
                    selectedTextColor = CosmicCyan,
                    unselectedTextColor = TextSecondary,
                    indicatorColor = CosmicCyan
                  ),
                  modifier = Modifier.testTag(item.tag)
                )
              }
            }
          },
          modifier = Modifier.fillMaxSize().background(DeepSpaceBlack)
        ) { innerPadding ->
          Box(
            modifier = Modifier
              .fillMaxSize()
              .background(DeepSpaceBlack)
              .padding(bottom = innerPadding.calculateBottomPadding()) // manual bottom padding for custom float layout!
          ) {
            when (selectedScreenTab) {
              0 -> ArSkyMapScreen(
                viewModel = viewModel,
                onNavigateToJournal = { constName ->
                  prePopulatedConstellationName = constName
                  selectedScreenTab = 1 // jump straight to the journal form!
                }
              )
              1 -> JournalScreen(
                viewModel = viewModel,
                preSelectedConstellationName = prePopulatedConstellationName,
                onClearPreSelection = { prePopulatedConstellationName = null }
              )
              2 -> StargazingSpotsScreen(viewModel = viewModel)
              3 -> CommunityScreen(viewModel = viewModel)
              4 -> ProfileScreen(viewModel = viewModel)
            }
          }
        }
      }
    }
  }

  override fun onResume() {
    super.onResume()
    // Pull a fresh fix every time the app returns to foreground so the home screen
    // always reflects the user's current location, not a stale one from launch.
    if (LocationProvider.hasLocationPermission(this)) {
      mainViewModel.refreshCurrentLocation()
    }
  }
}

data class NavigationItem(
  val label: String,
  val icon: androidx.compose.ui.graphics.vector.ImageVector,
  val tag: String
)

