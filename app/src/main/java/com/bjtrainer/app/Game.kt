package com.bjtrainer.app

import kotlin.random.Random

enum class Phase { READY, DEALING, INSURANCE, PLAYER, DEALER, DONE }

enum class Outcome(val label: String) {
    BLACKJACK("Blackjack"), WIN("Win"), PUSH("Push"), LOSE("Lose"), BUST("Bust"), SURRENDER("Surrendered")
}

/** Where a card lies: [hand] is an index into the hands, or [DEALER]. */
data class Spot(val hand: Int, val card: Int) {
    companion object { const val DEALER = -1 }
}

data class Hand(
    val cards: List<Card> = emptyList(),
    val bet: Int,
    /** Position at the table; split hands share one. */
    val seat: Int = 0,
    /** Played by the computer, by the book. */
    val cpu: Boolean = false,
    val fromSplit: Boolean = false,
    val stood: Boolean = false,
    val doubled: Boolean = false,
    val surrendered: Boolean = false,
    val outcome: Outcome? = null,
    val net: Int = 0,
) {
    val total get() = cards.total()
    val bust get() = total > 21
    val natural get() = cards.size == 2 && total == 21 && !fromSplit
    private val splitAce get() = fromSplit && cards.firstOrNull()?.rank == 1
    val finished
        get() = cards.size >= 2 && (stood || doubled || surrendered || total >= 21 || splitAce)
}

/** A decision that differed from the book. */
data class Mistake(val situation: String, val chose: String, val book: String)

/** Immutable snapshot of the table. */
data class Table(
    val phase: Phase = Phase.READY,
    val dealer: List<Card> = emptyList(),
    val holeHidden: Boolean = true,
    val hands: List<Hand> = emptyList(),
    val active: Int = 0,
    val insurance: Int = 0,
    val insuranceNet: Int = 0,
    val runningCount: Int = 0,
    val countAtStart: Int = 0,
    val unseen: Int = 0,
    val shuffled: Boolean = false,
    /** The shoe ran out during this round and the discards went back in. */
    val reshuffled: Boolean = false,
    /** The card shown most recently. */
    val latest: Spot? = null,
    val mistakes: List<Mistake> = emptyList(),
    val decisions: Int = 0,
) {
    val decksLeft get() = unseen / 52.0
    val trueCount get() = if (unseen == 0) 0.0 else runningCount / decksLeft
    val own get() = hands.filter { !it.cpu }
    /** Nobody at the table is played by the user. */
    val countOnly get() = hands.isNotEmpty() && hands.all { it.cpu }
    val net get() = own.sumOf { it.net } + insuranceNet
    val hand get() = hands.getOrNull(active)

    /** True when the next step needs no input from the player. */
    val automatic
        get() = phase == Phase.DEALING || phase == Phase.DEALER ||
            (phase == Phase.PLAYER && (hand!!.cpu || hand!!.cards.size < 2))
}

/**
 * Deals and scores rounds. Each call to [advance] makes one visible step (one card, or the hole card
 * turning over) so the UI can pace the cards for counting.
 */
class Game(val rules: Rules, random: Random = Random.Default) {
    internal val shoe = Shoe(rules.decks, random)
    val book = Book(rules)

    var table = Table(unseen = shoe.remaining, shuffled = true)
        private set

    /** Deals a round to [own] hands for the user, seated in the middle of [others] computer players. */
    fun deal(bet: Int, own: Int = 1, others: Int = 0) {
        require(own + others in 1..MAX_SEATS)
        check(table.phase == Phase.READY || table.phase == Phase.DONE)
        val used = shoe.size - shoe.remaining
        val shuffle = used * 100 >= shoe.size * rules.penetration || shoe.remaining < minCards(own + others)
        if (shuffle) shoe.refill(emptyList())
        val count = if (shuffle) 0 else table.runningCount
        table = Table(
            phase = Phase.DEALING,
            hands = List(own + others) { i ->
                Hand(bet = bet, seat = i, cpu = i !in others / 2 until others / 2 + own)
            },
            runningCount = count,
            countAtStart = count,
            unseen = shoe.remaining,
            shuffled = table.phase == Phase.READY || shuffle,
        )
    }

    fun allowed(): Set<Action> {
        val h = table.hand
        return if (table.phase != Phase.PLAYER || h == null || h.cpu) emptySet() else allowed(h)
    }

    private fun allowed(h: Hand): Set<Action> {
        if (h.cards.size < 2 || h.finished) return emptySet()
        return buildSet {
            add(Action.HIT)
            add(Action.STAND)
            if (h.cards.size == 2) {
                if (!h.fromSplit || rules.doubleAfterSplit) add(Action.DOUBLE)
                if (h.cards[0].value == h.cards[1].value && table.hands.count { it.seat == h.seat } < MAX_SPLIT) add(Action.SPLIT)
                if (rules.surrender && !h.fromSplit) add(Action.SURRENDER)
            }
        }
    }

    fun act(action: Action) {
        val allowed = allowed()
        if (action !in allowed) return
        val h = table.hand!!
        grade(h, action, allowed)
        play(h, action)
    }

    private fun play(h: Hand, action: Action) {
        when (action) {
            Action.HIT -> giveCard()
            Action.STAND -> setHand(h.copy(stood = true))
            Action.DOUBLE -> {
                setHand(h.copy(bet = h.bet * 2, doubled = true))
                giveCard()
            }
            Action.SPLIT -> {
                val split = h.cards.map { Hand(listOf(it), h.bet, h.seat, h.cpu, fromSplit = true) }
                table = table.copy(
                    hands = table.hands.take(table.active) + split + table.hands.drop(table.active + 1),
                )
            }
            Action.SURRENDER -> setHand(h.copy(surrendered = true))
        }
        moveOn()
    }

    /** The book never takes insurance, but the count does at +3 and up, so either is right there. */
    fun insure(take: Boolean) {
        if (table.phase != Phase.INSURANCE) return
        val wrong = take && table.trueCount < 3
        table = table.copy(
            insurance = if (take) table.own.sumOf { it.bet } / 2 else 0,
            decisions = table.decisions + 1,
            mistakes = if (wrong) table.mistakes + Mistake("Insurance", "took it", "decline") else table.mistakes,
        )
        afterPeek()
    }

    fun advance() {
        when (table.phase) {
            Phase.DEALING -> dealStep()
            Phase.PLAYER -> if (table.automatic) playerStep()
            Phase.DEALER -> dealerStep()
            else -> Unit
        }
    }

    private fun dealStep() {
        val seats = table.hands.size
        val dealt = table.dealer.size + table.hands.sumOf { it.cards.size }
        if (dealt % (seats + 1) == seats) {
            giveDealer(visible = dealt == seats)
        } else {
            table = table.copy(active = dealt % (seats + 1))
            giveCard()
        }
        if (table.dealer.size == 2) {
            // The book declines insurance, so computer players are never asked.
            if (table.dealer[0].rank == 1 && !table.countOnly) table = table.copy(phase = Phase.INSURANCE)
            else afterPeek()
        }
    }

    /** Plays on until something visible happens; standing shows no card, so it takes no step of its own. */
    private fun playerStep() {
        while (table.phase == Phase.PLAYER && table.automatic) {
            val h = table.hand!!
            if (h.cards.size < 2) {
                giveCard()
                moveOn()
                return
            }
            val action = book.advise(h.cards, table.dealer[0], allowed(h))
            play(h, action)
            if (action != Action.STAND) return
        }
    }

    private fun afterPeek() {
        if (table.dealer.total() == 21) {
            table = table.copy(phase = Phase.DEALER)
        } else {
            table = table.copy(phase = Phase.PLAYER)
            moveOn()
        }
    }

    private fun dealerStep() {
        if (table.holeHidden) {
            table = table.copy(
                holeHidden = false,
                runningCount = table.runningCount + table.dealer[1].tag,
                latest = Spot(Spot.DEALER, 1),
                unseen = shoe.remaining,
            )
        } else if (dealerDraws()) {
            giveDealer(visible = true)
        } else {
            // A step of its own, so the last card can be counted before the result shows.
            settle()
        }
    }

    private fun dealerDraws(): Boolean {
        val d = table.dealer
        if (table.hands.none { !it.bust && !it.surrendered && !it.natural }) return false
        return d.total() < 17 || (d.total() == 17 && d.isSoft() && rules.hitSoft17)
    }

    private fun settle() {
        val d = table.dealer
        val dealerNatural = d.size == 2 && d.total() == 21
        val hands = table.hands.map { h ->
            val outcome = when {
                h.surrendered -> Outcome.SURRENDER
                h.bust -> Outcome.BUST
                h.natural -> if (dealerNatural) Outcome.PUSH else Outcome.BLACKJACK
                dealerNatural -> Outcome.LOSE
                d.total() > 21 || h.total > d.total() -> Outcome.WIN
                h.total == d.total() -> Outcome.PUSH
                else -> Outcome.LOSE
            }
            val net = when (outcome) {
                Outcome.BLACKJACK -> h.bet * 3 / 2
                Outcome.WIN -> h.bet
                Outcome.PUSH -> 0
                Outcome.LOSE, Outcome.BUST -> -h.bet
                Outcome.SURRENDER -> -h.bet / 2
            }
            h.copy(outcome = outcome, net = net)
        }
        table = table.copy(
            phase = Phase.DONE,
            hands = hands,
            insuranceNet = if (dealerNatural) table.insurance * 2 else -table.insurance,
        )
    }

    private fun grade(h: Hand, action: Action, allowed: Set<Action>) {
        val up = table.dealer[0]
        val best = book.advise(h.cards, up, allowed)
        val upLabel = if (up.rank == 1) "A" else "${up.value}"
        val mistake = Mistake(
            "${describe(h.cards, Action.SPLIT in allowed)} against $upLabel",
            action.past,
            best.label.lowercase(),
        )
        table = table.copy(
            decisions = table.decisions + 1,
            mistakes = if (action == best) table.mistakes else table.mistakes + mistake,
        )
    }

    private fun moveOn() {
        val next = table.hands.indexOfFirst { !it.finished }
        table = if (next < 0) table.copy(phase = Phase.DEALER) else table.copy(active = next)
    }

    private fun giveDealer(visible: Boolean) {
        val card = draw(visible) // updates the table, so it has to run before the copy below
        table = table.copy(
            dealer = table.dealer + card,
            latest = if (visible) Spot(Spot.DEALER, table.dealer.size) else table.latest,
        )
    }

    private fun giveCard() {
        val card = draw(visible = true)
        val h = table.hand!!
        setHand(h.copy(cards = h.cards + card))
        table = table.copy(latest = Spot(table.active, h.cards.size))
    }

    private fun setHand(h: Hand) {
        table = table.copy(hands = table.hands.mapIndexed { i, old -> if (i == table.active) h else old })
    }

    private fun draw(visible: Boolean): Card {
        if (shoe.remaining == 0) reshuffleMidRound()
        val card = shoe.draw()
        table = table.copy(
            runningCount = table.runningCount + if (visible) card.tag else 0,
            // The face-down hole card still counts as unseen.
            unseen = shoe.remaining + if (!visible || (table.dealer.size >= 2 && table.holeHidden)) 1 else 0,
        )
        return card
    }

    /** The discards go back in, so the count restarts from the cards on the table. Rare: see [minCards]. */
    private fun reshuffleMidRound() {
        val inPlay = table.dealer + table.hands.flatMap { it.cards }
        shoe.refill(inPlay)
        val seen = if (table.holeHidden && table.dealer.size > 1) inPlay - table.dealer[1] else inPlay
        table = table.copy(runningCount = seen.sumOf { it.tag }, countAtStart = 0, reshuffled = true)
    }

    companion object {
        const val MAX_SEATS = 7
        private const val MAX_SPLIT = 4

        /** Fewest cards a round may start with, enough that running out mid-round is rare. */
        fun minCards(seats: Int) = 8 + 4 * (seats + 1)
    }
}
