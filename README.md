# SmartChess

An offline-first Android chess app built with Jetpack Compose and an embedded native C++ **Stockfish 19** engine running on-device via JNI — featuring zero-account Online Multiplayer, offline Nearby Multiplayer, Local Pass & Play, Custom Board Setup, and a 10-tier Stockfish Game Analysis report.

## Download

Grab the latest Android APK directly from the [Releases page](https://github.com/konainm/SmartChess/releases/latest) (or via [direct download](https://github.com/konainm/SmartChess/releases/latest/download/SmartChess.apk)).

The APK is automatically tested and rebuilt via GitHub Actions on every push to `main`.

## Features

### Game Modes
- **Play vs Engine**: On-device Stockfish 19 (NNUE) with adjustable strength from **500 to 3650 ELO**, configurable move time limits (3–60s or Unlimited), Bullet/Blitz/Rapid/Classical & custom time controls with **Fischer increments**, **Swap Sides**, optional **Pre-Move**, and on-demand move hints.
- **Online Multiplayer**: Zero-account 2-player chess over the internet backed by **Firebase Anonymous Auth** and **Firebase Realtime Database**. Create a match with a 6-character room code (`ABC-DEF`), copy or share an invite link, and play with synced clocks, Fischer increments, draw offers, rematches, optional hints, optional Pre-Move, and strict server-side database security rules (`database.rules.json`).
- **Nearby Multiplayer**: Direct offline phone-to-phone multiplayer over Bluetooth and Wi-Fi Direct using Google Nearby Connections (`P2P_POINT_TO_POINT`) with 4-digit match verification, saved display names, synced clocks, draw offers, rematches, and optional Pre-Move.
- **Local Multiplayer (Pass & Play)**: Local 2-player matches on one device with configurable piece orientations (Face White, Face Black, or Face-to-Face).
- **Custom Board Setup**: Place pieces freely with Flip Board, Clear Board, and strict FEN validation to play custom endgames or tactics against Stockfish or in 2P mode.

### Game Review, Analysis, Viewer Mode & PGN
- **Full-Game Analysis & Accuracy Report**: Deep on-device Stockfish analysis computing White & Black **Accuracy scores**, an interactive evaluation advantage graph, and all **10 move classifications** (**Brilliant**, **Great**, **Best**, **Excellent**, **Good**, **Book**, **Inaccuracy**, **Mistake**, **Miss**, **Blunder**) displayed on the board, move list, and clickable summary breakdown — persisted alongside saved games.
- **Saved Games, Viewer Mode & Play Position**: Save Online, Nearby, Local, and Engine matches locally to review later in Viewer mode, resume unfinished Engine or Local games, or branch into **Play Position** from any move against Stockfish or in 2P mode.
- **Interactive Move History**: Standard FIDE SAN notation with capture, check, and checkmate highlighting. Tap any move to jump directly to that board state, or step forward and backward with animated piece movement.
- **PGN Import & Export**: Import games from the clipboard or `.pgn` files (including tags, comments, variations, and custom FENs) straight into Viewer mode, and export standard PGNs via the Android share sheet or Save to Files.

### Interface, Accessibility & Privacy
- **Zero Accounts & Privacy-First**: Play vs Engine, Nearby Multiplayer, Local Multiplayer, Custom Board, and full Game Analysis run **100% offline on-device**. Online Multiplayer requires no sign-up or personal accounts — it uses silent Firebase Anonymous Auth with locked-down, append-only per-room Firebase Realtime Database rules and zero analytics or ads.
- **Adaptive & Accessible UI**: Adapts cleanly across Android system font sizes (up to 200%) and display sizes, with WCAG-verified Light, Dark, and System themes; 5 board styles (Green, Blue, Wood, Brown, Purple); responsive portrait, landscape, and split-screen layouts; optional Pre-Move (off by default); Engine CPU Load indicator; and toggleable haptic feedback.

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
