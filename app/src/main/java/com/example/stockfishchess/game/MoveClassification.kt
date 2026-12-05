package com.example.stockfishchess.game

import com.example.stockfishchess.engine.EngineEvaluation
import com.example.stockfishchess.nearby.NearbyProtocol
import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.Constants
import com.github.bhlangonijr.chesslib.Piece
import com.github.bhlangonijr.chesslib.PieceType
import com.github.bhlangonijr.chesslib.Side
import com.github.bhlangonijr.chesslib.move.Move
import com.github.bhlangonijr.chesslib.move.MoveGenerator

enum class MoveClassification(
    val label: String,
    val symbol: String,
    val badgeColorHex: Long
) {
    BRILLIANT("Brilliant", "!!", 0xFF1AC9A0),
    GREAT("Great Move", "!", 0xFF3B92F6),
    BEST("Best Move", "★", 0xFF6BC33E),
    BOOK("Book Move", "📖", 0xFFC98C4B),
    MISTAKE("Mistake", "?", 0xFFF0B92E),
    BLUNDER("Blunder", "??", 0xFFCC2D26)
}

object MoveClassifier {
    // Classic opening book move prefixes (UCI sequences from standard starting position)
    private val openingBookPrefixes: Set<String> = buildSet {
        val lines = listOf(
            // Open Games (1. e4 e5)
            listOf("e2e4", "e7e5", "g1f3", "b8c6", "f1b5", "a7a6"), // Ruy Lopez
            listOf("e2e4", "e7e5", "g1f3", "b8c6", "f1b5", "g8f6"), // Berlin
            listOf("e2e4", "e7e5", "g1f3", "b8c6", "f1c4", "f8c5"), // Giuoco Piano / Italian
            listOf("e2e4", "e7e5", "g1f3", "b8c6", "f1c4", "g8f6"), // Two Knights
            listOf("e2e4", "e7e5", "g1f3", "b8c6", "d2d4", "e5d4"), // Scotch
            listOf("e2e4", "e7e5", "g1f3", "g8f6", "f3e5", "d7d6"), // Petrov
            listOf("e2e4", "e7e5", "b1c3", "g8f6", "f2f4", "d7d5"), // Vienna
            listOf("e2e4", "e7e5", "f2f4", "e5f4", "g1f3", "g7g5"), // King's Gambit
            // Sicilian Defense (1. e4 c5)
            listOf("e2e4", "c7c5", "g1f3", "d7d6", "d2d4", "c5d4"),
            listOf("e2e4", "c7c5", "g1f3", "b8c6", "d2d4", "c5d4"),
            listOf("e2e4", "c7c5", "g1f3", "e7e6", "d2d4", "c5d4"),
            listOf("e2e4", "c7c5", "b1c3", "b8c6", "g2g3", "g7g6"),
            // French & Caro-Kann & Scandinavian & Pirc
            listOf("e2e4", "e7e6", "d2d4", "d7d5", "b1c3", "g8f6"),
            listOf("e2e4", "e7e6", "d2d4", "d7d5", "e4e5", "c7c5"),
            listOf("e2e4", "c7c6", "d2d4", "d7d5", "b1c3", "d5e4"),
            listOf("e2e4", "c7c6", "d2d4", "d7d5", "e4e5", "c8f5"),
            listOf("e2e4", "d7d5", "e4d5", "d8d5", "b1c3", "d5a5"),
            listOf("e2e4", "d7d6", "d2d4", "g8f6", "b1c3", "g7g6"),
            // Queen's Pawn (1. d4)
            listOf("d2d4", "d7d5", "c2c4", "e7e6", "b1c3", "g8f6"), // QGD
            listOf("d2d4", "d7d5", "c2c4", "c7c6", "g1f3", "g8f6"), // Slav
            listOf("d2d4", "d7d5", "c2c4", "d5c4", "g1f3", "g8f6"), // QGA
            listOf("d2d4", "d7d5", "c1f4", "g8f6", "e2e3", "c7c5"), // London
            listOf("d2d4", "g8f6", "c2c4", "g7g6", "b1c3", "f8g7"), // King's Indian
            listOf("d2d4", "g8f6", "c2c4", "e7e6", "b1c3", "f8b4"), // Nimzo-Indian
            listOf("d2d4", "g8f6", "c2c4", "e7e6", "g1f3", "d7d5"), // Queen's Indian / QGD
            listOf("d2d4", "g8f6", "c1f4", "d7d5", "e2e3", "c7c5"), // London vs Nf6
            // English & Reti
            listOf("c2c4", "e7e5", "b1c3", "g8f6", "g2g3", "d7d5"),
            listOf("c2c4", "c7c5", "b1c3", "b8c6", "g2g3", "g7g6"),
            listOf("g1f3", "d7d5", "d2d4", "g8f6", "c2c4", "e7e6")
        )
        for (line in lines) {
            val sb = StringBuilder()
            for (i in line.indices) {
                if (i > 0) sb.append(' ')
                sb.append(line[i])
                add(sb.toString())
            }
        }
    }

    fun isOpeningBookMove(
        initialFen: String?,
        uciMovesSoFar: List<String>
    ): Boolean {
        if (uciMovesSoFar.isEmpty() || uciMovesSoFar.size > 6) return false
        val isStandardStart = initialFen.isNullOrBlank() || initialFen == Constants.startStandardFENPosition
        if (!isStandardStart) return false
        return openingBookPrefixes.contains(uciMovesSoFar.joinToString(" ") { it.lowercase() })
    }

    fun classify(
        plyIndex: Int, // 1-based
        initialFen: String?,
        uciMovesUpToPly: List<String>,
        boardBefore: Board,
        boardAfter: Board,
        move: Move,
        evalBefore: EngineEvaluation,
        evalAfter: EngineEvaluation
    ): MoveClassification? {
        // 1. Opening book moves (only standard opening lines in the first 6 plies)
        if (isOpeningBookMove(initialFen, uciMovesUpToPly)) {
            return MoveClassification.BOOK
        }

        val moverSide = boardBefore.sideToMove
        val playedUci = NearbyProtocol.toUci(move)
        val bestUci = evalBefore.bestMoveUci?.lowercase()
        val isTopMove = bestUci != null && playedUci == bestUci

        val moverWinBefore = moverWinChance(evalBefore, moverSide)
        val moverWinAfter = moverWinChance(evalAfter, moverSide)
        val winDrop = (moverWinBefore - moverWinAfter).coerceAtLeast(0f)

        val moverMateBefore = moverMateMoves(evalBefore, moverSide)
        val moverMateAfter = moverMateMoves(evalAfter, moverSide)

        val legalCount = runCatching { MoveGenerator.generateLegalMoves(boardBefore).size }.getOrDefault(10)

        // 2. Blunder (??): threw away mate, walked into mate, or >= 20% win-probability drop
        val missedForcedMate = moverMateBefore != null && moverMateBefore > 0 &&
            (moverMateAfter == null || moverMateAfter <= 0) && moverWinAfter < 0.80f
        val walkedIntoMate = (moverMateBefore == null || moverMateBefore >= 0) &&
            moverMateAfter != null && moverMateAfter < 0
        if (walkedIntoMate || missedForcedMate || winDrop >= 0.20f) {
            return MoveClassification.BLUNDER
        }

        // 3. Mistake (?): 10% - 20% win-probability drop
        if (winDrop >= 0.10f) {
            return MoveClassification.MISTAKE
        }

        // Forced single legal move shouldn't receive praise badges
        if (legalCount <= 1) {
            return null
        }

        // 4. Brilliant (!!): Tactical sacrifice endorsed by Stockfish that maintains/gains a strong edge
        val movingPiece = boardBefore.getPiece(move.from)
        val capturedPiece = boardBefore.getPiece(move.to)
        val movedPieceValue = pieceValue(movingPiece.pieceType)
        val capturedValue = pieceValue(capturedPiece.pieceType)
        val opponentSide = if (moverSide == Side.WHITE) Side.BLACK else Side.WHITE
        val destAttackedByOpponent = boardAfter.squareAttackedBy(move.to, opponentSide) != 0L
        val isPieceSacrifice = movedPieceValue >= 3 &&
            movedPieceValue > capturedValue &&
            destAttackedByOpponent &&
            plyIndex >= 6

        val isEngineEndorsed = isTopMove || winDrop <= 0.015f
        if (isPieceSacrifice && isEngineEndorsed && (moverWinAfter >= 0.58f || (moverMateAfter != null && moverMateAfter > 0))) {
            return MoveClassification.BRILLIANT
        }

        // 5. Great Move (!): Engine's #1 move delivering a decisive tactical blow, mate, promotion, or critical escape
        val isCheckOrMate = boardAfter.isMated || boardAfter.isKingAttacked
        val wasInCheck = boardBefore.isKingAttacked
        val isPromotion = move.promotion != Piece.NONE
        val isCapture = capturedPiece != Piece.NONE
        if (isTopMove && legalCount >= 3) {
            val foundMate = moverMateAfter != null && moverMateAfter > 0 && plyIndex >= 5
            val criticalTactic = (isCheckOrMate || isPromotion || (isCapture && capturedValue >= 3)) &&
                moverWinAfter >= 0.62f &&
                plyIndex >= 6
            val criticalDefense = wasInCheck && moverWinAfter >= 0.45f
            if (foundMate || criticalTactic || criticalDefense) {
                return MoveClassification.GREAT
            }
        }

        // 6. Best Move (★): Selective — show when player found Stockfish's exact #1 move on a meaningful play
        if (isTopMove && legalCount >= 3 && plyIndex >= 4) {
            val isTacticalOrStructural = isCapture || isCheckOrMate || isPromotion ||
                (movingPiece.pieceType == PieceType.KING && kotlin.math.abs(move.from.file.ordinal - move.to.file.ordinal) == 2)
            val meaningfulEdge = kotlin.math.abs(moverWinAfter - 0.5f) >= 0.08f
            if (isTacticalOrStructural || meaningfulEdge) {
                return MoveClassification.BEST
            }
        }

        // Routine / neutral / slight inaccuracy: keep clean without badge clutter
        return null
    }

    private fun moverWinChance(eval: EngineEvaluation, moverSide: Side): Float {
        val whiteWin = eval.whiteAdvantageFraction()
        return if (moverSide == Side.WHITE) whiteWin else 1f - whiteWin
    }

    private fun moverMateMoves(eval: EngineEvaluation, moverSide: Side): Int? {
        if (eval.isTerminalWhiteWin) return if (moverSide == Side.WHITE) 1 else -1
        if (eval.isTerminalBlackWin) return if (moverSide == Side.BLACK) 1 else -1
        val mateForWhite = eval.mateInMovesForWhite ?: return null
        return if (moverSide == Side.WHITE) mateForWhite else -mateForWhite
    }

    private fun pieceValue(type: PieceType?): Int = when (type) {
        PieceType.PAWN -> 1
        PieceType.KNIGHT -> 3
        PieceType.BISHOP -> 3
        PieceType.ROOK -> 5
        PieceType.QUEEN -> 9
        else -> 0
    }
}
