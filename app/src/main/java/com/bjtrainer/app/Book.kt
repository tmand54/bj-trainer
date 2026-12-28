package com.bjtrainer.app

data class Rules(
    val decks: Int = 6,
    /** Percent of the shoe dealt before it is shuffled. */
    val penetration: Int = 75,
    val hitSoft17: Boolean = true,
    val doubleAfterSplit: Boolean = true,
    val surrender: Boolean = true,
)

enum class Action(val label: String, val past: String) {
    HIT("Hit", "hit"),
    STAND("Stand", "stood"),
    DOUBLE("Double", "doubled"),
    SPLIT("Split", "split"),
    SURRENDER("Surrender", "surrendered"),
}

/** What the book says for one square of the chart, with the fallback when the first choice isn't allowed. */
data class Play(val first: Action, val fallback: Action)

data class BookRow(val key: String, val label: String, val plays: List<Play>)

/** Basic strategy for a given set of rules. */
class Book(private val rules: Rules) {
    private val table = when (rules.decks) {
        1 -> if (rules.hitSoft17) BookTables.decks1H17 else BookTables.decks1S17
        2 -> if (rules.hitSoft17) BookTables.decks2H17 else BookTables.decks2S17
        else -> if (rules.hitSoft17) BookTables.decks6H17 else BookTables.decks6S17
    }

    val hard = (17 downTo 5).map { t -> row("H$t", if (t == 17) "17+" else "$t") }
    val soft = (9 downTo 2).map { row("A$it", "A,$it") }
    val pairs = (listOf(1) + (10 downTo 2)).map { v ->
        val n = if (v == 1) "A" else "$v"
        row("P$v", "$n,$n")
    }
    private val rows = (hard + soft + pairs).associateBy { it.key }

    private fun row(key: String, label: String): BookRow {
        val codes = table.getValue(if (key[0] == 'P' && rules.doubleAfterSplit) key + "das" else key)
        return BookRow(key, label, codes.map(::play))
    }

    private fun play(code: Char): Play {
        val p = when (code) {
            'H' -> Play(Action.HIT, Action.HIT)
            'S' -> Play(Action.STAND, Action.STAND)
            'P' -> Play(Action.SPLIT, Action.HIT)
            'D' -> Play(Action.DOUBLE, Action.HIT)
            'd' -> Play(Action.DOUBLE, Action.STAND)
            'R' -> Play(Action.SURRENDER, Action.HIT)
            'r' -> Play(Action.SURRENDER, Action.STAND)
            'p' -> Play(Action.SURRENDER, Action.SPLIT)
            else -> error("bad code $code")
        }
        return if (p.first == Action.SURRENDER && !rules.surrender) Play(p.fallback, p.fallback) else p
    }

    /** Chart row used for [cards]; pairs that can no longer be split are played as their total. */
    fun rowFor(cards: List<Card>, canSplit: Boolean): BookRow {
        val t = cards.total()
        val key = when {
            canSplit -> "P${cards[0].value}"
            // Soft 12 only comes up as an unsplittable pair of aces: play it like the lowest soft hand.
            cards.isSoft() && t <= 20 -> "A${maxOf(t - 11, 2)}"
            else -> "H${t.coerceIn(5, 17)}"
        }
        return rows.getValue(key)
    }

    fun advise(cards: List<Card>, up: Card, allowed: Set<Action>): Action {
        val play = rowFor(cards, Action.SPLIT in allowed).plays[column(up)]
        return if (play.first in allowed) play.first else play.fallback
    }

    companion object {
        /** Column index for a dealer up card: 2..10 then ace. */
        fun column(up: Card) = if (up.rank == 1) 9 else up.value - 2
    }
}

fun describe(cards: List<Card>, asPair: Boolean): String = when {
    asPair && cards[0].rank == 1 -> "Pair of aces"
    asPair -> "Pair of ${cards[0].value}s"
    cards.isSoft() -> "Soft ${cards.total()}"
    else -> "Hard ${cards.total()}"
}
