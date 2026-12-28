package com.bjtrainer.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun HomeScreen(vm: TrainerViewModel) {
    val s = vm.settings
    val r = s.rules
    fun rules(new: Rules) = vm.update(s.copy(rules = new))

    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 20.dp, bottom = 12.dp),
        ) {
            Text("Blackjack Trainer", fontSize = 30.sp, fontWeight = FontWeight.Bold)
            Text("Keep the Hi-Lo count while you play.", color = Felt.muted, fontSize = 16.sp)

            Heading("Mode")
            Choices(listOf(false, true), s.countOnly, { if (it) "Count only" else "Play" }) {
                // Count only is about being asked, so start it with the count hidden.
                vm.update(s.copy(countOnly = it, showCount = if (it) false else s.showCount))
            }
            Note(
                if (s.countOnly) "The computer plays every hand by the book. You keep the count and enter it after each round."
                else "You play your hands. Other players are run by the computer and play by the book.",
            )
            if (s.countOnly) {
                Heading("Players")
                Choices((1..Game.MAX_SEATS).toList(), s.cpuPlayers, { "$it" }) { vm.update(s.copy(cpuPlayers = it)) }
            } else {
                Heading("Hands you play")
                Choices(listOf(1, 2, 3), s.ownHands, { "$it" }) { vm.update(s.copy(ownHands = it)) }
                Heading("Other players")
                Choices(listOf(0, 1, 2, 3, 4), s.others, { "$it" }) { vm.update(s.copy(others = it)) }
            }

            Heading("Time per card")
            Choices(listOf(500, 1000, 1500, 2000, 3000), s.cardMs, { if (it % 1000 == 0) "${it / 1000}s" else "${it / 1000.0}s" }) {
                vm.update(s.copy(cardMs = it))
            }

            Heading("Shoe size")
            Choices(listOf(1, 2, 4, 6, 8), r.decks, { "$it" }) { rules(r.copy(decks = it)) }
            Note(if (r.decks == 1) "One deck, 52 cards" else "${r.decks} decks, ${r.decks * 52} cards")
            // A round uses a little under 3 cards per hand.
            if (r.decks * 52 - 3 * (s.seats + 1) < Game.minCards(s.seats)) {
                Note("With this many hands the shoe is shuffled nearly every round. Add decks for a longer count.")
            }

            Heading("Shuffle after")
            Choices(listOf(50, 65, 75, 85), r.penetration, { "$it%" }) { rules(r.copy(penetration = it)) }
            Note("How much of the shoe is dealt before it is shuffled and the count goes back to 0.")

            Heading("Count")
            Toggle("Show the count while playing", if (s.countOnly) "On: you won't be asked for it." else "Off: it stays hidden until the round is over.", s.showCount) {
                vm.update(s.copy(showCount = it))
            }
            if (!s.countOnly) {
                HorizontalDivider(color = Felt.line)
                Toggle(
                    "Ask me for the count first",
                    "After each round, enter your count before it is revealed.",
                    s.quiz && !s.showCount,
                    enabled = !s.showCount,
                ) { vm.update(s.copy(quiz = it)) }

                Heading("Playing by the book")
                Toggle("Point out mistakes", "After each round, list the plays that went against the book.", s.flagMistakes) {
                    vm.update(s.copy(flagMistakes = it))
                }
            }

            Heading("Table rules")
            Toggle("Dealer hits soft 17", null, r.hitSoft17) { rules(r.copy(hitSoft17 = it)) }
            HorizontalDivider(color = Felt.line)
            Toggle("Double after split", null, r.doubleAfterSplit) { rules(r.copy(doubleAfterSplit = it)) }
            HorizontalDivider(color = Felt.line)
            Toggle("Late surrender", null, r.surrender) { rules(r.copy(surrender = it)) }
            Note("The book changes to match these rules. Blackjack pays 3 to 2.")
        }
        Row(
            Modifier.fillMaxWidth().padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedButton({ vm.open(Screen.BOOK) }, Modifier.heightIn(min = 54.dp)) {
                Text("Book", fontSize = 17.sp)
            }
            if (vm.canResume) {
                OutlinedButton({ vm.newShoe() }, Modifier.weight(1f).heightIn(min = 54.dp)) {
                    Text("New shoe", fontSize = 17.sp)
                }
                Button({ vm.open(Screen.TABLE) }, Modifier.weight(1f).heightIn(min = 54.dp)) {
                    Text("Resume", fontSize = 17.sp)
                }
            } else {
                Button({ vm.newShoe() }, Modifier.weight(1f).heightIn(min = 54.dp)) {
                    Text("Start playing", fontSize = 17.sp)
                }
            }
        }
    }
}

@Composable
private fun Heading(text: String) = Text(
    text,
    Modifier.padding(top = 26.dp, bottom = 8.dp),
    color = Felt.brass,
    fontSize = 17.sp,
    fontWeight = FontWeight.SemiBold,
)

@Composable
private fun Note(text: String) =
    Text(text, Modifier.padding(top = 6.dp), color = Felt.muted, fontSize = 14.sp, lineHeight = 19.sp)

@Composable
private fun <T> Choices(options: List<T>, selected: T, label: (T) -> String, onPick: (T) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        options.forEachIndexed { i, o ->
            SegmentedButton(
                selected = o == selected,
                onClick = { onPick(o) },
                shape = SegmentedButtonDefaults.itemShape(i, options.size),
                icon = {},
            ) { Text(label(o), fontSize = 17.sp) }
        }
    }
}

@Composable
private fun Toggle(
    title: String,
    detail: String?,
    on: Boolean,
    enabled: Boolean = true,
    onChange: (Boolean) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth()
            .toggleable(on, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .heightIn(min = 56.dp).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 16.dp)) {
            Text(title, fontSize = 16.sp, color = if (enabled) Felt.text else Felt.muted)
            if (detail != null) Text(detail, color = Felt.muted, fontSize = 14.sp, lineHeight = 19.sp)
        }
        Switch(on, onCheckedChange = null, enabled = enabled)
    }
}
