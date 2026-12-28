package com.bjtrainer.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun FlashScreen(vm: TrainerViewModel) {
    val f = vm.flash ?: return
    val shown = vm.settings.showCount || (f.stopped && !vm.flashQuizPending)
    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp)) {
        TopBar(vm, book = false)
        CountRail(f.runningCount, f.unseen, shown)
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                !f.started -> Text(
                    "Cards flash one at a time and stop without warning. Count each one, starting from 0. " +
                        "After each stop the count carries on, until you see that the shoe was shuffled.",
                    Modifier.padding(top = 24.dp), color = Felt.muted, fontSize = 17.sp, lineHeight = 24.sp,
                )
                f.running -> {
                    if (f.shuffled) ShuffleNotice()
                    val card = vm.flashCard
                    if (card != null) {
                        Box(Modifier.align(Alignment.Center)) { CardFace(card, 170.dp, 241.dp, latest = false) }
                    } else if (f.cards.isEmpty()) {
                        Text("Get ready", Modifier.align(Alignment.Center), fontSize = 24.sp)
                    }
                }
                !vm.flashQuizPending -> Review(f)
            }
        }
        Column(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
            when {
                !f.started -> BigButton("Start flashing", Modifier.fillMaxWidth()) { vm.goFlash() }
                f.running -> BigButton(if (vm.paused) "Continue" else "Pause", Modifier.fillMaxWidth()) { vm.togglePause() }
                vm.flashQuizPending -> Quiz(f) { vm.answerFlash(it) }
                else -> {
                    FlashResult(vm, f)
                    BigButton("Keep going", Modifier.fillMaxWidth()) { vm.goFlash() }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Review(f: Flash) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 14.dp)) {
        Text(
            "The last ${f.cards.size} cards", Modifier.padding(bottom = 8.dp),
            color = Felt.muted, fontSize = 15.sp,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            f.cards.forEach { card ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CardFace(card, 38.dp, 54.dp, latest = false)
                    Text(
                        card.tag.signed(), fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                        color = if (card.tag == 0) Felt.muted else Felt.brass,
                    )
                }
            }
        }
    }
}

@Composable
private fun FlashResult(vm: TrainerViewModel, f: Flash) {
    Column(Modifier.padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        vm.flashGuess?.let { GuessResult(it, f.runningCount) }
        Text(
            "Count went from ${f.countAtStart.signed()} to ${f.runningCount.signed()}.",
            fontSize = 16.sp, lineHeight = 22.sp,
        )
        if (vm.flashAsked > 0) {
            Text("Session: counts right ${vm.flashRight}/${vm.flashAsked}", color = Felt.muted, fontSize = 14.sp)
        }
    }
}
