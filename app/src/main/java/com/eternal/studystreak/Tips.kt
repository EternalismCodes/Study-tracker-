package com.eternal.studystreak

import java.time.LocalDate

/** Study facts and focus tips, five words at most so they read at a glance. */
object Tips {
    private val all = listOf(
        "Sleep locks in memories.",
        "Testing yourself beats rereading.",
        "Spaced revision lasts longer.",
        "Phone away, focus stays.",
        "One task at a time.",
        "Teaching it reveals gaps.",
        "Short breaks restore attention.",
        "Write it from memory.",
        "Mix your problem types.",
        "Exercise helps memory too.",
        "Hardest topic, freshest mind.",
        "Small daily beats cramming.",
        "Mistakes show what's next.",
        "Recall first, then check.",
        "Sip water while studying.",
        "Set one clear goal.",
        "Lyrics compete with reading.",
        "Draw it, remember it.",
        "Ask why, not just what.",
        "Study builds problem solving.",
        "Practice makes recall faster.",
        "Reading grows your vocabulary.",
        "Learning keeps your brain flexible.",
        "Starting is the hardest part.",
        "Clear desk, fewer distractions.",
        "Revise before you forget.",
        "Examples make ideas stick.",
        "Tired? Sleep beats all-nighters."
    )

    /** A different starting point each day; [step] walks on from there. */
    fun at(step: Int): String = all[Math.floorMod(LocalDate.now().dayOfYear * 5 + step, all.size)]
}
