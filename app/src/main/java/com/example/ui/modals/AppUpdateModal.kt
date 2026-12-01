package com.example.ui.modals

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.data.remote.GitHubReleaseUpdate
import com.example.data.remote.GitHubUpdateChecker
import com.example.data.remote.UpdateCheckResult
import com.example.ui.components.SquadBottomSheet
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalSquadColors
import kotlinx.coroutines.launch
import java.util.Locale

fun openExternalUrl(context: Context, url: String) {
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }.onFailure {
        Toast.makeText(context, "Não foi possível abrir o navegador.", Toast.LENGTH_SHORT).show()
    }
}

@Composable
fun UpdateAvailableDialog(
    update: GitHubReleaseUpdate,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val ext = LocalSquadColors.current
    val sizeLabel = update.apkSizeBytes?.let { bytes ->
        val mb = bytes / (1024.0 * 1024.0)
        String.format(Locale.forLanguageTag("pt-BR"), "%.1f MB", mb)
    }

    SquadBottomSheet(
        onDismiss = onDismiss,
        title = "Nova atualização disponível!",
        subtitle = update.title,
        icon = Icons.Rounded.NewReleases,
        footer = {
            TextButton(onClick = { openExternalUrl(context, update.releasePageUrl) }) {
                Text("GitHub")
            }
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("update_dismiss_btn")
            ) {
                Text("Depois")
            }
            Button(
                onClick = {
                    val targetUrl = update.apkDownloadUrl ?: update.releasePageUrl
                    openExternalUrl(context, targetUrl)
                    onDismiss()
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("update_download_apk_btn")
            ) {
                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (update.apkDownloadUrl != null) "Baixar APK" else "Abrir Release")
            }
        }
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StatusPill(
                text = "v${update.currentVersion} → v${update.latestVersion}",
                color = ext.statusAvailable
            )
            if (sizeLabel != null) {
                StatusPill(text = "APK · $sizeLabel", color = MaterialTheme.colorScheme.primary)
            }
        }

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            border = BorderStroke(1.dp, ext.cardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 200.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp)
            ) {
                Text(
                    text = update.releaseNotes,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        Text(
            text = "O download abre no seu navegador pelo GitHub oficial. Ao tocar no APK baixado, o Android atualiza por cima mantendo sua conta e widgets.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun AppUpdateSettingsCard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ext = LocalSquadColors.current
    var checking by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf<String?>(null) }
    var availableUpdate by remember { mutableStateOf<GitHubReleaseUpdate?>(null) }
    var showUpdateDialog by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, ext.cardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.SystemUpdate,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Atualizações (GitHub)", style = MaterialTheme.typography.titleSmall)
                }
                StatusPill(
                    text = "v${BuildConfig.VERSION_NAME} (#${BuildConfig.VERSION_CODE})",
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Text(
                text = "Repositório: ${GitHubUpdateChecker.configuredRepo()}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (statusText != null) {
                Text(
                    text = statusText!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (availableUpdate != null) ext.statusAvailable else MaterialTheme.colorScheme.onSurface
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        checking = true
                        statusText = null
                        scope.launch {
                            when (val res = GitHubUpdateChecker.checkForUpdate()) {
                                is UpdateCheckResult.UpdateAvailable -> {
                                    availableUpdate = res.update
                                    statusText = "Nova versão ${res.update.tagName} disponível!"
                                    showUpdateDialog = true
                                }
                                is UpdateCheckResult.UpToDate -> {
                                    availableUpdate = null
                                    statusText = if (res.latestTag != null) {
                                        "Você já está na versão mais recente (${res.latestTag})."
                                    } else {
                                        "Nenhuma release publicada no GitHub ainda (atual: v${res.currentVersion})."
                                    }
                                }
                                is UpdateCheckResult.Error -> {
                                    availableUpdate = null
                                    statusText = res.message
                                }
                            }
                            checking = false
                        }
                    },
                    enabled = !checking,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("check_github_update_btn")
                ) {
                    if (checking) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Text("Verificar agora")
                    }
                }

                OutlinedButton(
                    onClick = { openExternalUrl(context, GitHubUpdateChecker.releasesPageUrl()) },
                    modifier = Modifier.testTag("open_github_releases_btn")
                ) {
                    Icon(Icons.Rounded.OpenInBrowser, contentDescription = "Abrir Releases", modifier = Modifier.size(16.dp))
                }
            }
        }
    }

    if (showUpdateDialog && availableUpdate != null) {
        UpdateAvailableDialog(
            update = availableUpdate!!,
            onDismiss = { showUpdateDialog = false }
        )
    }
}
