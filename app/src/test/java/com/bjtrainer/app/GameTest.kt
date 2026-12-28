package com.bjtrainer.app

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GameTest {
    private fun cards(s: String) = s.split(" ").map { c ->
        Card(when (c) { "A" -> 1; "J" -> 11; "Q" -> 12; "K" -> 13; else -> c.toInt() }, Suit.SPADES)
    }

    /** Cards in deal order: you, dealer up, you, dealer hole, then draws. */
    private fun game(order: String, rules: Rules = Rules()) =
        Game(rules, Random(1)).apply { shoe.stack(cards(order)); deal(10); run() }

    private fun Game.run() { while (table.automatic) advance() }
    private fun Game.play(a: Action) { act(a); run() }

    @Test fun blackjackPaysThreeToTwo() {
        val g = game("A 5 K 6")
        assertEquals(Phase.DONE, g.table.phase)
        assertEquals(15, g.table.net)
        assertEquals("dealer only turns the hole card", 2, g.table.dealer.size)
        assertEquals(-1 + 1 - 1 + 1, g.table.runningCount)
    }

    @Test fun holeCardIsNotCountedUntilTurned() {
        val g = game("10 6 9 5 2")
        assertEquals(-1 + 1 + 0, g.table.runningCount)
        assertEquals("the face-down card is unseen too", g.shoe.remaining + 1, g.table.unseen)
        g.play(Action.STAND)
        // Dealer 6+5+2 then draws from the shuffled shoe.
        assertEquals((g.table.dealer + g.table.hands[0].cards).sumOf { it.tag }, g.table.runningCount)
        assertEquals(g.shoe.remaining, g.table.unseen)
    }

    @Test fun dealerPeeksAndInsurancePays() {
        val g = game("10 A 9 K")
        assertEquals(Phase.INSURANCE, g.table.phase)
        g.insure(true); g.run()
        assertEquals(0, g.table.net)
        assertEquals("insurance at a low count is a mistake", 1, g.table.mistakes.size)
        val h = game("10 A 9 K")
        h.insure(false); h.run()
        assertEquals(-10, h.table.net)
        assertTrue(h.table.mistakes.isEmpty())
    }

    @Test fun soft17FollowsTheRule() {
        val hits = game("10 6 10 A 4", Rules(hitSoft17 = true)); hits.play(Action.STAND)
        assertEquals(21, hits.table.dealer.total()); assertEquals(-10, hits.table.net)
        val stands = game("10 6 10 A 4", Rules(hitSoft17 = false)); stands.play(Action.STAND)
        assertEquals(17, stands.table.dealer.total()); assertEquals(10, stands.table.net)
    }

    @Test fun splitThenDouble() {
        // 8,8 v 6: split, 8+3 double gets 10 (21), 8+10 stands, dealer 6+10+10 busts.
        val g = game("8 6 8 10 3 10 10 10")
        g.play(Action.SPLIT)
        assertEquals(2, g.table.hands.size)
        g.play(Action.DOUBLE)
        assertEquals(1, g.table.active)
        g.play(Action.STAND)
        assertEquals(30, g.table.net)
        assertTrue(g.table.mistakes.isEmpty())
    }

    @Test fun splitAcesGetOneCardAndNoBlackjack() {
        val g = game("A 6 A 10 K 5 10")
        g.play(Action.SPLIT)
        assertEquals(Phase.DONE, g.table.phase)
        assertEquals(Outcome.WIN, g.table.hands[0].outcome)
        assertEquals(20, g.table.net)
    }

    @Test fun splitsStopAtFourHands() {
        val g = game("8 6 8 10 8 8 8 8 8 8")
        repeat(3) { g.play(Action.SPLIT) }
        assertEquals(4, g.table.hands.size)
        assertFalse(Action.SPLIT in g.allowed())
    }

    @Test fun surrenderLosesHalf() {
        val g = game("10 10 6 7")
        g.play(Action.SURRENDER)
        assertEquals(-5, g.table.net)
        assertTrue(g.table.mistakes.isEmpty())
    }

    @Test fun mistakesAreRecorded() {
        val g = game("10 10 6 7", Rules(surrender = false))
        g.play(Action.STAND)
        assertEquals(listOf(Mistake("Hard 16 against 10", "stood", "hit")), g.table.mistakes)
    }

    @Test fun bookSpotChecks() {
        fun advise(h: String, up: String, r: Rules, vararg no: Action) =
            Book(r).advise(cards(h), cards(up)[0], Action.entries.toSet() - no.toSet() -
                (if (cards(h).let { it.size == 2 && it[0].value == it[1].value }) emptySet() else setOf(Action.SPLIT)))
        val h17 = Rules(6, hitSoft17 = true); val s17 = Rules(6, hitSoft17 = false)
        assertEquals(Action.DOUBLE, advise("6 5", "A", h17))
        assertEquals(Action.HIT, advise("6 5", "A", s17))
        assertEquals(Action.DOUBLE, advise("A 7", "6", s17))
        assertEquals(Action.STAND, advise("A 7", "6", s17, Action.DOUBLE))
        assertEquals(Action.SURRENDER, advise("8 8", "A", h17))
        assertEquals(Action.SPLIT, advise("8 8", "A", s17))
        assertEquals(Action.SPLIT, advise("8 8", "A", h17.copy(surrender = false)))
        assertEquals(Action.STAND, advise("K 7", "A", h17.copy(surrender = false)))
        assertEquals(Action.SPLIT, advise("2 2", "2", h17))
        assertEquals(Action.HIT, advise("2 2", "2", h17.copy(doubleAfterSplit = false)))
        assertEquals(Action.DOUBLE, advise("5 3", "6", Rules(1)))
        assertEquals(Action.HIT, advise("5 3", "6", s17))
        assertEquals(Action.STAND, advise("10 J", "6", s17))
    }

    /**
     * Plays the book for a long time at every shoe size: the count must always equal the tags of the
     * cards seen since the shuffle, and the result must be in the range basic strategy gives.
     */
    @Test fun longRunByTheBook() {
        for (decks in listOf(1, 2, 4, 6, 8)) for (h17 in listOf(true, false)) {
            val g = Game(Rules(decks, hitSoft17 = h17), Random(decks))
            var seen = 0; var net = 0L; val rounds = 200_000
            repeat(rounds) {
                g.deal(10)
                if (g.table.shuffled) { seen = 0; assertEquals(0, g.table.countAtStart) }
                g.run()
                if (g.table.phase == Phase.INSURANCE) { g.insure(false); g.run() }
                while (g.table.phase == Phase.PLAYER) {
                    g.play(g.book.advise(g.table.hand!!.cards, g.table.dealer[0], g.allowed()))
                }
                assertEquals(Phase.DONE, g.table.phase)
                assertTrue(g.table.mistakes.isEmpty())
                seen += (g.table.dealer + g.table.hands.flatMap { it.cards }).sumOf { it.tag }
                assertEquals(seen, g.table.runningCount)
                net += g.table.net
            }
            val edge = net / (rounds * 10.0) * 100
            println("$decks decks, H17=$h17: ${"%.2f".format(edge)}% per hand")
            assertTrue("edge $edge%", edge in -1.6..1.0)
        }
    }

    @Test fun cardsGoRoundTheTable() {
        // CPU, you, you, CPU, dealer, then the second cards and the hole card.
        val g = Game(Rules(), Random(1)).apply { shoe.stack(cards("10 9 8 7 6 10 9 8 7 5")); deal(10, own = 2, others = 2) }
        repeat(5) { g.advance() }
        assertEquals(listOf(10, 9, 8, 7), g.table.hands.map { it.cards.single().value })
        assertEquals(Spot(Spot.DEALER, 0), g.table.latest)
        g.run()
        assertEquals(listOf(true, false, false, true), g.table.hands.map { it.cpu })
        assertEquals("the first CPU stands on 20 and it is your turn", 1, g.table.active)
        assertEquals(listOf(10, 9, 8, 7).map { it * 2 }, g.table.hands.map { it.total })
    }

    @Test fun onlyYourHandsPay() {
        // CPU 20, you 20, dealer 6+10+10 busts.
        val g = Game(Rules(), Random(1)).apply { shoe.stack(cards("10 10 6 10 10 10 10")); deal(10, own = 1, others = 1); run() }
        g.play(Action.STAND)
        assertEquals(10, g.table.net)
        assertEquals(1, g.table.decisions)
    }

    @Test fun insuranceCoversEveryHandYouPlay() {
        val g = Game(Rules(), Random(1)).apply { shoe.stack(cards("10 9 A 9 9 K")); deal(10, own = 2); run() }
        g.insure(true); g.run()
        assertEquals(0, g.table.net)
        assertEquals(20, g.table.insuranceNet)
    }

    @Test fun lastCardIsShownBeforeTheResult() {
        val g = game("10 6 9 10 K")
        g.act(Action.STAND); g.advance(); g.advance()
        assertEquals(26, g.table.dealer.total())
        assertEquals(Phase.DEALER, g.table.phase)
        g.advance()
        assertEquals(Phase.DONE, g.table.phase)
    }

    /** Count-only rounds need no input, and the count is right at every single step. */
    @Test fun cpuTablesKeepTheCount() {
        for (decks in listOf(1, 2, 6, 8)) for (players in listOf(1, 3, 7)) {
            val g = Game(Rules(decks), Random(decks * 10 + players))
            var before = 0; var ranOut = 0; val rounds = 8_000
            repeat(rounds) {
                g.deal(10, own = 0, others = players)
                if (g.table.shuffled) before = 0
                var steps = 0
                while (g.table.automatic) {
                    val last = g.table
                    g.advance()
                    val t = g.table
                    if (t.reshuffled) before = 0
                    val visible = t.hands.flatMap { it.cards } + if (t.holeHidden) t.dealer.take(1) else t.dealer
                    assertEquals(before + visible.sumOf { it.tag }, t.runningCount)
                    val shownBefore = last.hands.sumOf { it.cards.size } + last.dealer.size - if (last.holeHidden && last.dealer.size == 2) 1 else 0
                    assertTrue("one card at a time", visible.size - shownBefore in 0..1)
                    assertTrue(++steps < 200)
                }
                assertEquals(Phase.DONE, g.table.phase)
                if (g.table.reshuffled) ranOut++
                before = g.table.runningCount
            }
            assertTrue("shoe ran out $ranOut times at $decks decks, $players players", ranOut < rounds / 100)
        }
    }
}
