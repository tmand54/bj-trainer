package com.bjtrainer.app

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlin.math.abs

@Composable
fun TableScreen(vm: TrainerViewModel) {
    val t = vm.table ?: return
    val s = vm.settings
    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp)) {
        TopBar(vm, book = true)
        CountRail(t.runningCount, t.unseen, vm.countShown)
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            if (t.phase == Phase.READY) {
                Text(
                    "Fresh ${if (s.rules.decks == 1) "deck" else "${s.rules.decks}-deck shoe"}, count is 0. " +
                        if (s.countOnly) "Deal when you're ready, and count every card as it lands."
                        else "Set your bet and deal when you're ready.",
                    Modifier.padding(top = 24.dp), color = Felt.muted, fontSize = 17.sp, lineHeight = 24.sp,
                )
            } else {
                if (t.reshuffled) {
                    Text(
                        "The shoe ran out and the discards were shuffled back in. Count only the cards on the table.",
                        color = Felt.brass, fontSize = 16.sp,
                    )
                } else if (t.shuffled) {
                    Text("Shoe was shuffled, count starts at 0", color = Felt.brass, fontSize = 16.sp)
                }
                DealerArea(t, vm.countShown)
                PlayerArea(t, vm.countShown)
            }
        }
        Column(Modifier.fillMaxWidth().padding(bottom = 12.dp)) { Controls(vm, t) }
    }
}

@Composable
fun TopBar(vm: TrainerViewModel, book: Boolean) {
    val s = vm.settings
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        BarButton("Settings") { vm.back() }
        Box(Modifier.weight(1f))
        BarButton(if (s.showCount) "Hide count" else "Show count") {
            vm.update(s.copy(showCount = !s.showCount))
        }
        if (book) BarButton("Book") { vm.open(Screen.BOOK) }
    }
}

@Composable
fun ShuffleNotice() = Text(
    "Shoe was shuffled, count starts at 0", Modifier.padding(top = 14.dp), color = Felt.brass, fontSize = 16.sp,
)

@Composable
private fun BarButton(text: String, onClick: () -> Unit) =
    TextButton(onClick, contentPadding = PaddingValues(horizontal = 10.dp)) { Text(text, fontSize = 15.sp) }

@Composable
fun CountRail(running: Int, unseen: Int, shown: Boolean) {
    val bg = if (shown) Felt.brass else Felt.raised
    val fg = if (shown) Felt.ink else Felt.text
    Row(
        Modifier.fillMaxWidth().background(bg, RoundedCornerShape(10.dp)).padding(vertical = 8.dp),
    ) {
        @Composable
        fun cell(label: String, value: String) = Column(
            Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(value, color = fg, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            Text(label, color = if (shown) Felt.ink else Felt.muted, fontSize = 13.sp)
        }
        cell("Running count", if (shown) running.signed() else "?")
        cell("Decks left", String.format(Locale.US, "%.1f", unseen / 52.0))
        cell("True count", if (shown) trueCount(running, unseen).signed() else "?")
    }
}

private fun Double.signed(): String {
    val text = String.format(Locale.US, "%.1f", abs(this))
    return if (text == "0.0") "0" else if (this > 0) "+$text" else "−$text"
}

@Composable
private fun DealerArea(t: Table, countShown: Boolean) {
    val view = remember { BringIntoViewRequester() }
    LaunchedEffect(t.phase, t.latest) {
        if (t.phase == Phase.DEALER || t.latest?.hand == Spot.DEALER) view.bringIntoView()
    }
    Column(Modifier.bringIntoViewRequester(view)) {
        val visible = if (t.holeHidden) t.dealer.take(1) else t.dealer
        AreaLabel("Dealer", visible.totalText() + if (visible.total() > 21) "  Bust" else "", active = false)
        Cards(t.dealer, 62.dp, countShown, t.latestIn(Spot.DEALER), hideSecond = t.holeHidden)
    }
}

private fun List<Card>.totalText(): String = when {
    isEmpty() -> ""
    size == 1 && isSoft() -> "A"
    isSoft() && total() < 21 -> "soft ${total()}"
    else -> "${total()}"
}

/** "You", "You 2", "CPU 3", with a letter when the seat has split. */
private fun Table.nameOf(i: Int): String {
    val h = hands[i]
    val peers = hands.filter { it.cpu == h.cpu }.map { it.seat }.distinct()
    val base = if (h.cpu) "CPU ${peers.indexOf(h.seat) + 1}" else if (peers.size == 1) "You" else "You ${peers.indexOf(h.seat) + 1}"
    val first = hands.indexOfFirst { it.seat == h.seat }
    return if (hands.count { it.seat == h.seat } == 1) base else base + (if (base == "You") " " else "") + "abcd"[i - first]
}

private fun Hand.info(compact: Boolean): String {
    val end = if (bust) "Bust" else if (cpu) null else outcome?.label
    return listOfNotNull(
        // Little room in three columns, and the long results make the total redundant.
        if (compact && (outcome == Outcome.BLACKJACK || outcome == Outcome.SURRENDER) && !cpu) null else cards.totalText(),
        end,
        if (doubled && !cpu && !compact) "$$bet" else null,
    ).joinToString("  ")
}

@Composable
private fun PlayerArea(t: Table, countShown: Boolean) {
    val columns = if (t.hands.size == 1) 1 else if (t.hands.size <= 4) 2 else 3
    val width = when (columns) { 1 -> 62.dp; 2 -> 46.dp; else -> 38.dp }
    Column(verticalArrangement = Arrangement.spacedBy(if (columns == 3) 4.dp else 12.dp)) {
        t.hands.chunked(columns).forEachIndexed { r, row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEachIndexed { c, hand ->
                    val i = r * columns + c
                    val turn = t.phase == Phase.PLAYER && i == t.active
                    val view = remember { BringIntoViewRequester() }
                    LaunchedEffect(turn, t.latest) { if (turn || t.latest?.hand == i) view.bringIntoView() }
                    Column(Modifier.weight(1f).bringIntoViewRequester(view)) {
                        AreaLabel(
                            t.nameOf(i), hand.info(columns == 3), active = turn && t.hands.size > 1,
                            own = !hand.cpu, small = columns == 3,
                        )
                        Cards(hand.cards, width, countShown, latest = t.latestIn(i))
                    }
                }
                repeat(columns - row.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
}

/** Index of the newest card if it lies in hand [i], while cards are still coming. */
private fun Table.latestIn(i: Int): Int? = latest?.takeIf { it.hand == i && phase != Phase.DONE }?.card

@Composable
private fun AreaLabel(name: String, info: String, active: Boolean, own: Boolean = false, small: Boolean = false) {
    Row(Modifier.padding(bottom = if (small) 3.dp else 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            name, fontSize = if (small) 13.sp else 15.sp, maxLines = 1,
            color = if (active) Felt.brass else if (own) Felt.text else Felt.muted,
            fontWeight = if (active || own) FontWeight.Bold else FontWeight.Normal,
        )
        Text(
            info, Modifier.padding(start = if (small) 5.dp else 8.dp), maxLines = 1,
            fontSize = if (small) 13.sp else 16.sp, fontWeight = FontWeight.SemiBold,
        )
    }
}

/** A fanned row of cards, squeezed to fit, with each card's count value underneath once it is known. */
@Composable
private fun Cards(cards: List<Card>, width: Dp, showTags: Boolean, latest: Int?, hideSecond: Boolean = false) {
    val height = width * 1.42f
    BoxWithConstraints(
        Modifier.fillMaxWidth().height(height + 24.dp),
        contentAlignment = Alignment.TopStart,
    ) {
        val natural = if (cards.size <= 3) width + 6.dp else width * 0.62f
        val step = if (cards.size > 1) minOf(natural, (maxWidth - width) / (cards.size - 1)) else natural
        cards.forEachIndexed { i, card ->
            val hidden = hideSecond && i == 1
            val enter = remember(card, i) { Animatable(0f) }
            LaunchedEffect(enter) { enter.animateTo(1f, tween(220)) }
            Column(
                Modifier.offset(x = step * i).graphicsLayer {
                    alpha = enter.value
                    translationY = (enter.value - 1f) * 40.dp.toPx()
                },
            ) {
                if (hidden) CardBack(width, height) else CardFace(card, width, height, latest == i)
                if (showTags && !hidden) {
                    Text(
                        card.tag.signed(),
                        Modifier.width(minOf(step, width)).padding(top = 2.dp),
                        fontSize = if (width < 40.dp) 13.sp else 15.sp, fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center, softWrap = false,
                        color = if (card.tag == 0) Felt.muted else Felt.brass, maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
fun CardFace(card: Card, width: Dp, height: Dp, latest: Boolean) {
    val color = if (card.suit.red) Felt.red else Felt.ink
    val shape = RoundedCornerShape(6.dp)
    Box(
        Modifier.size(width, height).background(Felt.text, shape)
            // The newest card is outlined so the eye finds it at a full table.
            .then(if (latest) Modifier.border(3.dp, Felt.brass, shape) else Modifier.border(1.dp, Felt.ink.copy(alpha = 0.35f), shape))
            .clearAndSetSemantics { contentDescription = "${card.label} of ${card.suit.name.lowercase()}" },
    ) {
        // U+FE0E keeps the suits as text instead of emoji.
        val suit = card.suit.glyph + "\uFE0E"
        val big = width.value * 0.36f
        Text(
            card.label, Modifier.padding(start = 5.dp, top = 1.dp),
            color = color, fontSize = big.sp, lineHeight = (big * 1.15f).sp, fontWeight = FontWeight.Bold,
            letterSpacing = (-0.5).sp,
        )
        Text(
            suit, Modifier.align(Alignment.BottomEnd).padding(end = 5.dp, bottom = 2.dp),
            color = color, fontSize = (width.value * 0.5f).sp, lineHeight = (width.value * 0.55f).sp,
        )
    }
}

@Composable
private fun CardBack(width: Dp, height: Dp) {
    val shape = RoundedCornerShape(6.dp)
    Box(
        Modifier.size(width, height).background(Felt.red, shape).border(4.dp, Felt.text, shape)
            .clearAndSetSemantics { contentDescription = "Face-down card" },
    )
}

@Composable
private fun ColumnScope.Controls(vm: TrainerViewModel, t: Table) {
    when (t.phase) {
        Phase.READY -> BetAndDeal(vm, "Deal")
        Phase.INSURANCE -> {
            Text("Dealer shows an ace. Take insurance?", Modifier.padding(bottom = 10.dp), fontSize = 17.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BigButton("No", Modifier.weight(1f)) { vm.insure(false) }
                SmallButton("Yes, $${t.own.sumOf { it.bet } / 2}", Modifier.weight(1f).heightIn(min = 58.dp)) { vm.insure(true) }
            }
        }
        Phase.DONE -> if (vm.quizPending) Quiz(t) { vm.answer(it) } else {
            Result(vm, t)
            BetAndDeal(vm, "Next round")
        }
        else -> if (t.countOnly) {
            BigButton(if (vm.paused) "Continue" else "Pause", Modifier.fillMaxWidth()) { vm.togglePause() }
        } else {
            val allowed = vm.allowed()
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BigButton("Hit", Modifier.weight(1f), Action.HIT in allowed) { vm.act(Action.HIT) }
                BigButton("Stand", Modifier.weight(1f), Action.STAND in allowed) { vm.act(Action.STAND) }
            }
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(Action.DOUBLE, Action.SPLIT, Action.SURRENDER).forEach { a ->
                    if (a != Action.SURRENDER || vm.settings.rules.surrender) {
                        SmallButton(a.label, Modifier.weight(1f), a in allowed) { vm.act(a) }
                    }
                }
            }
        }
    }
}

@Composable
fun BigButton(text: String, modifier: Modifier, enabled: Boolean = true, onClick: () -> Unit) = Button(
    onClick, modifier.heightIn(min = 58.dp), enabled = enabled, shape = RoundedCornerShape(12.dp),
    colors = ButtonDefaults.buttonColors(
        disabledContainerColor = Felt.raised, disabledContentColor = Felt.muted.copy(alpha = 0.6f),
    ),
) { Text(text, fontSize = 19.sp, fontWeight = FontWeight.SemiBold) }

@Composable
private fun SmallButton(text: String, modifier: Modifier, enabled: Boolean = true, onClick: () -> Unit) = OutlinedButton(
    onClick, modifier.heightIn(min = 52.dp), enabled = enabled, shape = RoundedCornerShape(12.dp),
    contentPadding = PaddingValues(horizontal = 4.dp),
) { Text(text, fontSize = 16.sp, maxLines = 1) }

@Composable
fun Quiz(round: Any, onAnswer: (Int) -> Unit) {
    // Starts from 0, not the last count, so it doesn't give anything away.
    var count by remember(round) { mutableIntStateOf(0) }
    Text("What's the running count?", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
    Row(
        Modifier.fillMaxWidth().padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SmallButton("−5", Modifier.weight(1f)) { count -= 5 }
        SmallButton("−1", Modifier.weight(1f)) { count-- }
        Text(
            count.signed(), Modifier.weight(1.3f), textAlign = TextAlign.Center,
            fontSize = 32.sp, fontWeight = FontWeight.Bold,
        )
        SmallButton("+1", Modifier.weight(1f)) { count++ }
        SmallButton("+5", Modifier.weight(1f)) { count += 5 }
    }
    BigButton("Check", Modifier.fillMaxWidth()) { onAnswer(count) }
}

@Composable
fun GuessResult(guess: Int, count: Int) {
    val right = guess == count
    Text(
        if (right) "Your count was right: ${guess.signed()}"
        else "You said ${guess.signed()}, the count is ${count.signed()}",
        color = if (right) Felt.brass else Felt.alert, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
    )
}

@Composable
private fun Result(vm: TrainerViewModel, t: Table) {
    val guess = vm.guess
    Column(Modifier.padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (!t.countOnly) {
            val outcome = t.own.singleOrNull()?.outcome?.label ?: "Your hands"
            Text("$outcome, ${t.net.money()}", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
        if (guess != null) GuessResult(guess, t.runningCount)
        Text(
            "Count went from ${t.countAtStart.signed()} to ${t.runningCount.signed()} " +
                "(${(t.runningCount - t.countAtStart).signed()} this round)",
            fontSize = 16.sp,
        )
        if (vm.settings.flagMistakes) {
            t.mistakes.take(3).forEach {
                Text(
                    "${it.situation}: you ${it.chose}, the book says ${it.book}",
                    color = Felt.alert, fontSize = 15.sp, lineHeight = 20.sp,
                )
            }
            if (t.mistakes.size > 3) {
                Text("and ${t.mistakes.size - 3} more", color = Felt.alert, fontSize = 15.sp)
            }
        }
        val s = vm.session
        val stats = buildList {
            add(if (s.rounds == 1) "1 round" else "${s.rounds} rounds")
            if (!t.countOnly) add(s.net.money())
            if (vm.settings.flagMistakes && s.decisions > 0) {
                add("by the book ${(s.decisions - s.mistakes) * 100 / s.decisions}%")
            }
            if (s.quizzes > 0) add("counts right ${s.quizzesRight}/${s.quizzes}")
        }
        Text("Session: " + stats.joinToString(", "), color = Felt.muted, fontSize = 14.sp)
    }
}

private fun Int.money() = if (this > 0) "+$$this" else if (this < 0) "−$${-this}" else "$0"

@Composable
private fun BetAndDeal(vm: TrainerViewModel, label: String) {
    val s = vm.settings
    if (s.countOnly) {
        BigButton(label, Modifier.fillMaxWidth()) { vm.deal() }
        return
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        SmallButton("−", Modifier.width(52.dp), s.bet > 10) { vm.update(s.copy(bet = s.bet - 10)) }
        Column(Modifier.width(56.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("$${s.bet}", fontSize = 19.sp, fontWeight = FontWeight.Bold)
            Text(if (s.ownHands > 1) "Per hand" else "Bet", color = Felt.muted, fontSize = 13.sp)
        }
        SmallButton("+", Modifier.width(52.dp), s.bet < 500) { vm.update(s.copy(bet = s.bet + 10)) }
        BigButton(label, Modifier.weight(1f)) { vm.deal() }
    }
}
