package com.jestk.browser.ui.overlays

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.webkit.WebView
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jestk.browser.R
import com.jestk.browser.ai.AiAutomationSpeed
import com.jestk.browser.ai.AiConnectorStore
import com.jestk.browser.ai.DomBridgeController
import com.jestk.browser.ai.SensitiveDomainGuard

/**
 * Bottom sheet interface for NavAI AI Form Automation.
 * Supports Zero-Relay (copy snapshot, paste response), Connector mode, and mid-run speed control.
 * Strictly blocks execution on sensitive sites and incognito tabs.
 */
@Composable
fun AiFormAssistantSheet(
    url: String,
    isIncognito: Boolean,
    webView: WebView?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val isConnectorMode by AiConnectorStore.isConnectorMode.collectAsStateWithLifecycle()
    val speedMode by AiConnectorStore.automationSpeed.collectAsStateWithLifecycle()
    val speedInstruction by AiConnectorStore.speedInstruction.collectAsStateWithLifecycle()
    val isSensitive = remember(url, isIncognito) {
        SensitiveDomainGuard.isSensitive(url, isIncognito)
    }

    var pastedJson by remember { mutableStateOf("") }
    var statusTextRes by remember { mutableStateOf(R.string.ai_sheet_status_idle) }
    var isOperating by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            SheetHeader(
                title = stringResource(R.string.ai_sheet_title),
                closeDescription = stringResource(R.string.dismiss),
                onClose = onDismiss,
            )

            Spacer(modifier = Modifier.height(12.dp))

            if (isSensitive) {
                Row(
                    verticalAlignment = Alignment.Top,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Shield,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(24.dp),
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = stringResource(R.string.ai_sheet_sensitive_blocked),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            } else {
                Text(
                    text = stringResource(
                        if (isConnectorMode) R.string.ai_settings_mode_connector else R.string.ai_settings_mode_zero_relay,
                    ),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(
                        if (isConnectorMode) R.string.ai_settings_mode_connector_desc else R.string.ai_settings_mode_zero_relay_desc,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = stringResource(R.string.ai_speed_section_title),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                ) {
                    FilterChip(
                        selected = speedMode == AiAutomationSpeed.FAST,
                        onClick = { AiConnectorStore.setAutomationSpeed(context, AiAutomationSpeed.FAST) },
                        label = { Text(stringResource(R.string.ai_speed_fast)) },
                    )
                    FilterChip(
                        selected = speedMode == AiAutomationSpeed.NORMAL,
                        onClick = { AiConnectorStore.setAutomationSpeed(context, AiAutomationSpeed.NORMAL) },
                        label = { Text(stringResource(R.string.ai_speed_normal)) },
                    )
                    FilterChip(
                        selected = speedMode == AiAutomationSpeed.SLOW,
                        onClick = { AiConnectorStore.setAutomationSpeed(context, AiAutomationSpeed.SLOW) },
                        label = { Text(stringResource(R.string.ai_speed_slow)) },
                    )
                }
                OutlinedTextField(
                    value = speedInstruction,
                    onValueChange = { AiConnectorStore.setSpeedInstruction(context, it) },
                    placeholder = { Text(stringResource(R.string.ai_speed_instruction_hint), fontSize = 12.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedButton(
                    onClick = {
                        if (webView == null) return@OutlinedButton
                        statusTextRes = R.string.ai_sheet_status_scanning
                        isOperating = true
                        DomBridgeController.getScreenState(webView) { stateJson ->
                            isOperating = false
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(ClipData.newPlainText("NavAI Page State", stateJson))
                            Toast.makeText(context, R.string.url_copied, Toast.LENGTH_SHORT).show()
                            statusTextRes = R.string.ai_sheet_status_idle
                        }
                    },
                    shape = CircleShape,
                    enabled = !isOperating && webView != null,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(imageVector = Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = stringResource(R.string.ai_sheet_copy_state))
                }

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = pastedJson,
                    onValueChange = { pastedJson = it },
                    placeholder = { Text(stringResource(R.string.ai_sheet_paste_hint), fontSize = 13.sp) },
                    maxLines = 5,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(modifier = Modifier.height(14.dp))

                Button(
                    onClick = {
                        if (webView == null || pastedJson.isBlank()) return@Button
                        statusTextRes = R.string.ai_sheet_status_filling
                        isOperating = true
                        AiConnectorStore.setEphemeralData(pastedJson)
                        try {
                            DomBridgeController.fillFields(webView, pastedJson) { success, _ ->
                                isOperating = false
                                statusTextRes = if (success) R.string.ai_sheet_status_done else R.string.ai_sheet_status_idle
                            }
                        } finally {
                            AiConnectorStore.clearEphemeralData()
                        }
                    },
                    shape = CircleShape,
                    enabled = !isOperating && pastedJson.isNotBlank() && webView != null,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) {
                    Icon(
                        imageVector = if (statusTextRes == R.string.ai_sheet_status_done) Icons.Default.Check else Icons.Default.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = stringResource(R.string.ai_sheet_run_fill))
                }

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = stringResource(statusTextRes),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
            }
        }
    }
}
