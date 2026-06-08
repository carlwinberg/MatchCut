package com.swordstream.matchcut.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.swordstream.matchcut.pack.PackOption
import com.swordstream.matchcut.pack.PackQuestion

/** Reveal state for the current question (null until answered). */
data class Reveal(
    val chosenOptionId: String,
    val correctOptionId: String,
    val whyHeadline: String, // "why it's Sunset Boulevard"
    val explanation: String,
)

/**
 * The play/reveal screen (MCG-41). Calm by design: a quiet tick + streak on
 * correct, wrong options DIM rather than turn red, and the explanation lands in
 * serif under a "why it's X" headline. Stateless — the session drives it (MCG-42).
 */
@Composable
fun PlayScreen(
    question: PackQuestion,
    questionNumber: Int,
    totalQuestions: Int,
    streak: Int,
    reveal: Reveal?,
    onAnswer: (optionId: String) -> Unit,
    onNext: () -> Unit,
) {
    Surface(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 56.dp, bottom = 20.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    "Question $questionNumber of $totalQuestions",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelLarge,
                )
                if (streak > 0) {
                    Text("✓ streak $streak", color = CalmCorrect, fontWeight = FontWeight.Medium)
                }
            }

            Text(
                question.prompt.trim(),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(28.dp))

            question.options.forEach { option ->
                OptionCard(option, reveal, enabled = reveal == null, onClick = { onAnswer(option.id) })
                Spacer(Modifier.height(12.dp))
            }

            if (reveal != null) {
                Spacer(Modifier.height(20.dp))
                WhyPanel(reveal)
                Spacer(Modifier.height(28.dp))
                Button(onClick = onNext, modifier = Modifier.align(Alignment.End)) { Text("Next") }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun OptionCard(option: PackOption, reveal: Reveal?, enabled: Boolean, onClick: () -> Unit) {
    val isCorrect = reveal != null && option.id == reveal.correctOptionId
    val isChosenWrong = reveal != null && option.id == reveal.chosenOptionId && !isCorrect
    val dim = reveal != null && !isCorrect // wrong options fade; never red

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isCorrect) CalmCorrect.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier)
            .alpha(if (dim) 0.45f else 1f),
    ) {
        Row(modifier = Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(option.text, modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurface)
            when {
                isCorrect -> Text("✓", color = CalmCorrect, fontWeight = FontWeight.Bold)
                isChosenWrong -> Text("your pick", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun WhyPanel(reveal: Reveal) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(20.dp)) {
            Text(
                reveal.whyHeadline,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(10.dp))
            Text(reveal.explanation.trim(), style = RevealStyle, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}
