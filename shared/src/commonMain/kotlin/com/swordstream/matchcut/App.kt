package com.swordstream.matchcut

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.swordstream.matchcut.pack.PackEntity
import com.swordstream.matchcut.pack.PackOption
import com.swordstream.matchcut.pack.PackQuestion
import com.swordstream.matchcut.ui.MatchCutTheme
import com.swordstream.matchcut.ui.PlayScreen
import com.swordstream.matchcut.ui.Reveal

/**
 * Shared root Compose UI. For MCG-41 this hosts an interactive demo of the
 * play/reveal screen over a sample question; MCG-42 replaces it with a real
 * engine-driven session.
 */
@Composable
fun App() {
    MatchCutTheme {
        val question = remember { sampleQuestion() }
        var reveal by remember { mutableStateOf<Reveal?>(null) }
        var streak by remember { mutableStateOf(0) }

        PlayScreen(
            question = question,
            questionNumber = 1,
            totalQuestions = 5,
            streak = streak,
            reveal = reveal,
            onAnswer = { chosen ->
                val correct = question.options.first { it.isCorrect }
                streak = if (chosen == correct.id) streak + 1 else 0
                reveal = Reveal(
                    chosenOptionId = chosen,
                    correctOptionId = correct.id,
                    whyHeadline = "why it's ${correct.text}",
                    explanation = question.explanation,
                )
            },
            onNext = { reveal = null },
        )
    }
}

private fun sampleQuestion() = PackQuestion(
    id = "q1",
    type = "scene",
    difficulty = 1,
    prompt = "Which 1950 Wilder film narrates its own story from a dead man floating in a swimming pool?",
    explanation = "Joe Gillis tells it all from the pool — Wilder's gambit of letting the corpse narrate. " +
        "The studio shot a morgue framing device first, then cut it.",
    source = "Wilder/Brackett screenplay",
    entity = PackEntity(599, "movie", "Sunset Boulevard", 1950),
    options = listOf(
        PackOption("a", "Sunset Boulevard", isCorrect = true, ordinal = 1),
        PackOption("b", "Double Indemnity", isCorrect = false, ordinal = 2),
        PackOption("c", "Ace in the Hole", isCorrect = false, ordinal = 3),
        PackOption("d", "The Lost Weekend", isCorrect = false, ordinal = 4),
    ),
)
