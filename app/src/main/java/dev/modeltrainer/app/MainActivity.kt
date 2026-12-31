package dev.modeltrainer.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.modeltrainer.app.ui.BrowserScreen
import dev.modeltrainer.app.ui.ConnectorsScreen
import dev.modeltrainer.app.ui.CyanPrimary
import dev.modeltrainer.app.ui.GoogleDriveConnectDialog
import dev.modeltrainer.app.ui.ModelTrainerTheme
import dev.modeltrainer.app.ui.ObsidianBg
import dev.modeltrainer.app.ui.SettingsScreen
import dev.modeltrainer.app.ui.ShellScreen
import dev.modeltrainer.app.ui.SlateSurface
import dev.modeltrainer.app.ui.TextMuted
import dev.modeltrainer.app.ui.TrainerScreen
import dev.modeltrainer.app.ui.TrainerViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ModelTrainerTheme {
                ModelTrainerRoot()
            }
        }
    }
}

@Composable
private fun ModelTrainerRoot(vm: TrainerViewModel = viewModel()) {
    val state by vm.ui.collectAsState()
    var selectedTab by remember { mutableIntStateOf(0) }
    var pendingBrowserUrl by remember { mutableIntStateOf(0) }
    var browserStartUrl by remember { mutableStateOf("https://colab.research.google.com") }

    Scaffold(
        containerColor = ObsidianBg,
        bottomBar = {
            NavigationBar(containerColor = SlateSurface) {
                val colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = ObsidianBg,
                    selectedTextColor = CyanPrimary,
                    indicatorColor = CyanPrimary,
                    unselectedIconColor = TextMuted,
                    unselectedTextColor = TextMuted
                )
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Rounded.AutoAwesome, contentDescription = "Trainer") },
                    label = { Text("Trainer", fontSize = 10.sp) },
                    colors = colors
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Rounded.Terminal, contentDescription = "Shell") },
                    label = { Text("Shell", fontSize = 10.sp) },
                    colors = colors
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Rounded.Public, contentDescription = "Browser") },
                    label = { Text("Browser", fontSize = 10.sp) },
                    colors = colors
                )
                NavigationBarItem(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    icon = { Icon(Icons.Rounded.Extension, contentDescription = "Connectors") },
                    label = { Text("Connect", fontSize = 10.sp) },
                    colors = colors
                )
                NavigationBarItem(
                    selected = selectedTab == 4,
                    onClick = { selectedTab = 4 },
                    icon = { Icon(Icons.Rounded.Hub, contentDescription = "Providers") },
                    label = { Text("Models", fontSize = 10.sp) },
                    colors = colors
                )
            }
        }
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            when (selectedTab) {
                0 -> TrainerScreen(
                    vm = vm,
                    onOpenSettings = { selectedTab = 4 },
                    onOpenDriveDialog = { vm.setShowDriveDialog(true) }
                )
                1 -> ShellScreen(
                    vm = vm,
                    onSendErrorToTrainer = { errorText ->
                        selectedTab = 0
                        vm.sendPrompt("Debug this exact shell/Colab error and give the exact fixed runnable command:\n```\n$errorText\n```")
                    }
                )
                2 -> BrowserScreen(
                    initialUrl = browserStartUrl,
                    reloadTrigger = pendingBrowserUrl,
                    onSendUrlToTrainer = { url ->
                        selectedTab = 0
                        vm.sendPrompt("Inspect and help me use this resource for Google Colab AI model training: $url")
                    },
                    onTokenDetected = { token ->
                        vm.connectGoogleDrive(token, state.drive.oauthClientId)
                        selectedTab = 0
                    }
                )
                3 -> ConnectorsScreen(
                    vm = vm,
                    onOpenDrivePopup = { vm.setShowDriveDialog(true) },
                    onOpenUrlInBrowser = { url ->
                        browserStartUrl = url
                        pendingBrowserUrl++
                        selectedTab = 2
                    }
                )
                4 -> SettingsScreen(
                    vm = vm,
                    onOpenDrivePopup = { vm.setShowDriveDialog(true) }
                )
            }
        }
    }

    if (state.showDrivePopup) {
        GoogleDriveConnectDialog(
            state = state.drive,
            onDismiss = { vm.setShowDriveDialog(false) },
            onConnect = { token, clientId -> vm.connectGoogleDrive(token, clientId) },
            onOpenOAuthBrowser = { clientId ->
                browserStartUrl = vm.getDriveOAuthUrl(clientId)
                pendingBrowserUrl++
                vm.setShowDriveDialog(false)
                selectedTab = 2
            },
            onDisconnect = { vm.disconnectGoogleDrive() },
            onToggleDriveOnly = { vm.setDriveOnlyMode(it) },
            onSyncNow = { vm.syncAllToDriveNow() }
        )
    }
}
