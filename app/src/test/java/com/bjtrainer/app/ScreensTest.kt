package com.bjtrainer.app

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/** Drives the real screens and saves what they look like in app/build/screens. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h740dp-xhdpi")
class ScreensTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun shot(name: String) {
        rule.waitForIdle()
        rule.runOnUiThread {
            val v = rule.activity.window.decorView
            val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
            v.draw(Canvas(b))
            File("build/screens").mkdirs()
            File("build/screens/$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    private fun tap(text: String) { rule.onNodeWithText(text).performClick(); settle() }

    private fun settle() {
        // The pause between cards runs on Robolectric's clock, which only moves when told to.
        rule.waitForIdle()
        repeat(150) { if (rule.activity.vm.table?.automatic == true) elapse(1500) }
        ShadowLooper.idleMainLooper()
        rule.waitForIdle()
    }

    private fun elapse(ms: Long) = ShadowLooper.idleMainLooper(ms, TimeUnit.MILLISECONDS)

    private fun cardsOut() = rule.activity.vm.table!!.let { t -> t.dealer.size + t.hands.sumOf { it.cards.size } }

    private fun start(order: String, settings: Settings = Settings(others = 0)) {
        rule.runOnUiThread {
            rule.activity.vm.update(settings)
            rule.activity.vm.start(Game(settings.rules, Random(3)).apply {
                shoe.stack(order.split(" ").mapIndexed { i, c ->
                    Card(when (c) { "A" -> 1; "J" -> 11; "Q" -> 12; "K" -> 13; else -> c.toInt() }, Suit.entries[i % 4])
                })
            })
        }
    }

    @Test fun homeAndSettings() {
        shot("home")
        rule.onNodeWithText("8").performScrollTo().performClick()
        rule.onNodeWithText("8 decks, 416 cards").assertExists()
        assertEquals(8, rule.activity.vm.settings.rules.decks)
        tap("Start playing")
        rule.onNodeWithText("Deal").assertIsDisplayed()
        shot("ready")
    }

    @Test fun countIsHiddenThenRevealed() {
        start("10 10 6 7 5")
        tap("Deal")
        assertEquals(2, rule.onAllNodesWithText("?").fetchSemanticsNodes().size)
        rule.onNodeWithText("Shoe was shuffled, count starts at 0").assertIsDisplayed()
        shot("hidden")
        tap("Book")
        rule.onNodeWithText("Hard 16 against 10: surrender").assertIsDisplayed()
        shot("book")
        tap("Back")
        tap("Stand")
        assertEquals(0, rule.onAllNodesWithText("?").fetchSemanticsNodes().size)
        rule.onNodeWithText("Count went from 0 to −1 (−1 this round)").assertIsDisplayed()
        rule.onNodeWithText("Hard 16 against 10: you stood, the book says surrender").assertIsDisplayed()
        shot("revealed")
        tap("Next round")
        if (rule.activity.vm.table!!.phase != Phase.DONE) {
            assertEquals(2, rule.onAllNodesWithText("?").fetchSemanticsNodes().size)
        }
    }

    @Test fun visibleCountAndSplits() {
        start("8 6 8 10 8 8 3 2 5 10 10 10", Settings(others = 0, showCount = true))
        tap("Deal"); tap("Split"); tap("Split"); tap("Split")
        assertEquals(4, rule.activity.vm.table!!.hands.size)
        shot("split")
        while (rule.activity.vm.table!!.phase == Phase.PLAYER) tap("Hit")
        shot("split-done")
    }

    @Test fun quizHoldsTheRevealUntilAnswered() {
        start("10 6 9 10 K", Settings(others = 0, quiz = true))
        tap("Deal"); tap("Stand")
        assertEquals(2, rule.onAllNodesWithText("?").fetchSemanticsNodes().size)
        shot("quiz")
        tap("−1"); tap("Check")
        rule.onNodeWithText("You said −1, the count is −2").assertIsDisplayed()
        shot("quiz-answered")
    }

    @Test fun insurance() {
        start("10 A 9 5")
        tap("Deal")
        rule.onNodeWithText("Dealer shows an ace. Take insurance?").assertIsDisplayed()
        shot("insurance")
        tap("No")
        rule.onNodeWithText("Stand").assertIsDisplayed()
    }

    @Test fun countOnlyAsksAfterTheRound() {
        rule.onNodeWithText("Count only").performClick()
        shot("home-count")
        start("10 9 8 7 6 5 4 6 10 9 8 7 6 5 4 10", Settings(mode = Mode.COUNT, cpuPlayers = 7))
        rule.onNodeWithText("Deal").performClick()
        elapse(100); assertEquals("no rush for the first card", 0, cardsOut())
        elapse(1500); assertEquals(1, cardsOut())
        elapse(1500); assertEquals(2, cardsOut())
        rule.onNodeWithText("Pause").performClick()
        elapse(20_000); assertEquals("paused", 2, cardsOut())
        rule.onNodeWithText("Continue").performClick()
        elapse(4600); assertEquals(5, cardsOut())
        rule.onNodeWithText("Book").performClick()
        rule.waitForIdle(); elapse(20_000); assertEquals("nothing is dealt behind the book", 5, cardsOut())
        rule.onNodeWithText("Back").performClick()
        rule.waitForIdle(); elapse(12_000)
        shot("count-dealing")
        settle()
        rule.onNodeWithText("What's the running count?").assertIsDisplayed()
        shot("count-quiz")
        rule.runOnUiThread { rule.activity.vm.answer(rule.activity.vm.table!!.runningCount) }
        rule.waitForIdle()
        rule.onNodeWithText("Next round").assertIsDisplayed()
        shot("count-done")
    }

    @Test fun twoHandsWithOtherPlayers() {
        start("10 9 8 7 10 6 9 8 5 7 7", Settings(ownHands = 2, others = 3))
        tap("Deal")
        assertEquals(1, rule.activity.vm.table!!.active)
        shot("multi")
        tap("Stand")
        assertEquals(2, rule.activity.vm.table!!.active)
        tap("Stand")
        rule.onNodeWithText("Next round").assertIsDisplayed()
        shot("multi-done")
    }

    @Test fun flashStopsAtRandomAndAsks() {
        rule.onNodeWithText("Flash").performClick()
        shot("home-flash")
        rule.runOnUiThread {
            rule.activity.vm.update(Settings(mode = Mode.FLASH, flashMs = 500))
            rule.activity.vm.start(FlashDrill(6, 75, Random(5)))
        }
        val vm = rule.activity.vm
        rule.onNodeWithText("Start flashing").performClick()
        elapse(1100)
        assertEquals(1, vm.flash!!.cards.size)
        shot("flash-card")
        rule.onNodeWithText("Pause").performClick()
        elapse(10_000); assertEquals(1, vm.flash!!.cards.size)
        rule.onNodeWithText("Continue").performClick()
        repeat(100) { if (vm.flash!!.running) elapse(620) }
        assertEquals(null, vm.flashCard)
        assertEquals(2, rule.onAllNodesWithText("?").fetchSemanticsNodes().size)
        rule.onNodeWithText("What's the running count?").assertIsDisplayed()
        shot("flash-quiz")
        val first = vm.flash!!.runningCount
        rule.runOnUiThread { vm.answerFlash(first) }
        rule.waitForIdle()
        rule.onNodeWithText("Session: counts right 1/1").assertIsDisplayed()
        shot("flash-done")
        rule.onNodeWithText("Keep going").performClick()
        rule.waitForIdle()
        assertEquals("the count carries on", first, vm.flash!!.countAtStart)
        rule.onNodeWithText("Settings").performClick()
        rule.onNodeWithText("Resume").performClick()
        rule.onNodeWithText("Pause").assertIsDisplayed()
    }
}
