package com.swordstream.matchcut.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import com.swordstream.matchcut.pack.PackOption
import com.swordstream.matchcut.pack.PackQuestion
import com.swordstream.matchcut.ui.theme.MatchCutSurface
import com.swordstream.matchcut.ui.theme.matchCut
import com.swordstream.matchcut.ui.theme.matchCutType

/**
 * The play / question screen — *the auditorium* (MCG-161). You answer in the dark:
 * a caps running header (`Q1 / 10 · FILM-NOIR`) over a thin rule, the prompt in
 * Newsreader, and the options as a hairline-rule-separated list (not cards), each row
 * a Fraunces option letter + Newsreader text. Selection is calm and tungsten-marked —
 * a tungsten top-rule and a small dot — then a quiet Confirm commits it; nothing is
 * colour-coded here and there is no buzzer. The reveal lives on its own lit page
 * (MCG-162), reached by a dark→paper match cut once [onAnswer] fires. All ten text-only
 * question types route through this one layout. Stateless and fully offline (MCG-42).
 */
@Composable
fun PlayScreen(
    question: PackQuestion,
    questionNumber: Int,
    totalQuestions: Int,
    correct: Int,
    wrong: Int,
    theme: String?,
    onAnswer: (optionId: String) -> Unit,
) {
    EditorialScreen(MatchCutSurface.Auditorium) {
        val colors = MaterialTheme.matchCut
        val type = MaterialTheme.matchCutType

        // Selection resets per question.
        var selected by remember(question.id) { mutableStateOf<String?>(null) }

        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val head = buildString {
                append("Q$questionNumber / $totalQuestions")
                theme?.let { append("   ·   ${it.replace('_', '-').uppercase()}") }
            }
            Text(head, style = type.label, color = colors.textSecondary)
            // No countdown timer exists in the engine state (timing is recorded for
            // re-scoring, never surfaced) and calm-by-design wins, so the right slot
            // carries the running ✓/× tally rather than an invented clock — at Q5 the
            // player can see they're, say, 3 right / 1 wrong (MCG-165). Hidden until the
            // first answer so Q1 opens clean.
            if (correct + wrong > 0) {
                ScoreTally(correct, wrong)
            }
        }
        Spacer(Modifier.height(12.dp))
        HairlineRule()
        Spacer(Modifier.height(28.dp))

        Text(question.prompt.trim(), style = type.prompt, color = colors.textPrimary)
        Spacer(Modifier.height(28.dp))

        question.options.forEachIndexed { i, option ->
            if (i > 0) HairlineRule()
            OptionRow(option = option, isSelected = selected == option.id, onClick = { selected = option.id })
        }
        HairlineRule()

        Spacer(Modifier.height(28.dp))
        EditorialButton(
            text = "Confirm",
            onClick = { selected?.let(onAnswer) },
            filled = false,
            enabled = selected != null,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        Text(
            if (selected == null) "Choose an answer" else "Tap confirm to lock it in",
            style = type.label,
            color = colors.textRecede,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        )
        Spacer(Modifier.height(24.dp))
    }
}

/**
 * One option as a row in a rule-separated list. Unselected rows recede to ash; the
 * selected row lifts to the reading colour with a tungsten top-rule and a tungsten dot.
 * Nothing here signals correctness — that is the lit page's job (MCG-162).
 */
@Composable
private fun OptionRow(option: PackOption, isSelected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.matchCut
    val type = MaterialTheme.matchCutType

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .drawBehind { if (isSelected) drawRect(colors.spot, size = Size(size.width, 2.dp.toPx())) }
            .padding(vertical = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            option.id.lowercase(),
            style = type.numeral,
            color = if (isSelected) colors.spot else colors.textRecede,
            modifier = Modifier.width(30.dp),
        )
        Text(
            option.text,
            modifier = Modifier.weight(1f),
            style = type.body,
            color = if (isSelected) colors.textPrimary else colors.textRecede,
        )
        if (isSelected) {
            Box(Modifier.size(7.dp).clip(CircleShape).drawBehind { drawRect(colors.spot) })
        }
    }
}
