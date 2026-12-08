# SmartChess

[![Version](https://img.shields.io/badge/version-1.0.0-blue)](https://github.com/konainm/SmartChess/releases)
[![Android](https://img.shields.io/badge/Android-7.0%2B-3DDC84?logo=android&logoColor=white)](https://github.com/konainm/SmartChess/releases/latest)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue)](LICENSE)

An offline-first Android chess app built with Jetpack Compose and an embedded native C++ **Stockfish 19** engine running on-device via JNI — featuring zero-account Online Multiplayer, offline Nearby Multiplayer, Local Pass & Play, Custom Board Setup, and a 10-tier Stockfish Game Analysis report.

## Download

Grab the latest signed Android APK from the [Releases page](https://github.com/konainm/SmartChess/releases) (or [direct download](https://github.com/konainm/SmartChess/releases/latest/download/SmartChess.apk)).

APKs are automatically unit-tested, R8-optimized, signed, and published via GitHub Actions. See [CHANGELOG.md](CHANGELOG.md) for full release notes.

## Features

### Game Modes
- **Play vs Engine**: On-device Stockfish 19 (NNUE) with adjustable strength from **500 to 3650 ELO**, configurable move time limits (3–60s or Unlimited), Bullet/Blitz/Rapid/Classical & custom time controls with **Fischer increments**, **Swap Sides**, optional **Pre-Move**, and on-demand move hints.
- **Online Multiplayer**: Zero-account 2-player chess over the internet backed by **Firebase Anonymous Auth** and **Firebase Realtime Database**. Create a match with a 6-character room code (`ABC-DEF`), copy or share an invite link, and play with synced clocks, Fischer increments, draw offers, rematches, optional hints, optional Pre-Move, live internet detection & timeouts, graceful **Connection Lost** review handling, and strict server-side database security rules (`database.rules.json`).
- **Nearby Multiplayer**: Direct offline phone-to-phone multiplayer over Bluetooth and/or Wi-Fi Direct using Google Nearby Connections (`P2P_POINT_TO_POINT`) with 4-digit match verification, saved display names, live radio checks & timeouts, synced clocks, draw offers, rematches, and optional Pre-Move.
- **Local Multiplayer (Pass & Play)**: Local 2-player matches on one device with configurable piece orientations (Face White, Face Black, or Face-to-Face).
- **Custom Board Setup**: Place pieces freely with Flip Board, Clear Board, Game Type selector (`2 Player` or `Engine`), and strict FEN validation to play custom endgames or tactics.

### Gameplay Polish & Game Review
- **Interactive Pawn Promotion**: Moving a pawn onto the last rank opens an anchored vertical 4-piece selector (Queen, Rook, Bishop, Knight) matching the promoting color, Light/Dark theme, board flip, and 2P piece orientation, with smooth pawn-glide-then-transform animation.
- **Safe Live History Review**: Step backward with `<` (or long-press `<` / `>` to jump to start/latest) even while the engine or opponent is moving — incoming moves record cleanly onto the live game while keeping your inspected board intact, and board taps while viewing past moves prompt with a one-tap **Latest** jump button.
- **Unified Game-End Stamps & Haptics**: Crisp Light/Dark-aware stamps for Checkmate, Timeouts, Opponent Resignations, and Draws (shown once per finished match, tap anywhere to dismiss) paired with check and escalating checkmate haptics.
- **Full-Game Analysis & Accuracy Report**: Deep on-device Stockfish analysis computing White & Black **Accuracy scores**, an interactive evaluation advantage graph, and all **10 move classifications** (**Brilliant**, **Great**, **Best**, **Excellent**, **Good**, **Book**, **Inaccuracy**, **Mistake**, **Miss**, **Blunder**) displayed on the board, move list, and clickable summary breakdown — persisted alongside saved games.
- **Saved Games, Viewer Mode & PGN**: Save Online, Nearby, Local, and Engine matches locally to review later in Viewer mode, resume unfinished Engine or Local games, or branch into **Play Position** from any move. Standard full-move numbering (`1` = White + Black), FIDE SAN move history, and full PGN import/export.

### Interface, Accessibility & Privacy
- **Zero Accounts & Privacy-First**: Play vs Engine, Nearby Multiplayer, Local Multiplayer, Custom Board, and full Game Analysis run **100% offline on-device**. Online Multiplayer uses silent Firebase Anonymous Auth with locked-down per-room rules and zero ads or tracking. Read our [Privacy Policy](PRIVACY_POLICY.md).
- **Adaptive & Accessible UI**: Adapts cleanly across Android system font sizes (up to 200%) and display sizes, with WCAG-verified Light, Dark, and System themes; 5 board styles (Green, Blue, Wood, Brown, Purple); responsive portrait, landscape, and split-screen layouts; optional Pre-Move (off by default); Engine CPU Load indicator; and toggleable **Sound Feedback** (7 Tournament Walnut & Chess Clock earcons) and **Haptic Feedback**.

## Architecture & Tech Stack

- **UI**: Kotlin, Jetpack Compose, Material 3, Navigation Compose (with Predictive Back)
- **Engine**: Native C++17 Stockfish 19 via JNI (`CMake` + Android NDK), bundled `nn-1a298aa575a0.nnue`, runtime CPU dispatch (`ARMv8.2+DotProd` / `NEON` on `arm64-v8a`, `SSE4.1+POPCNT` on `x86_64`), 16 KB page-aligned native libraries
- **Chess Logic & Storage**: `chesslib`, Jetpack DataStore Preferences, local atomic saved-game & analysis storage
- **Online Multiplayer**: Firebase Anonymous Auth & Firebase Realtime Database (secured by `database.rules.json`)
- **Nearby Multiplayer**: Google Play Services Nearby Connections

## Building & Testing

**Requirements**: Android Studio (JDK 17+), Android SDK (API 37), Android NDK 29, CMake 3.31+.

```bash
# Run JVM unit tests
./gradlew testDebugUnitTest

# Build debug APK
./gradlew assembleDebug
```

## License & Credits

SmartChess is licensed under the **GNU General Public License v3.0** — see [LICENSE](LICENSE) for full details.

- Chess engine powered by [Stockfish 19](https://stockfishchess.org/) (GPLv3).
- Chess rules and board library powered by [chesslib](https://github.com/bhlangonijr/chesslib).
