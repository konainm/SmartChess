# Preserve JNI native methods and entry points for Stockfish 19
-keep class com.example.stockfishchess.engine.StockfishEngine {
    native <methods>;
}
-keep interface com.example.stockfishchess.engine.StockfishEngine$MultiPvCallback {
    void onUpdate(java.lang.String);
}
-keep class * implements com.example.stockfishchess.engine.StockfishEngine$MultiPvCallback {
    void onUpdate(java.lang.String);
}

# Preserve chesslib enums and board/move types used via valueOf() and JNI/UCI conversion
-keep class com.github.bhlangonijr.chesslib.** { *; }

# Preserve enum valueOf/values for persisted DataStore & saved-game codecs
-keepclassmembers enum com.example.stockfishchess.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
