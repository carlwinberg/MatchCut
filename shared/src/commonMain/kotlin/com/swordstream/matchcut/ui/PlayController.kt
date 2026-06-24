package com.swordstream.matchcut.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.swordstream.matchcut.engine.QuizEngine
import com.swordstream.matchcut.engine.SessionResult
import com.swordstream.matchcut.pack.Pack

/**
 * Bridges the [QuizEngine] (imperative) to Compose state (MCG-42). Holds one
 * session over a pack and exposes the current question, reveal, streak, and the
 * end-of-session result as observable state. The engine persists answers/timing
 * as it goes (MCG-36/38); this just drives the UI.
 */
class PlayController(
    engine: QuizEngine,
    pack: Pack,
    private val todayIso: String? = null,
) {
    private val session = engine.start(pack)
    private var index = 0

    // Issue meta echoed on the reveal verdict plate (MCG-162), derived once from the pack.
    private val issueNumber = issueNumberFromPackId(pack.id)
    private val theme = pack.theme

    val total: Int = session.total

    var question by mutableStateOf(session.current())
        private set
    var reveal by mutableStateOf<Reveal?>(null)
        private set
    var streak by mutableStateOf(0)
        private set
    // Running right/wrong tally so the score never hides (MCG-165). Updated as each
    // question is answered; the play header and the reveal both read these.
    var correct by mutableStateOf(0)
        private set
    var wrong by mutableStateOf(0)
        private set
    var result by mutableStateOf<SessionResult?>(null)
        private set

    val questionNumber: Int get() = index + 1

    fun answer(optionId: String) {
        if (reveal != null) return // already answered this question
        val current = question
        val outcome = session.answer(optionId)
        streak = session.streak
        correct = session.correct
        wrong = session.answered - session.correct
        val correctText = current.options.first { it.id == outcome.correctOptionId }.text
        val chosenText = current.options.first { it.id == outcome.chosenOptionId }.text
        reveal = Reveal(
            chosenOptionId = outcome.chosenOptionId,
            correctOptionId = outcome.correctOptionId,
            correctTitle = correctText,
            // What the player actually picked — surfaced on a wrong reveal so being wrong
            // registers against the right answer (MCG-165).
            chosenTitle = chosenText,
            isCorrect = outcome.chosenOptionId == outcome.correctOptionId,
            streak = session.streak,
            explanation = current.explanation,
            source = current.source,
            // Type-only TMDB fact caption — decoration on the reveal, nothing depends on
            // it (the no-media-surface invariant holds).
            entityCaption = current.entity?.let { "${it.title} · ${it.year}" },
            // The just-answered question is the current sprocket cell (1-based).
            questionIndex = index + 1,
            questionCount = session.total,
            issueNumber = issueNumber,
            theme = theme,
        )
    }

    fun next() {
        reveal = null
        index += 1
        if (session.isFinished) {
            if (result == null) result = session.finish(todayIso)
        } else {
            question = session.current()
        }
    }
}
