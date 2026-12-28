package com.bjtrainer.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val upCards = listOf("2", "3", "4", "5", "6", "7", "8", "9", "10", "A")

private fun Play.code() = when (first) {
    Action.HIT -> "H"
    Action.STAND -> "S"
    Action.SPLIT -> "P"
    Action.DOUBLE -> if (fallback == Action.STAND) "Ds" else "D"
    Action.SURRENDER -> when (fallback) {
        Action.STAND -> "Rs"
        Action.SPLIT -> "Rp"
        else -> "R"
    }
}

private fun Action.color() = when (this) {
    Action.HIT -> Color(0xFFBFE3C0)
    Action.STAND -> Color(0xFFF3B9AB)
    Action.DOUBLE -> Color(0xFFF2D27A)
    Action.SPLIT -> Color(0xFFA9CDEE)
    Action.SURRENDER -> Color(0xFFD9C8EA)
}

@Composable
fun BookScreen(vm: TrainerViewModel) {
    val rules = vm.settings.rules
    val book = remember(rules) { Book(rules) }

    // Mid-hand, mark the square for the hand being played.
    val t = vm.table?.takeIf { vm.canResume && Screen.TABLE in vm.screens && it.phase == Phase.PLAYER }
    val allowed = vm.allowed()
    val hand = t?.hand?.takeIf { allowed.isNotEmpty() }
    val here = hand?.let { book.rowFor(it.cards, Action.SPLIT in allowed).key to Book.column(t.dealer[0]) }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton({ vm.back() }) { Text("Back", fontSize = 16.sp) }
            Text("The book", Modifier.padding(start = 4.dp), fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp),
        ) {
            Text(rules.summary(), color = Felt.muted, fontSize = 14.sp, lineHeight = 19.sp)
            if (hand != null) {
                val up = t.dealer[0]
                Text(
                    "${describe(hand.cards, Action.SPLIT in allowed)} against ${if (up.rank == 1) "A" else up.value}: " +
                        book.advise(hand.cards, up, allowed).label.lowercase(),
                    Modifier.padding(top = 10.dp),
                    color = Felt.brass, fontSize = 18.sp, fontWeight = FontWeight.SemiBold,
                )
            }
            Legend(rules)
            Chart("Hard hands", book.hard, here)
            Chart("Soft hands", book.soft, here)
            Chart("Pairs", book.pairs, here)
            Text(
                "10s, jacks, queens and kings all count as 10. " +
                    "Never take insurance by the book. Counters take it when the true count is +3 or more.",
                Modifier.padding(top = 14.dp), color = Felt.muted, fontSize = 14.sp, lineHeight = 19.sp,
            )
            Title("Hi-Lo count values")
            Text(
                "2 to 6: +1\n7 to 9: 0\n10 to ace: −1",
                fontSize = 16.sp, lineHeight = 24.sp,
            )
            Text(
                "True count = running count ÷ decks left. The higher it is, the better the shoe is for you.",
                Modifier.padding(top = 8.dp, bottom = 28.dp),
                color = Felt.muted, fontSize = 14.sp, lineHeight = 19.sp,
            )
        }
    }
}

fun Rules.summary(): String = listOf(
    if (decks == 1) "1 deck" else "$decks decks",
    if (hitSoft17) "dealer hits soft 17" else "dealer stands on soft 17",
    if (doubleAfterSplit) "double after split" else "no double after split",
    if (surrender) "late surrender" else "no surrender",
).joinToString(", ")

@Composable
private fun Title(text: String) = Text(
    text, Modifier.padding(top = 20.dp, bottom = 6.dp), fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Legend(rules: Rules) {
    val items = buildList {
        add("H" to Action.HIT)
        add("S" to Action.STAND)
        add("P" to Action.SPLIT)
        add("D" to Action.DOUBLE)
        if (rules.surrender) add("R" to Action.SURRENDER)
    }
    FlowRow(
        Modifier.padding(top = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        items.forEach { (code, action) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(26.dp).background(action.color(), RoundedCornerShape(4.dp)),
                    contentAlignment = Alignment.Center,
                ) { Text(code, color = Felt.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
                Text(action.label, Modifier.padding(start = 6.dp), fontSize = 14.sp)
            }
        }
    }
    val surrender = if (rules.surrender) " The same goes for R (hit), Rs (stand) and Rp (split)." else ""
    Text(
        "If you can't double: D means hit, Ds means stand.$surrender",
        Modifier.padding(top = 8.dp), color = Felt.muted, fontSize = 14.sp, lineHeight = 19.sp,
    )
}

@Composable
private fun Chart(title: String, rows: List<BookRow>, here: Pair<String, Int>?) {
    Title(title)
    Row(Modifier.fillMaxWidth().padding(bottom = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Dealer", Modifier.width(LABEL), color = Felt.muted, fontSize = 12.sp)
        upCards.forEachIndexed { i, c ->
            Text(
                c, Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (here?.second == i) Felt.brass else Felt.text,
            )
        }
    }
    rows.forEach { row ->
        Row(Modifier.fillMaxWidth().padding(bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                row.label, Modifier.width(LABEL), fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                color = if (here?.first == row.key) Felt.brass else Felt.text,
            )
            row.plays.forEachIndexed { i, play ->
                val current = here == row.key to i
                Box(
                    Modifier.weight(1f).height(28.dp).padding(horizontal = 1.dp)
                        .background(play.first.color(), RoundedCornerShape(3.dp))
                        .then(if (current) Modifier.border(3.dp, Felt.ink, RoundedCornerShape(3.dp)) else Modifier)
                        .then(if (current) Modifier.border(1.5.dp, Color.White, RoundedCornerShape(3.dp)) else Modifier)
                        .clearAndSetSemantics {
                            contentDescription = "${row.label} against ${upCards[i]}: ${play.first.label}"
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(play.code(), color = Felt.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

private val LABEL = 44.dp
