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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.unit.dp
import com.swordstream.matchcut.pack.PackOption
import com.swordstream.matchcut.pack.PackQuestion
import com.swordstream.matchcut.ui.theme.MatchCutSurface
import com.swordstream.matchcut.ui.theme.matchCut
import com.swordstream.matchcut.ui.theme.matchCutType

/** Reveal state for the current question (null until answered). */
data class Reveal(
    val chosenOptionId: String,
    val correctOptionId: String,
    val whyHeadline: String, // "why it's Sunset Boulevard"
    val explanation: String,
)

/**
 * The play / question screen — *the auditorium* (MCG-161). You answer in the dark:
 * a caps running header (`Q1 / 10 · FILM-NOIR`) over a thin rule, the prompt in
 * Newsreader, and the options as a hairline-rule-separated list (not cards), each row
 * a Fraunces option letter + Newsreader text. Selection is calm and tungsten-marked —
 * a tungsten top-rule and a small dot — then a quiet Confirm commits it; nothing is
 * colour-coded before the reveal, and there is no buzzer. All ten text-only question
 * types route through this one layout. Stateless and fully offline — the session drives
 * it (MCG-42); [reveal] non-null shows the (interim) answered state until MCG-162
 * promotes it to the lit page.
 */
@Composable
fun PlayScreen(
    question: PackQuestion,
    questionNumber: Int,
    totalQuestions: Int,
    streak: Int,
    reveal: Reveal?,
    theme: String?,
    onAnswer: (optionId: String) -> Unit,
    onNext: () -> Unit,
) {
    EditorialScreen(MatchCutSurface.Auditorium) {
        val colors = MaterialTheme.matchCut
        val type = MaterialTheme.matchCutType

        // Selection resets per question; cleared once the answer is in (reveal != null).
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
            // carries the live streak as a tabular figure rather than an invented clock.
            if (streak > 0) {
                Text("✓ $streak", style = type.figure, color = colors.correct)
            }
        }
        Spacer(Modifier.height(12.dp))
        HairlineRule()
        Spacer(Modifier.height(28.dp))

        Text(question.prompt.trim(), style = type.prompt, color = colors.textPrimary)
        Spacer(Modifier.height(28.dp))

        question.options.forEachIndexed { i, option ->
            if (i > 0) HairlineRule()
            OptionRow(
                option = option,
                isSelected = selected == option.id,
                reveal = reveal,
                onClick = { if (reveal == null) selected = option.id },
            )
        }
        HairlineRule()

        if (reveal == null) {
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
        } else {
            // Interim answered state on the Auditorium surface; MCG-162 replaces this with
            // the dark→paper match cut into the lit-page reveal.
            Spacer(Modifier.height(24.dp))
            InterimReveal(reveal)
            Spacer(Modifier.height(28.dp))
            EditorialButton("Next", onClick = onNext, filled = false, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(24.dp))
        }
    }
}

/**
 * One option as a row in a rule-separated list. Pre-reveal: unselected rows recede to
 * ash; the selected row lifts to the reading colour with a tungsten top-rule and a
 * tungsten dot. Post-reveal: the correct row is quietly marked celadon and everything
 * else recedes — never red.
 */
@Composable
private fun OptionRow(
    option: PackOption,
    isSelected: Boolean,
    reveal: Reveal?,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.matchCut
    val type = MaterialTheme.matchCutType

    val isCorrect = reveal != null && option.id == reveal.correctOptionId
    val isChosenWrong = reveal != null && option.id == reveal.chosenOptionId && !isCorrect
    val marked = if (reveal == null) isSelected else isCorrect

    val textColor = when {
        reveal == null && isSelected -> colors.textPrimary
        reveal == null -> colors.textRecede
        isCorrect -> colors.correct
        else -> colors.textRecede
    }
    val accent = if (isCorrect) colors.correct else colors.spot

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (reveal == null) Modifier.clickable(onClick = onClick) else Modifier)
            // A tungsten (or celadon, once revealed) top-rule marks the live row.
            .drawBehind { if (marked) drawRect(accent, size = size.copy(height = 2.dp.toPx())) }
            .alpha(if (reveal != null && !isCorrect && !isChosenWrong) 0.55f else 1f)
            .padding(vertical = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            option.id.lowercase(),
            style = type.numeral,
            color = if (marked) accent else colors.textRecede,
            modifier = Modifier.width(30.dp),
        )
        Text(option.text, modifier = Modifier.weight(1f), style = type.body, color = textColor)
        when {
            marked -> Box(Modifier.size(7.dp).clip(CircleShape).drawBehind { drawRect(accent) })
            isChosenWrong -> Text("your pick", style = type.label, color = colors.textRecede)
        }
    }
}

/** Calm interim reveal (transitional — see MCG-162): celadon tick line, Fraunces "why", serif prose. */
@Composable
private fun InterimReveal(reveal: Reveal) {
    val colors = MaterialTheme.matchCut
    val type = MaterialTheme.matchCutType
    HairlineRule(color = colors.spot)
    Spacer(Modifier.height(18.dp))
    Text(
        reveal.whyHeadline.replaceFirstChar { it.uppercase() },
        style = type.revealHeadline,
        color = colors.textPrimary,
    )
    Spacer(Modifier.height(12.dp))
    Text(reveal.explanation.trim(), style = type.body, color = colors.textSecondary)
}
