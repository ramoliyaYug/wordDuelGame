package yug.ramoliya.wordduelgame

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject

class GameViewModel : ViewModel() {

    private val ws = WebSocketManager()

    var state by mutableStateOf(GameState(phase = GamePhase.SPLASH))
        private set

    fun connect() {
        ws.connect("wss://ohm64ca9hk.execute-api.ap-south-1.amazonaws.com/dev/") {
            handleServerMessage(it)
        }
    }

    private fun handleServerMessage(msg: String) {
        val json = JSONObject(msg)
        val type = json.optString("type")

        viewModelScope.launch {
            when (type) {
                "ROOM_CREATED" -> {
                    val newRoomId = json.getString("roomId")
                    state = state.copy(
                        roomId = newRoomId,
                        phase = GamePhase.ROOM,
                        message = "Waiting for Opponent to join..."
                    )
                }

                "START" -> {
                    // Both players are in the room! Handshake.
                    state = state.copy(
                        phase = GamePhase.IDENTIFY,
                        message = "Synchronizing Players..."
                    )
                    
                    val handshakeMsg = if (state.isHost) "ID|HOST" else "ID|GUEST"
                    ws.send("""{"action":"submitLetter","roomId":"${state.roomId}","letter":"$handshakeMsg"}""")
                }

                "LETTER_RECEIVED" -> {
                    val lettersObj = json.optJSONObject("letters") ?: JSONObject()
                    
                    var hConnId = state.hostConnId
                    var gConnId = state.guestConnId

                    // 1. Identify connections if missing
                    val keys = lettersObj.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        val value = lettersObj.getString(key)

                        if (value == "ID|HOST") hConnId = key
                        if (value == "ID|GUEST") gConnId = key
                    }

                    val myConn = if (state.isHost) hConnId else gConnId
                    val oppConn = if (state.isHost) gConnId else hConnId

                    // Save identified IDs
                    if (state.hostConnId.isEmpty() && hConnId.isNotEmpty() && gConnId.isNotEmpty()) {
                        state = state.copy(
                            hostConnId = hConnId,
                            guestConnId = gConnId,
                            myConnId = myConn,
                            oppConnId = oppConn
                        )
                        // Handshake is done! Tell everyone we are ready for Round 1
                        ws.send("""{"action":"submitLetter","roomId":"${state.roomId}","letter":"READY"}""")
                        return@launch
                    }

                    // Must have both to proceed
                    if (hConnId.isEmpty() || gConnId.isEmpty()) return@launch

                    var hostVal = if (lettersObj.has(hConnId)) lettersObj.getString(hConnId) else ""
                    var guestVal = if (lettersObj.has(gConnId)) lettersObj.getString(gConnId) else ""

                    // 2. Check for Winner
                    var roundWinId = ""
                    var wWord = ""
                    if (hostVal.startsWith("WORD_WIN|")) {
                        roundWinId = hConnId
                        wWord = hostVal.substringAfter("WORD_WIN|")
                    } else if (guestVal.startsWith("WORD_WIN|")) {
                        roundWinId = gConnId
                        wWord = guestVal.substringAfter("WORD_WIN|")
                    }

                    if (roundWinId.isNotEmpty() && state.phase == GamePhase.PLAYING) {
                        val iWon = (roundWinId == state.myConnId)
                        state = state.copy(
                            phase = GamePhase.ROUND_OVER,
                            roundWinnerId = roundWinId,
                            winningWord = wWord,
                            myScore = if (iWon) state.myScore + 1 else state.myScore,
                            oppScore = if (!iWon) state.oppScore + 1 else state.oppScore,
                            message = if (iWon) "You Won Round ${state.round}! 🎉" else "Opponent Won Round ${state.round} ❌"
                        )
                        
                        delay(4000) // Show result for 4 seconds
                        
                        if (state.round >= 5) {
                            state = state.copy(
                                phase = GamePhase.MATCH_OVER,
                                message = if (state.myScore > state.oppScore) "YOU WON THE MATCH 🏆" else "OPPONENT WON MATCH 😢"
                            )
                        } else {
                            state = state.copy(
                                round = state.round + 1,
                                phase = GamePhase.WAIT_READY,
                                message = "Waiting for next round...",
                                startLetter = "",
                                endLetter = "",
                                winningWord = "",
                                roundWinnerId = ""
                            )
                            ws.send("""{"action":"submitLetter","roomId":"${state.roomId}","letter":"READY"}""")
                        }
                        return@launch
                    }

                    // 3. Handle Ready phase (Before picking letters)
                    if (state.phase == GamePhase.WAIT_READY || state.phase == GamePhase.IDENTIFY) {
                        if (hostVal == "READY" && guestVal == "READY") {
                            state = state.copy(phase = GamePhase.PICK_LETTER, message = "Pick a letter!")
                        }
                        return@launch
                    }

                    // 4. Handle Letter Picking Phase
                    if (state.phase == GamePhase.PICK_LETTER || state.phase == GamePhase.WAIT_LETTER) {
                        var sLet = ""
                        var eLet = ""
                        
                        if (hostVal.startsWith("LETTER|")) sLet = hostVal.substringAfter("LETTER|").uppercase()
                        if (guestVal.startsWith("LETTER|")) eLet = guestVal.substringAfter("LETTER|").uppercase()
                        
                        val myL = if (state.isHost) sLet else eLet

                        if (sLet.isNotEmpty() && eLet.isNotEmpty()) {
                            state = state.copy(
                                phase = GamePhase.PLAYING, 
                                startLetter = sLet, 
                                endLetter = eLet,
                                message = "Type a word quickly!"
                            )
                        } else if (myL.isNotEmpty()) {
                            state = state.copy(
                                phase = GamePhase.WAIT_LETTER, 
                                message = "Waiting for Opponent's letter..."
                            )
                        }
                    }
                }
                
                // Note: We ignore WINNER and INVALID_WORD because we handle validation locally now!
            }
        }
    }

    fun createRoom(name: String) {
        state = GameState(
            name = name, 
            isHost = true, 
            round = 1, 
            phase = GamePhase.ROOM
        )
        ws.send("""{"action":"createRoom","name":"$name"}""")
    }

    fun joinRoom(name: String, room: String) {
        state = GameState(
            name = name, 
            isHost = false, 
            round = 1, 
            roomId = room,
            phase = GamePhase.ROOM
        )
        // Just setting message here, wait for server's "START"
        ws.send("""{"action":"joinRoom","name":"$name","roomId":"$room"}""")
    }

    fun submitLetter(letter: String) {
        val cleanLetter = letter.trim().uppercase()
        state = state.copy(phase = GamePhase.WAIT_LETTER)
        ws.send("""{"action":"submitLetter","roomId":"${state.roomId}","letter":"LETTER|$cleanLetter"}""")
    }

    fun resetToHome() {
        state = GameState(phase = GamePhase.HOME)
    }

    fun submitWord(word: String) {
        val cleanWord = word.trim().lowercase()

        val start = state.startLetter.lowercase()
        val end = state.endLetter.lowercase()

        if (start.isEmpty() || end.isEmpty()) return

        if (cleanWord.startsWith(start) && cleanWord.endsWith(end)) {
            // Local Validation passed! Broadcast my win!
            ws.send("""{"action":"submitLetter","roomId":"${state.roomId}","letter":"WORD_WIN|$cleanWord"}""")
        } else {
            state = state.copy(message = "Invalid! Must start with '${start.uppercase()}' and end with '${end.uppercase()}'")
            
            // Revert message back to 'Type a word' after 2 secs
            viewModelScope.launch {
                delay(2000)
                if (state.phase == GamePhase.PLAYING) {
                    state = state.copy(message = "Type a word quickly!")
                }
            }
        }
    }
}