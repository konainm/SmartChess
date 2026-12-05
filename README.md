# SmartChess

An offline Android chess app built with Jetpack Compose and an embedded native C++ **Stockfish 19** engine running on-device via JNI.

## Download

Grab the latest Android APK directly from the [Releases page](https://github.com/konainm/SmartChess/releases/latest) (or via [direct download](https://github.com/konainm/SmartChess/releases/latest/download/SmartChess.apk)).

The APK is automatically tested and rebuilt via GitHub Actions on every push to `main`.

## Features

### Game Modes
- **Play vs Engine**: On-device Stockfish 19 (NNUE) with adjustable strength from **500 to 3650 ELO**, configurable move time limits (3–60s or Unlimited), time controls (5, 10, 15 min, or Unlimited), and optional move hints.
- **2P Nearby**: Direct phone-to-phone multiplayer over Bluetooth and Wi-Fi Direct using Google Nearby Connections (`P2P_POINT_TO_POINT`) with 4-digit match verification, saved display names, synced clocks, draw offers, and rematches.
- **Pass & Play**: Local 2-player matches on one device with configurable piece orientations (Face White, Face Black, or Face-to-Face).
- **Custom Board Setup**: Place pieces freely with strict FEN validation to play custom endgames or tactics against Stockfish.

### Game Review, Viewer Mode & PGN
- **Saved Games & Viewer Mode**: Save matches locally to review later in a read-only Viewer mode, or resume unfinished single-player and Pass & Play games.
- **Stockfish Position Analysis**: Live White/Black evaluation bar, automatic move classifications (**Brilliant**, **Great**, **Best**, **Book**, **Mistake**, **Blunder**) displayed on both the board and move list, and an on-demand **Best Move** arrow overlay.
- **Interactive Move History**: Standard FIDE SAN notation with capture, check, and checkmate highlighting. Tap any move in the PGN list to jump directly to that board state, or step forward and backward with animated piece movement.
- **PGN Import & Export**: Import games from the clipboard or `.pgn` files (including tags, comments, variations, and custom FENs) straight into Viewer mode, and export standard PGNs via the Android share sheet or Save to Files.

### Interface & Privacy
- **100% Offline**: Runs completely on-device with no `INTERNET` permission, no accounts, and no analytics.
- **Customization**: Light, Dark, and System themes; 5 board color schemes (Green, Blue, Wood, Brown, Purple); responsive portrait and landscape layouts; optional Engine CPU Load indicator; and toggleable haptic feedback.

## Architecture & Tech Stack

- **UI**: Kotlin, Jetpack Compose, Material 3, Navigation Compose (with Predictive Back)
- **Engine**: Native C++17 Stockfish 19 via JNI (`CMake` + Android NDK), bundled `nn-1a298aa575a0.nnue`, runtime CPU dispatch (`ARMv8.2+DotProd` / `NEON` on `arm64-v8a`, `SSE4.1+POPCNT` on `x86_64`), 16 KB page-aligned native libraries
- **Chess Logic & Storage**: `chesslib`, Jetpack DataStore Preferences, local atomic saved-game storage
- **Local Multiplayer**: Google Play Services Nearby Connections

## Building & Testing

**Requirements**: Android Studio (JDK 17+), Android SDK (API 37), Android NDK 29, CMake 3.31+.

```bash
# Run JVM unit tests
./gradlew testDebugUnitTest

# Build debug APK
./gradlew assembleDebug
```
