# Smart Chess

A modern Android chess application built with Jetpack Compose, featuring a native C++ embedded **Stockfish 19** chess engine running on-device via JNI.

## Engine Features

- **Embedded Stockfish 19 Engine**: Native C++ Stockfish JNI integration compiled with ARM64/x86_64 NEON & DotProd SIMD optimizations and bundled NNUE evaluation.
- **Adjustable ELO Strength (500 - 3650 ELO)**: Fine-tune engine strength from beginner to maximum grandmaster strength using native `UCI_LimitStrength` and adaptive depth controls.
- **Engine Think Time Limit**: Configure per-move engine calculation limits from 3 to 60 seconds (or Unlimited).
- **Natural Opponent Pacing**: Randomized thinking delays (1–3s) on fast calculations so low-strength games feel human and natural.
- **Smart Move Hints**: One-tap engine hint calculations with clear visual board highlights for recommended moves.

## Gameplay & Customization

- **Modes**: 1-Player vs. Stockfish Engine & 2-Player Local Pass & Play.
- **Custom Board Setup**: Freeform piece placement with FEN position validation to test custom puzzles or game scenarios.
- **Adaptive Piece Orientations**: Support for Face-to-Face, Face-White, and Face-Black piece rotations for local 2-player matches.
- **One-Tap Board Flipping**: Instantly flip board perspective during gameplay.
- **Custom Board Styles**: 5 visual board color schemes (Green, Blue, Wood, Brown, Purple) with persistent DataStore configuration.
- **Time Controls**: 5-minute, 10-minute, 15-minute, or Unlimited clocks with turn switching.
- **Haptic Feedback**: Haptic vibrations for move executions, check states, board interactions, and UI controls.
