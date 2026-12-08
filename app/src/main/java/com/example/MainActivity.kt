package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import com.example.ui.screens.MainWorkspaceScreen
import com.example.ui.theme.GitVaultTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { GitVaultTheme { AppContent() } }
    }
}

@Composable
fun AppContent() {
    MainWorkspaceScreen(currentUserId = "local-device", onSignedOut = {})
}
