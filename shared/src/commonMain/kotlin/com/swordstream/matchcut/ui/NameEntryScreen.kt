package com.swordstream.matchcut.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.swordstream.matchcut.ui.theme.MatchCutSurface
import com.swordstream.matchcut.ui.theme.matchCut
import com.swordstream.matchcut.ui.theme.matchCutType

/** Max name length — mirrors the server's NamePolicy.MAX_LENGTH (MCG-91). */
const val MAX_NAME_LENGTH = 20

/**
 * Arcade name entry (MCG-91), re-skinned for "Tungsten & Paper". Auditorium surface;
 * the "enter your name" beat shown the first time a run finishes (and reachable later to
 * edit). The server is the authoritative moderation gate, so [error] carries the server's
 * rejection reason back to the field; [submitting] disables the controls while the
 * round-trip is in flight.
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
    EditorialScreen(MatchCutSurface.Auditorium) {
        val colors = MaterialTheme.matchCut
        val type = MaterialTheme.matchCutType

        Spacer(Modifier.height(64.dp))
        Kicker(if (postRun) "Nice Run" else "Your Name")
        Spacer(Modifier.height(10.dp))
        Text(
            "Sign the standings.",
            style = type.title,
            color = colors.textPrimary,
        )
        Spacer(Modifier.height(28.dp))

        var text by remember { mutableStateOf(initial) }
        val trimmed = text.trim()
        OutlinedTextField(
            value = text,
            onValueChange = { raw ->
                // single line, capped to the server's limit so the field can't outrun
                // what moderation will accept.
                val cleaned = raw.replace("\n", "")
                if (cleaned.length <= MAX_NAME_LENGTH) text = cleaned
            },
            singleLine = true,
            isError = error != null,
            enabled = !submitting,
            textStyle = type.body,
            label = { Text("Name", style = type.label) },
            supportingText = { Text(error ?: "${trimmed.length}/$MAX_NAME_LENGTH", style = type.credit) },
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(20.dp))

        EditorialButton(
            text = if (submitting) "Saving…" else "Save",
            onClick = { onSubmit(trimmed) },
            enabled = trimmed.isNotEmpty() && !submitting,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        if (!submitting) {
            QuietAction(
                if (postRun) "Skip for now" else "Cancel",
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(24.dp))
    }
}
