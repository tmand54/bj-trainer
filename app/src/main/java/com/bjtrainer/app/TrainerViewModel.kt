package com.bjtrainer.app

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

enum class Mode(val label: String) { PLAY("Play"), COUNT("Count only"), FLASH("Flash") }

/** How many cards a flash run may last; the actual number is random. */
enum class FlashRun(val cards: IntRange) {
    SHORT(3..8), MEDIUM(5..15), LONG(10..30);

    val label get() = "${cards.first}–${cards.last}"
}

data class Settings(
    val rules: Rules = Rules(),
    val showCount: Boolean = false,
    val quiz: Boolean = false,
    val flagMistakes: Boolean = true,
    val bet: Int = 10,
    val mode: Mode = Mode.PLAY,
    val ownHands: Int = 1,
    val others: Int = 2,
    /** Players at the table in count-only mode. */
    val cpuPlayers: Int = 3,
    /** Pause between cards. */
    val cardMs: Int = 1500,
    /** How long each card is up in a flash drill. */
    val flashMs: Int = 1000,
    val flashRun: FlashRun = FlashRun.MEDIUM,
) {
    /** The computer plays every hand and the user only counts. */
    val countOnly get() = mode == Mode.COUNT
    val seats get() = if (countOnly) cpuPlayers else ownHands + others
}

enum class Screen { HOME, TABLE, FLASH, BOOK }

data class Session(
    val rounds: Int = 0,
    val net: Int = 0,
    val decisions: Int = 0,
    val mistakes: Int = 0,
    val quizzes: Int = 0,
    val quizzesRight: Int = 0,
)

class TrainerViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var settings by mutableStateOf(load())
        private set
    var table by mutableStateOf<Table?>(null)
        private set
    var session by mutableStateOf(Session())
        private set
    /** The player's answer to the count quiz for the hand just finished. */
    var guess by mutableStateOf<Int?>(null)
        private set
    /** Bottom to top; the last entry is on screen. */
    var screens by mutableStateOf(listOf(Screen.HOME))
        private set

    /** Paused by the user. */
    var paused by mutableStateOf(false)
        private set
    /** False while the app is in the background. */
    var visible by mutableStateOf(true)

    /** No cards are dealt while the user can't see them. */
    private fun held(screen: Screen) = paused || !visible || screens.last() != screen

    /** Waits [ms] with [screen] in view; time away from it doesn't count. */
    private suspend fun pace(screen: Screen, ms: Int) {
        do {
            snapshotFlow { held(screen) }.first { !it }
            delay(ms.toLong())
        } while (held(screen))
    }

    var flash by mutableStateOf<Flash?>(null)
        private set
    /** The card on screen in a flash drill, or null in the gap between cards. */
    var flashCard by mutableStateOf<Card?>(null)
        private set
    var flashGuess by mutableStateOf<Int?>(null)
        private set
    var flashAsked by mutableStateOf(0)
        private set
    var flashRight by mutableStateOf(0)
        private set
    private var drill: FlashDrill? = null
    private var flashing: Job? = null

    val flashQuizPending get() = flash?.stopped == true && !settings.showCount && flashGuess == null

    private var game: Game? = null
    private var dealing: Job? = null

    val canResume
        get() = if (settings.mode == Mode.FLASH) {
            flash != null && drill?.decks == settings.rules.decks && drill?.penetration == settings.rules.penetration
        } else {
            table != null && game?.rules == settings.rules
        }
    val quizPending
        get() = table.let { it?.phase == Phase.DONE && (settings.quiz || it.countOnly) } &&
            !settings.showCount && guess == null
    val countShown get() = settings.showCount || (table?.phase == Phase.DONE && !quizPending)

    fun allowed(): Set<Action> = game?.allowed().orEmpty()

    fun update(new: Settings) {
        settings = new
        prefs.edit()
            .putInt("decks", new.rules.decks)
            .putInt("penetration", new.rules.penetration)
            .putBoolean("h17", new.rules.hitSoft17)
            .putBoolean("das", new.rules.doubleAfterSplit)
            .putBoolean("surrender", new.rules.surrender)
            .putBoolean("showCount", new.showCount)
            .putBoolean("quiz", new.quiz)
            .putBoolean("flagMistakes", new.flagMistakes)
            .putInt("bet", new.bet)
            .putString("mode", new.mode.name)
            .putInt("flashMs", new.flashMs)
            .putString("flashRun", new.flashRun.name)
            .putInt("ownHands", new.ownHands)
            .putInt("others", new.others)
            .putInt("cpuPlayers", new.cpuPlayers)
            .putInt("cardMs", new.cardMs)
            .apply()
    }

    fun open(screen: Screen) { screens = screens + screen }

    fun back() { if (screens.size > 1) screens = screens.dropLast(1) }

    fun newShoe() {
        if (settings.mode == Mode.FLASH) start(FlashDrill(settings.rules.decks, settings.rules.penetration))
        else start(Game(settings.rules))
    }

    fun resume() = open(if (settings.mode == Mode.FLASH) Screen.FLASH else Screen.TABLE)

    internal fun start(new: FlashDrill) {
        flashing?.cancel()
        drill = new
        flash = new.state
        flashCard = null
        flashGuess = null
        flashAsked = 0
        flashRight = 0
        paused = false
        open(Screen.FLASH)
    }

    /** Flashes cards until the drill stops at random. */
    fun goFlash() {
        val d = drill ?: return
        if (d.state.running || flashQuizPending) return
        flashGuess = null
        paused = false
        d.go(settings.flashRun.cards)
        flash = d.state
        flashing = viewModelScope.launch {
            pace(Screen.FLASH, 1000)
            while (d.state.running) {
                flashCard = d.next()
                flash = d.state
                pace(Screen.FLASH, settings.flashMs)
                // A short gap, so two of the same card in a row still read as two cards.
                flashCard = null
                delay(120)
                d.stopIfDue()
                flash = d.state
            }
        }
    }

    fun answerFlash(count: Int) {
        val f = flash ?: return
        if (!flashQuizPending) return
        flashGuess = count
        flashAsked++
        if (count == f.runningCount) flashRight++
    }

    internal fun start(new: Game) {
        dealing?.cancel()
        game = new
        table = new.table
        guess = null
        paused = false
        session = Session()
        open(Screen.TABLE)
    }

    fun deal() {
        val g = game ?: return
        if (g.table.phase != Phase.READY && g.table.phase != Phase.DONE || quizPending) return
        guess = null
        paused = false
        if (settings.countOnly) g.deal(settings.bet, own = 0, others = settings.cpuPlayers)
        else g.deal(settings.bet, settings.ownHands, settings.others)
        run()
    }

    fun togglePause() { paused = !paused }

    fun act(action: Action) {
        game?.act(action)
        run()
    }

    fun insure(take: Boolean) {
        game?.insure(take)
        run()
    }

    fun answer(count: Int) {
        val t = table ?: return
        if (!quizPending) return
        guess = count
        session = session.copy(
            quizzes = session.quizzes + 1,
            quizzesRight = session.quizzesRight + if (count == t.runningCount) 1 else 0,
        )
    }

    /** Shows the new table, then keeps dealing until the player has something to decide. */
    private fun run() {
        val g = game ?: return
        table = g.table
        if (!g.table.automatic || dealing?.isActive == true) return
        dealing = viewModelScope.launch {
            while (g.table.automatic) {
                pace(Screen.TABLE, settings.cardMs)
                g.advance()
                table = g.table
            }
            if (g.table.phase == Phase.DONE) {
                val t = g.table
                session = session.copy(
                    rounds = session.rounds + 1,
                    net = session.net + t.net,
                    decisions = session.decisions + t.decisions,
                    mistakes = session.mistakes + t.mistakes.size,
                )
            }
        }
    }

    private fun load(): Settings {
        val d = Settings()
        return Settings(
            rules = Rules(
                decks = prefs.getInt("decks", d.rules.decks),
                penetration = prefs.getInt("penetration", d.rules.penetration),
                hitSoft17 = prefs.getBoolean("h17", d.rules.hitSoft17),
                doubleAfterSplit = prefs.getBoolean("das", d.rules.doubleAfterSplit),
                surrender = prefs.getBoolean("surrender", d.rules.surrender),
            ),
            showCount = prefs.getBoolean("showCount", d.showCount),
            quiz = prefs.getBoolean("quiz", d.quiz),
            flagMistakes = prefs.getBoolean("flagMistakes", d.flagMistakes),
            bet = prefs.getInt("bet", d.bet),
            // Version 1.1 stored only whether count-only mode was on.
            mode = Mode.entries.find { it.name == prefs.getString("mode", null) }
                ?: if (prefs.getBoolean("countOnly", false)) Mode.COUNT else d.mode,
            flashMs = prefs.getInt("flashMs", d.flashMs),
            flashRun = FlashRun.entries.find { it.name == prefs.getString("flashRun", null) } ?: d.flashRun,
            ownHands = prefs.getInt("ownHands", d.ownHands),
            others = prefs.getInt("others", d.others),
            cpuPlayers = prefs.getInt("cpuPlayers", d.cpuPlayers),
            cardMs = prefs.getInt("cardMs", d.cardMs),
        )
    }
}
