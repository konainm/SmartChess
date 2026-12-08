# Changelog

All notable changes to **SmartChess** are documented in this file.

## [1.0.0] - 2026-12-07

### Added
- **Tournament Walnut & Clock Earcons**:
  - Added 7 subtle, low-latency acoustic sound effects (`SoundPool`) for **Game Start**, **Piece Move**, **Piece Capture**, **Castling**, **Check**, **Checkmate**, and **Draw / Stalemate** across live gameplay and Game Viewer / Move History navigation (with **Game Start** playing only when a live match begins, never when opening saved games or imported PGNs in Viewer mode).
  - Added a **Sound Feedback** toggle above **Haptic Feedback** in Settings (enabled by default).
- **Online & Nearby Connectivity Safeguards**:
  - Added live internet detection (`ConnectivityManager` + Firebase `.info/connected`) on the Online Multiplayer lobby with a **No Internet Connection** banner, quick **Network Settings** shortcut, and 12s room/handshake timeouts so users never wait indefinitely.
  - Added live Bluetooth & Wi-Fi radio monitoring on the Nearby Multiplayer lobby: shows no error when at least one radio is on, surfaces a **Bluetooth & Wi-Fi Are Off** banner with quick Settings shortcuts only when both are off, and adds 15s connection/confirmation timeouts.
  - Added a **Connection Lost** dialog during and after Online/Nearby matches offering **Stay & Review** or **Back to Lobby** (never automatically kicking players off the board).
- **Interactive Pawn Promotion Picker**: Moving a pawn to the promotion rank now opens an anchored vertical 4-piece selector (Queen, Rook, Bishop, Knight) right over the promotion square, matching the promoting player's color, Light/Dark themes, flipped board state, and Local 2P piece orientation.
- **History Review Safeguards in Live Games**:
  - Tapping the board while inspecting an earlier move during an active game now locks move input, triggers a double vibration, and displays a snackbar with a one-tap **Latest** button to jump back to the live position.
  - Status banner and active clock indicators continue reflecting the live turn (e.g. `Your turn • Move 1/2`) while you inspect earlier moves.

### Changed
- **Unified Control Bar & Long-Press Navigation**:
  - Removed the separate `|<` and `>|` buttons across all game modes; `<` and `>` now consistently support single-step taps and long-press jumps to the start/latest move everywhere (1P vs Engine, 2P Pass & Play, Custom Board, Nearby, Online, Game Viewer, Resigned, and Game Over).
  - Enlarged `<` and `>` touch targets and matched all control bar buttons to uniform height (`44dp` min) and equal width, dynamically filling the available row space as buttons vary per mode, with **Resign** slightly wider.
- **Standard Full-Move Numbering**:
  - Updated user-facing move numbers and total move counts across the entire app (status banner, Game Viewer, Play This Position dialog, Move History dialog, Saved Games, Imported PGNs, and Game Analysis summaries) to standard full-move counting (1 full move = White's move + Black's reply; move 2 starts on White's 2nd move), including normalizing previously saved ply-based summaries on load.

### Fixed
- **Game-End Stamp Replay & Dismissal**: Game-end stamps (Checkmate, Timeout, Opponent Resigned, Draw) now appear only once per finished match across all modes (no longer replaying when returning from Game Analysis), stay visible 2 seconds longer (`3.65s` total), and dismiss immediately when tapping anywhere on screen.
- **Pawn Promotion Move Animation**: Promotion moves now animate the pawn gliding onto the last rank before transforming into the selected piece, rather than transforming on the 7th/2nd rank before moving.
- **Live History Review Freeze**: Fixed a bug where stepping back with `<` while Stockfish or a remote opponent was moving could truncate history and freeze the game. Incoming engine and remote moves now always record cleanly to the live board, clocks, and history without yanking the user away from the ply they are inspecting (even on game-ending moves), while firing the normal move/check/checkmate haptic and updating the status message above the board.
- **Move List Navigation While Thinking**: Allowed tapping moves in the Move History list/dialog while Stockfish is calculating, and guarded Hint requests so arrows only apply to the latest live position.

## [2026-12-06]

### Added
- **Unified Game-End Stamp Overlay**: Replaced legacy overlays/snackbars with Light/Dark-aware stamps for Checkmate, Timeouts (`YOUR TIME'S UP`, `OPPONENT TIMED OUT`, `ENGINE TIMED OUT`, `WHITE TIMED OUT`, `BLACK TIMED OUT`), Opponent Resignations (winner screen only), and Draws with exact reasons, plus escalating triple checkmate haptics.
- **Custom Board Game Type Selector**: Added a `2 Player` / `Engine` toggle to Custom Board Setup.
- **Online Multiplayer (Zero-Account Firebase)**: Added room-code Online 2-Player play with hardened Firebase Realtime Database rules and automatic peer reconnection/validation.
- **Signed Release CI Pipeline**: Automated R8-optimized signed Release APK builds via GitHub Actions and GitHub Releases.
