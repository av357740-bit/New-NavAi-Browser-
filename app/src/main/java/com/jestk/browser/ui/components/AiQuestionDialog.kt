package com.jestk.browser.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jestk.browser.R
import com.jestk.browser.ai.AiQuestionController
import com.jestk.browser.engine.JsDialogController
import com.jestk.browser.engine.JsDialogKind

/** Ask-the-user popup with 2–3 pre-filled suggestions + manual input field (V6 F8). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiQuestionDialog() {
    val request by AiQuestionController.activeQuestion.collectAsStateWithLifecycle()
    val current = request ?: return
    var manualInput by remember(current.id) { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = { AiQuestionController.dismiss() },
        title = { Text(stringResource(R.string.ai_question_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(current.question)
                if (current.suggestions.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        current.suggestions.forEach { suggestion ->
                            FilterChip(
                                selected = manualInput == suggestion,
                                onClick = { AiQuestionController.submitAnswer(suggestion) },
                                label = { Text(suggestion) },
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = manualInput,
                    onValueChange = { manualInput = it },
                    placeholder = {
                        Text(current.placeholder.ifBlank { stringResource(R.string.ai_question_input_hint) })
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { AiQuestionController.submitAnswer(manualInput) },
                enabled = manualInput.isNotBlank(),
            ) {
                Text(stringResource(R.string.ai_question_send))
            }
        },
        dismissButton = {
            TextButton(onClick = { AiQuestionController.dismiss() }) {
                Text(stringResource(R.string.dismiss))
            }
        },
    )
}

/** Renders parked WebView alert/confirm/prompt JS dialogs safely from plain state (V6 F7). */
@Composable
fun JsDialogHost() {
    val dialog by JsDialogController.activeDialog.collectAsStateWithLifecycle()
    val current = dialog ?: return
    var inputValue by remember(current.id) { mutableStateOf(current.defaultPromptValue) }

    AlertDialog(
        onDismissRequest = { JsDialogController.cancel() },
        title = { Text(current.origin.ifBlank { stringResource(R.string.js_dialog_title) }) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(current.message)
                if (current.kind == JsDialogKind.PROMPT) {
                    OutlinedTextField(
                        value = inputValue,
                        onValueChange = { inputValue = it },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = { JsDialogController.confirm(inputValue) }) {
                Text(stringResource(android.R.string.ok))
            }
        },
        dismissButton = if (current.kind != JsDialogKind.ALERT) {
            {
                TextButton(onClick = { JsDialogController.cancel() }) {
                    Text(stringResource(android.R.string.cancel))
                }
            }
        } else {
            null
        },
    )
}
