# Blackjack Trainer

An Android app for practising the Hi-Lo card count while playing blackjack by the book.

<p>
<img src="docs/table.png" width="220" alt="A hand in play with the count hidden">
<img src="docs/reveal.png" width="220" alt="The count revealed after the hand">
<img src="docs/count-only.png" width="220" alt="Count-only mode with seven computer players">
<img src="docs/flash.png" width="220" alt="Flash mode showing one large card">
<img src="docs/book.png" width="220" alt="Basic strategy chart">
</p>

- **Shoe size:** 1, 2, 4, 6 or 8 decks, shuffled after 50 to 85% is dealt.
- **Play:** 1 to 3 hands of your own, with up to 4 computer players. Hit, stand, double, split, surrender and insurance.
- **Count only:** the computer plays 1 to 7 hands by the book while you count, then asks you for the count after each round.
- **Flash:** cards flash one at a time and stop after a random number of them. Enter the count, check it against the
  cards, then carry on through the same shoe.
- **Card speed:** 0.5 to 3 seconds per card at the table (0.3 to 1.5 in Flash), one card at a time, with the newest card outlined. Dealing stops while
  the book or settings are open.
- **Count reveal:** after every round you see the running count, the true count and each card's value.
  You can also keep the count visible all the time, or be asked for it before it is revealed.
- **The book:** basic strategy charts that follow your shoe size and rules. Open one mid-hand and your
  hand is marked. Plays that went against the book are listed after each round.

The face-down dealer card is not counted until it is turned over. The app works offline and asks for no
Android permissions.

## Build

Needs JDK 17+ and the Android SDK (platform 35).

    ./gradlew testDebugUnitTest   # engine and screen tests; screenshots go to app/build/screens
    ./gradlew assembleRelease     # app/build/outputs/apk/release/app-release.apk

Release builds are signed with the key named in `keystore.properties` (not committed). Without that file they
use your debug key, and Android won't install them over a copy signed with a different key.

## Where the strategy comes from

`BookTables.kt` is generated from the output of `tools/strategy.cpp`, which works out the expected value of every
play for 1, 2 and 6 decks. The results for 4 and 8 decks are the same as for 6. Splits are valued without resplitting.

    g++ -O2 -std=c++20 -o strategy tools/strategy.cpp
    ./strategy 6 1    # decks, dealer hits soft 17 (1) or stands (0)
