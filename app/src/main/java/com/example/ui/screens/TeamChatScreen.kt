package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.ui.MainViewModel

/**
 * Dedicated full-page Team Chat destination scaffold.
 *
 * The floating corner Team Chat popup has been temporarily retired so Team Chat can
 * live on its own dedicated page with upgraded capabilities:
 * - Adaptive split-pane channel list & conversation view (tablets + phones)
 * - Photo attachments & linked Pool Stop / Repair Work Order cards
 * - Pinned messages, urgent dispatch broadcasts, and full message search
 *
 * Navigation entry points remain intentionally hidden until the full-page upgrade is enabled.
 */
@Composable
fun TeamChatScreen(
    viewModel: MainViewModel,
    currentUserId: String,
    hasAdminAccess: Boolean,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onNavigateBack)

    val activeTenantId by viewModel.activeTenantId.collectAsState()
    val channels by viewModel.chatChannels.collectAsState()

    LaunchedEffect(currentUserId, activeTenantId) {
        viewModel.syncCompanyChatCloud(userId = currentUserId, tenantId = activeTenantId)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp)
            .testTag("team_chat_dedicated_screen"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Team Chat Workspace",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                text = "${channels.size} channel(s) ready • Dedicated full-page workspace prepared for upcoming upgrades.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Button(
                onClick = onNavigateBack,
                modifier = Modifier.testTag("team_chat_back_btn")
            ) {
                Text("Back")
            }
        }
    }
}
