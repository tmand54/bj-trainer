package com.bjtrainer.app

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.performClick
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
        repeat(60) {
            if (rule.activity.vm.table?.automatic == true) ShadowLooper.idleMainLooper(500, TimeUnit.MILLISECONDS)
        }
        ShadowLooper.idleMainLooper()
        rule.waitForIdle()
    }

    private fun start(order: String, settings: Settings = Settings()) {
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
        tap("2")
        rule.onNodeWithText("2 decks, 104 cards").assertExists()
        assertEquals(2, rule.activity.vm.settings.rules.decks)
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
        rule.onNodeWithText("Count went from 0 to −1 (−1 this hand)").assertIsDisplayed()
        rule.onNodeWithText("Hard 16 against 10: you stood, the book says surrender").assertIsDisplayed()
        shot("revealed")
        tap("Next hand")
        if (rule.activity.vm.table!!.phase != Phase.DONE) {
            assertEquals(2, rule.onAllNodesWithText("?").fetchSemanticsNodes().size)
        }
    }

    @Test fun visibleCountAndSplits() {
        start("8 6 8 10 8 8 3 2 5 10 10 10", Settings(showCount = true))
        tap("Deal"); tap("Split"); tap("Split"); tap("Split")
        assertEquals(4, rule.activity.vm.table!!.hands.size)
        shot("split")
        while (rule.activity.vm.table!!.phase == Phase.PLAYER) tap("Hit")
        shot("split-done")
    }

    @Test fun quizHoldsTheRevealUntilAnswered() {
        start("10 6 9 10 K", Settings(quiz = true))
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
}
