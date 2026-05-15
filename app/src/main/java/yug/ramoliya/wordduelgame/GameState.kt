package yug.ramoliya.wordduelgame

enum class GamePhase {
    SPLASH,        // Splash Screen
    HOME,          // Main menu
    ROOM,          // Room created, waiting for guest
    IDENTIFY,      // Connecting, handshake for Connection IDs
    WAIT_READY,    // Waiting for both players to be READY for next round
    PICK_LETTER,   // Form to pick a letter
    WAIT_LETTER,   // Waiting for opponent to pick letter
    PLAYING,       // Entering words
    ROUND_OVER,    // Showing round winner and word
    MATCH_OVER     // Showing match winner
}

data class GameState(
    val phase: GamePhase = GamePhase.HOME,
    val name: String = "",
    val roomId: String = "",
    
    // Connections
    val isHost: Boolean = false,
    val hostConnId: String = "",
    val guestConnId: String = "",
    val myConnId: String = "",
    val oppConnId: String = "",

    // Match Stats
    val round: Int = 1,
    val myScore: Int = 0,
    val oppScore: Int = 0,
    
    // Round Info
    val message: String = "",
    val startLetter: String = "",
    val endLetter: String = "",
    val winningWord: String = "",
    val roundWinnerId: String = ""
)