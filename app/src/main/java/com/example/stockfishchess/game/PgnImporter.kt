package com.example.stockfishchess.game

import com.example.stockfishchess.nearby.NearbyProtocol
import com.example.stockfishchess.utils.PipeCodec
import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.Constants
import com.github.bhlangonijr.chesslib.Piece
import com.github.bhlangonijr.chesslib.PieceType
import com.github.bhlangonijr.chesslib.Side
import com.github.bhlangonijr.chesslib.Square
import com.github.bhlangonijr.chesslib.move.Move
import com.github.bhlangonijr.chesslib.move.MoveGenerator

object PgnImporter {
    const val MAX_PGN_CHARS = 256_000
    const val MAX_PLIES = 1_000
    private const val MAX_TAG_VALUE_LENGTH = 64

    private val RESULT_TOKENS = setOf("1-0", "0-1", "1/2-1/2", "*")
    private val WHITESPACE_REGEX = Regex("""\s+""")
    private val LEADING_MOVE_NUMBER_REGEX = Regex("""^\d+\.+""")

    fun parseToSavedGame(
        rawPgn: String,
        customTitle: String? = null
    ): Result<SavedGame> {
        if (rawPgn.length > MAX_PGN_CHARS) {
            return Result.failure(
                IllegalArgumentException("PGN is too large (max ${MAX_PGN_CHARS / 1024} KB).")
            )
        }
        val trimmed = rawPgn.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("Please paste PGN text or pick a .pgn file."))
        }

        // 1. Extract header tags and movetext in a single linear O(N) pass (zero regex backtracking)
        val (tags, movetextRaw) = extractTagsAndMovetext(trimmed)
        val cleanedMovetext = stripCommentsAndVariations(movetextRaw)

        // 2. Setup and strictly validate initial board (supports custom FEN PGNs too)
        val initialFen = tags["FEN"]?.trim()?.takeIf { it.isNotEmpty() }
            ?: Constants.startStandardFENPosition
        val board = Board()
        if (initialFen != Constants.startStandardFENPosition) {
            val fenError = FenValidator.validate(initialFen)
            if (fenError != null) {
                return Result.failure(IllegalArgumentException("Invalid FEN header in PGN: $fenError"))
            }
            val loaded = runCatching { board.loadFromFen(initialFen) }.isSuccess
            if (!loaded) {
                return Result.failure(IllegalArgumentException("Invalid FEN header in PGN."))
            }
        }

        // 3. Tokenize movetext and resolve each SAN move
        val rawTokens = cleanedMovetext
            .split(WHITESPACE_REGEX)
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        val parsedUciMoves = mutableListOf<String>()
        var trailingResult: String? = null

        for (rawToken in rawTokens) {
            // Stop at result marker
            if (rawToken in RESULT_TOKENS) {
                trailingResult = rawToken
                break
            }
            // Skip NAG glyphs ($1, $14, etc.) and en-passant suffix tokens
            if (rawToken.startsWith("$")) continue
            if (rawToken.equals("e.p.", ignoreCase = true)) continue

            // Handle move numbers stuck directly onto a move like "1.e4" or "12...Nf6"
            val token = LEADING_MOVE_NUMBER_REGEX.replace(rawToken, "").trim()
            if (token.isEmpty()) continue
            if (token in RESULT_TOKENS) {
                trailingResult = token
                break
            }

            if (parsedUciMoves.size >= MAX_PLIES) {
                return Result.failure(
                    IllegalArgumentException("PGN exceeds the maximum supported length of $MAX_PLIES half-moves.")
                )
            }

            val legalMoves = runCatching { MoveGenerator.generateLegalMoves(board) }.getOrDefault(emptyList())
            val matchedMove = matchSanMove(board, legalMoves, token)
                ?: return Result.failure(
                    IllegalArgumentException("Could not parse move \"$token\" (ply ${parsedUciMoves.size + 1}).")
                )

            val applied = runCatching { board.doMove(matchedMove) }.getOrDefault(false)
            if (!applied) {
                return Result.failure(
                    IllegalArgumentException("Illegal move \"$token\" (ply ${parsedUciMoves.size + 1}).")
                )
            }
            parsedUciMoves.add(NearbyProtocol.toUci(matchedMove))
        }

        if (parsedUciMoves.isEmpty() && initialFen == Constants.startStandardFENPosition) {
            return Result.failure(IllegalArgumentException("No valid chess moves found in the PGN."))
        }

        val whiteName = tags["White"]
            ?.takeIf { it.isNotBlank() && it != "?" }
            ?.let { PipeCodec.sanitizeLabel(it, MAX_TAG_VALUE_LENGTH, "White") }
            ?: "White"
        val blackName = tags["Black"]
            ?.takeIf { it.isNotBlank() && it != "?" }
            ?.let { PipeCodec.sanitizeLabel(it, MAX_TAG_VALUE_LENGTH, "Black") }
            ?: "Black"
        val eventName = tags["Event"]
            ?.takeIf { it.isNotBlank() && it != "?" }
            ?.let { PipeCodec.sanitizeLabel(it, MAX_TAG_VALUE_LENGTH) }
            ?.takeIf { it.isNotBlank() }

        val resolvedTitle = customTitle
            ?.let { PipeCodec.sanitizeLabel(it, MAX_TAG_VALUE_LENGTH) }
            ?.takeIf { it.isNotEmpty() }
            ?: when {
                whiteName != "White" || blackName != "Black" ->
                    PipeCodec.sanitizeLabel("$whiteName vs $blackName", MAX_TAG_VALUE_LENGTH, "Imported PGN")
                eventName != null -> eventName
                else -> "Imported PGN"
            }

        val tagResult = tags["Result"]?.takeIf { it in RESULT_TOKENS }
        val finalResult = when {
            board.isMated -> if (board.sideToMove == Side.WHITE) "0-1" else "1-0"
            board.isStaleMate || board.isDraw -> "1/2-1/2"
            trailingResult != null && trailingResult != "*" -> trailingResult
            tagResult != null -> tagResult
            else -> "*"
        }

        val moveCount = parsedUciMoves.size
        val moveLabel = if (moveCount == 1) "1 move" else "$moveCount moves"
        val statusSummary = when {
            board.isMated -> {
                val winner = if (board.sideToMove == Side.WHITE) "Black" else "White"
                "Checkmate! $winner wins • $moveLabel"
            }
            board.isStaleMate -> "Stalemate! Draw • $moveLabel"
            board.isDraw -> "Draw • $moveLabel"
            finalResult == "1-0" -> "White wins (1-0) • $moveLabel"
            finalResult == "0-1" -> "Black wins (0-1) • $moveLabel"
            finalResult == "1/2-1/2" -> "Draw (1/2-1/2) • $moveLabel"
            else -> "$moveLabel • Imported"
        }

        val playedDate = parsePlayedDate(tags)

        return Result.success(
            SavedGame(
                title = resolvedTitle,
                savedAtMs = System.currentTimeMillis(),
                mode = GameMode.TWO_PLAYER,
                playerSide = Side.WHITE,
                engineElo = 3650,
                timeMinutes = 0,
                whiteTimeMs = 0L,
                blackTimeMs = 0L,
                initialFen = initialFen,
                uciMoves = parsedUciMoves,
                resultTag = finalResult,
                statusSummary = statusSummary,
                allowHints = false,
                pieceOrientation = BoardPieceOrientation.FACE_WHITE,
                whitePlayerName = whiteName,
                blackPlayerName = blackName,
                isImportedPgn = true,
                playedDate = playedDate
            )
        )
    }

    internal fun parsePlayedDate(tags: Map<String, String>): String? {
        val candidates = listOfNotNull(
            tags["Date"],
            tags["UTCDate"],
            tags["EventDate"]
        )
        for (raw in candidates) {
            formatPgnDate(raw)?.let { return it }
        }
        return null
    }

    private fun formatPgnDate(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed == "?" || trimmed.all { it == '?' || it == '.' || it == '-' || it == '/' }) {
            return null
        }
        val parts = trimmed.split('.', '-', '/')
        val year = parts.getOrNull(0)?.toIntOrNull()?.takeIf { it in 1000..2999 } ?: return null
        val month = parts.getOrNull(1)?.toIntOrNull()?.takeIf { it in 1..12 }
        val day = parts.getOrNull(2)?.toIntOrNull()?.takeIf { it in 1..31 }
        val monthNames = arrayOf(
            "Jan", "Feb", "Mar", "Apr", "May", "Jun",
            "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
        )
        return when {
            month != null && day != null -> "${monthNames[month - 1]} $day, $year"
            month != null -> "${monthNames[month - 1]} $year"
            else -> year.toString()
        }
    }

    /**
     * Linear single-pass parser for PGN header tags `[Key "Value"]` that avoids regex
     * recursion/backtracking DoS on malicious or unclosed tag strings.
     */
    private fun extractTagsAndMovetext(input: String): Pair<Map<String, String>, String> {
        val tags = mutableMapOf<String, String>()
        val movetext = StringBuilder(input.length)
        var i = 0
        val n = input.length

        while (i < n) {
            if (input[i] == '[') {
                val parsed = tryParseTag(input, i)
                if (parsed != null) {
                    val (key, value, nextIndex) = parsed
                    tags[key] = value
                    movetext.append(' ')
                    i = nextIndex
                    continue
                }
            }
            movetext.append(input[i])
            i++
        }
        return tags to movetext.toString()
    }

    private fun tryParseTag(input: String, startIndex: Int): Triple<String, String, Int>? {
        val n = input.length
        var i = startIndex + 1
        while (i < n && input[i].isWhitespace()) i++

        val keyStart = i
        while (i < n && (input[i].isLetterOrDigit() || input[i] == '_')) i++
        if (i == keyStart) return null
        val key = input.substring(keyStart, i)

        val wsStart = i
        while (i < n && input[i].isWhitespace()) i++
        if (i == wsStart || i >= n || input[i] != '"') return null
        i++ // consume opening quote

        val valueBuilder = StringBuilder()
        var closedQuote = false
        while (i < n) {
            val ch = input[i]
            if (ch == '\\' && i + 1 < n) {
                val next = input[i + 1]
                if (next == '"' || next == '\\') {
                    valueBuilder.append(next)
                } else {
                    valueBuilder.append(ch).append(next)
                }
                i += 2
            } else if (ch == '"') {
                closedQuote = true
                i++
                break
            } else if (ch == '\n' || ch == '\r') {
                return null
            } else {
                valueBuilder.append(ch)
                i++
            }
        }
        if (!closedQuote) return null

        while (i < n && input[i].isWhitespace()) i++
        if (i >= n || input[i] != ']') return null
        i++ // consume closing bracket

        return Triple(key, valueBuilder.toString().trim(), i)
    }

    private fun stripCommentsAndVariations(input: String): String {
        val sb = StringBuilder(input.length)
        var i = 0
        var parenDepth = 0
        var inBrace = false
        var inLineComment = false

        while (i < input.length) {
            val ch = input[i]
            when {
                inLineComment -> {
                    if (ch == '\n' || ch == '\r') {
                        inLineComment = false
                        sb.append(' ')
                    }
                }
                inBrace -> {
                    if (ch == '}') {
                        inBrace = false
                        sb.append(' ')
                    }
                }
                parenDepth > 0 -> {
                    if (ch == '{') {
                        inBrace = true
                    } else if (ch == '(') {
                        parenDepth++
                    } else if (ch == ')') {
                        parenDepth--
                        if (parenDepth == 0) sb.append(' ')
                    }
                }
                ch == ';' -> {
                    inLineComment = true
                }
                ch == '{' -> {
                    inBrace = true
                }
                ch == '(' -> {
                    parenDepth++
                }
                else -> sb.append(ch)
            }
            i++
        }
        return sb.toString()
    }

    private fun matchSanMove(board: Board, legalMoves: List<Move>, rawSan: String): Move? {
        // Clean check/mate/annotation suffixes (+, #, !, ?)
        var clean = rawSan.trimEnd('+', '#', '!', '?')
        if (clean.endsWith("e.p.", ignoreCase = true)) {
            clean = clean.dropLast(4).trimEnd('+', '#', '!', '?')
        }
        if (clean.isEmpty()) return null

        // Castling (accepts O-O, 0-0, O-O-O, 0-0-0)
        val upper = clean.uppercase()
        if (upper == "O-O" || upper == "0-0") {
            return legalMoves.firstOrNull { move ->
                board.getPiece(move.from).pieceType == PieceType.KING &&
                    move.to.file.ordinal - move.from.file.ordinal == 2
            }
        }
        if (upper == "O-O-O" || upper == "0-0-0") {
            return legalMoves.firstOrNull { move ->
                board.getPiece(move.from).pieceType == PieceType.KING &&
                    move.from.file.ordinal - move.to.file.ordinal == 2
            }
        }

        // Promotion extraction (supports e8=Q, e8Q, exd8=N, etc.)
        var promoType: PieceType? = null
        val eqIdx = clean.indexOf('=')
        if (eqIdx != -1 && eqIdx + 1 < clean.length) {
            promoType = parsePieceType(clean[eqIdx + 1].uppercaseChar())
            clean = clean.substring(0, eqIdx)
        } else if (clean.length >= 3 && clean.last() in listOf('Q', 'R', 'B', 'N')) {
            val maybePromo = parsePieceType(clean.last())
            val withoutPromo = clean.dropLast(1)
            if (withoutPromo.length >= 2 &&
                withoutPromo[withoutPromo.length - 2] in 'a'..'h' &&
                withoutPromo.last() in listOf('1', '8')
            ) {
                promoType = maybePromo
                clean = withoutPromo
            }
        }

        // Strip capture marker 'x' or ':'
        val noCapture = clean.replace("x", "").replace("X", "").replace(":", "")
        if (noCapture.length < 2) return null

        val destStr = noCapture.takeLast(2).lowercase()
        val destSquare = runCatching { Square.valueOf(destStr.uppercase()) }.getOrNull()
        if (destSquare != null) {
            val prefix = noCapture.dropLast(2)
            val expectedPieceType = if (prefix.isNotEmpty() && prefix[0] in listOf('K', 'Q', 'R', 'B', 'N')) {
                parsePieceType(prefix[0])
            } else {
                PieceType.PAWN
            }
            val disambig = if (expectedPieceType != PieceType.PAWN) prefix.drop(1) else prefix

            var fromFileChar: Char? = null
            var fromRankChar: Char? = null
            for (ch in disambig) {
                when (ch) {
                    in 'a'..'h' -> fromFileChar = ch
                    in '1'..'8' -> fromRankChar = ch
                }
            }

            val candidates = legalMoves.filter { move ->
                if (move.to != destSquare) return@filter false
                val piece = board.getPiece(move.from)
                if (piece.pieceType != expectedPieceType) return@filter false
                val fromCoord = move.from.name.lowercase()
                if (fromFileChar != null && fromCoord[0] != fromFileChar) return@filter false
                if (fromRankChar != null && fromCoord[1] != fromRankChar) return@filter false
                if (promoType != null) {
                    move.promotion.pieceType == promoType
                } else {
                    move.promotion == Piece.NONE
                }
            }
            if (candidates.isNotEmpty()) {
                return candidates.first()
            }
        }

        // Fallback: accept raw UCI format (e.g. "e2e4", "e7e8q")
        val uciMove = NearbyProtocol.parseUciMove(clean, board.sideToMove)
        if (uciMove != null && legalMoves.contains(uciMove)) {
            return uciMove
        }
        return null
    }

    private fun parsePieceType(ch: Char): PieceType? = when (ch) {
        'K' -> PieceType.KING
        'Q' -> PieceType.QUEEN
        'R' -> PieceType.ROOK
        'B' -> PieceType.BISHOP
        'N' -> PieceType.KNIGHT
        else -> null
    }
}
