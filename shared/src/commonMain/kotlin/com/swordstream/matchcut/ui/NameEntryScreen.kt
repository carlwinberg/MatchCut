package com.swordstream.matchcut.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** Max name length — mirrors the server's NamePolicy.MAX_LENGTH (MCG-91). */
const val MAX_NAME_LENGTH = 20

/**
 * Arcade name entry (MCG-91): the "enter your name" beat shown the first time a run
 * finishes (and reachable later to edit). Calm, on-brand styling rather than literal
 * arcade pixels. The server is the authoritative moderation gate, so [error] carries
 * the server's rejection reason back to the field; [submitting] disables the control
 * while the round-trip is in flight.
 */
@Composable
fun NameEntryScreen(
    initial: String,
    postRun: Boolean,
    error: String?,
    submitting: Boolean,
    onSubmit: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    Surface(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize().padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                if (postRun) "Nice run." else "Your name",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                "Enter your name for the leaderboard.",
                style = RevealStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(28.dp))

            var text by remember { mutableStateOf(initial) }
            val trimmed = text.trim()
            OutlinedTextField(
                value = text,
                onValueChange = { raw ->
                    // single line, capped to the server's limit so the field can't
                    // outrun what moderation will accept.
                    val cleaned = raw.replace("\n", "")
                    if (cleaned.length <= MAX_NAME_LENGTH) text = cleaned
                },
                singleLine = true,
                isError = error != null,
                enabled = !submitting,
                label = { Text("Name") },
                supportingText = {
                    Text(error ?: "${trimmed.length}/$MAX_NAME_LENGTH")
                },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(20.dp))

            Button(
                onClick = { onSubmit(trimmed) },
                enabled = trimmed.isNotEmpty() && !submitting,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (submitting) "Saving…" else "Save")
            }
            Spacer(Modifier.height(8.dp))
            TextButton(
                onClick = onDismiss,
                enabled = !submitting,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (postRun) "Skip for now" else "Cancel")
            }
        }
    }
}
