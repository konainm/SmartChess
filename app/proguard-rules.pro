# Preserve JNI native methods and entry points for Stockfish 19
-keep class com.example.stockfishchess.engine.StockfishEngine {
    native <methods>;
}

# Preserve chesslib enums and board/move types used via valueOf() and JNI/UCI conversion
-keep class com.github.bhlangonijr.chesslib.** { *; }

# Preserve enum valueOf/values for persisted DataStore & saved-game codecs
-keepclassmembers enum com.example.stockfishchess.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
