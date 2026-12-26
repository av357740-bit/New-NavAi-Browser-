package com.jestk.browser.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jestk.browser.R
import com.jestk.browser.ai.AiConnectorLifecycleState
import com.jestk.browser.ai.AiConnectorProfile
import com.jestk.browser.ai.AiConnectorStore
import com.jestk.browser.ai.AiSessionState
import java.text.DateFormat
import java.util.Date

private val ConnectorGreen = Color(0xFF22C55E)
private val ConnectorAmber = Color(0xFFF59E0B)
private val ConnectorGrey = Color(0xFF94A3B8)

@Composable
internal fun SettingsAiConnectorCard(
    profile: AiConnectorProfile,
    sessionState: AiSessionState,
    verifiedConnectorKeys: Set<String> = emptySet(),
    context: Context,
    onActivate: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onRotate: () -> Unit,
    onRevoke: () -> Unit,
    onRemoveRevoked: () -> Unit,
) {
    val isRevoked = profile.state == AiConnectorLifecycleState.REVOKED
    val isVerifiedLive = AiConnectorStore.isConnectorConnectedAndWorking(profile, sessionState, verifiedConnectorKeys)
    val stateLabelRes = when (profile.state) {
        AiConnectorLifecycleState.ACTIVE -> R.string.ai_connector_state_active
        AiConnectorLifecycleState.PENDING -> R.string.ai_connector_state_pending
        AiConnectorLifecycleState.REVOKED -> R.string.ai_connector_state_revoked
    }
    val dotColor = when {
        isRevoked || !profile.enabled -> ConnectorGrey
        isVerifiedLive -> ConnectorGreen
        profile.isActive && (sessionState is AiSessionState.ConnectedIdle || sessionState is AiSessionState.Working || sessionState is AiSessionState.Stale || sessionState is AiSessionState.Connecting) -> ConnectorAmber
        else -> ConnectorGrey
    }
    val lastUsedText = profile.lastUsedAtMs?.let {
        DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(it))
    } ?: stringResource(R.string.ai_connector_never_used)

    val maskedToken = when {
        isRevoked || profile.token.isBlank() -> stringResource(R.string.ai_connector_revoked_note)
        profile.token.length > 18 -> profile.token.take(14) + "…" + profile.token.takeLast(4)
        else -> profile.token
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = when {
            isRevoked -> MaterialTheme.colorScheme.surfaceContainerLowest
            profile.isActive -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
            else -> MaterialTheme.colorScheme.surfaceContainerLow
        },
        border = BorderStroke(
            width = if (profile.isActive && !isRevoked) 1.5.dp else 1.dp,
            color = if (profile.isActive && !isRevoked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (isRevoked) 0.65f else 1f),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                IconButton(
                    onClick = onActivate,
                    enabled = !isRevoked,
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        imageVector = if (profile.isActive && !isRevoked) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                        contentDescription = stringResource(R.string.ai_connector_set_active),
                        tint = if (profile.isActive && !isRevoked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(dotColor),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = profile.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = stringResource(
                            R.string.ai_connector_meta_format,
                            profile.providerLabel,
                            stringResource(stateLabelRes),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = profile.enabled && !isRevoked,
                    enabled = !isRevoked,
                    onCheckedChange = onToggleEnabled,
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            val endpointUrl = com.jestk.browser.ai.AiReliabilityCore.endpointUrlFor(profile.providerLabel, profile.name)
            val isMcp = com.jestk.browser.ai.AiReliabilityCore.isMcpEndpoint(endpointUrl)
            Text(
                text = maskedToken,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                color = if (isRevoked) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!isRevoked) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                ) {
                    Text(
                        text = stringResource(
                            if (isMcp) R.string.ai_connector_url_mcp_format else R.string.ai_connector_url_api_format,
                            endpointUrl,
                        ),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = { copyText(context, "NavAI URL", endpointUrl) },
                        modifier = Modifier.size(28.dp),
                    ) {
                        Icon(
                            Icons.Default.ContentCopy,
                            contentDescription = stringResource(R.string.ai_connector_copy_url),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(R.string.ai_connector_last_used_format, lastUsedText),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = stringResource(R.string.ai_connector_calls_format, profile.callCount),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                horizontalArrangement = Arrangement.End,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (!isRevoked) {
                    IconButton(
                        onClick = { copyText(context, "NavAI Token", profile.token) },
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = stringResource(R.string.ai_connector_copy_token), modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onRotate, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.ai_settings_rotate_token), modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onRevoke, modifier = Modifier.size(34.dp)) {
                        Icon(
                            Icons.Default.Block,
                            contentDescription = stringResource(R.string.ai_connector_revoke),
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                } else {
                    IconButton(onClick = onRemoveRevoked, modifier = Modifier.size(34.dp)) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = stringResource(R.string.ai_connector_remove_row),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

internal fun copyText(context: Context, label: String, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(context, R.string.url_copied, Toast.LENGTH_SHORT).show()
}
