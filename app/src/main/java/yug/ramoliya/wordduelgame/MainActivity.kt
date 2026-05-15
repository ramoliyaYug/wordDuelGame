package yug.ramoliya.wordduelgame

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.delay

// Dark Theme Colors
val DarkBackgroundStart = Color(0xFF0F172A)
val DarkBackgroundEnd = Color(0xFF1E1B4B)
val PrimaryNeon = Color(0xFF38BDF8)
val SecondaryNeon = Color(0xFFF472B6)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        val prefs = getSharedPreferences("WordDuelPrefs", Context.MODE_PRIVATE)
        val savedName = prefs.getString("USERNAME", "") ?: ""

        setContent {
            val colorScheme = darkColorScheme(
                primary = PrimaryNeon,
                secondary = SecondaryNeon,
                background = DarkBackgroundStart,
                surface = Color(0xFF1E293B),
                onPrimary = Color.Black,
                onSurface = Color.White
            )

            MaterialTheme(colorScheme = colorScheme) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = Color.Transparent
                ) {
                    val vm: GameViewModel = viewModel()
                    val state = vm.state

                    // Global Background Gradient
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Brush.verticalGradient(listOf(DarkBackgroundStart, DarkBackgroundEnd)))
                    )

                    // Connect WS smoothly in background
                    LaunchedEffect(Unit) {
                        vm.connect()
                    }

                    // Map Phases to screens
                    when (state.phase) {
                        GamePhase.SPLASH -> SplashScreen(vm)
                        GamePhase.HOME -> HomeScreen(vm, savedName) { newName ->
                            prefs.edit().putString("USERNAME", newName).apply()
                        }
                        GamePhase.ROOM -> RoomScreen(state, vm)
                        GamePhase.IDENTIFY,
                        GamePhase.WAIT_READY,
                        GamePhase.PICK_LETTER,
                        GamePhase.WAIT_LETTER,
                        GamePhase.PLAYING,
                        GamePhase.ROUND_OVER -> GameScreen(vm, state)
                        GamePhase.MATCH_OVER -> MatchOverScreen(state, vm)
                    }
                }
            }
        }
    }
}

@Composable
fun SplashScreen(vm: GameViewModel) {
    val scale = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        scale.animateTo(
            targetValue = 1f,
            animationSpec = tween(1000, easing = FastOutSlowInEasing)
        )
        delay(1000)
        vm.resetToHome()
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "WORD",
                style = MaterialTheme.typography.displayLarge.copy(
                    fontWeight = FontWeight.Black,
                    letterSpacing = 4.sp,
                    color = PrimaryNeon
                ),
                modifier = Modifier.scale(scale.value)
            )
            Text(
                text = "DUEL",
                style = MaterialTheme.typography.displayMedium.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 8.sp,
                    color = SecondaryNeon
                ),
                modifier = Modifier.scale(scale.value)
            )
        }
    }
}

@Composable
fun HomeScreen(vm: GameViewModel, savedName: String, onSaveName: (String) -> Unit) {
    var name by remember { mutableStateOf(savedName) }
    var room by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Word Duel 🎮", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Black)
        Spacer(Modifier.height(12.dp))
        Text("First to enter a valid word wins the round!", color = Color.LightGray)

        Spacer(Modifier.height(40.dp))

        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Your Name") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = PrimaryNeon,
                focusedLabelColor = PrimaryNeon
            )
        )

        Spacer(Modifier.height(24.dp))

        Button(
            onClick = {
                if (name.isNotBlank()) {
                    onSaveName(name)
                    vm.createRoom(name)
                }
            },
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = PrimaryNeon)
        ) {
            Text("Create Room", fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }

        Spacer(Modifier.height(32.dp))
        Text("— OR —", fontWeight = FontWeight.Bold, color = Color.Gray)
        Spacer(Modifier.height(32.dp))

        OutlinedTextField(
            value = room,
            onValueChange = { room = it },
            label = { Text("Enter Room ID") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = SecondaryNeon,
                focusedLabelColor = SecondaryNeon
            )
        )

        Spacer(Modifier.height(24.dp))

        Button(
            onClick = {
                if (name.isNotBlank() && room.isNotBlank()) {
                    onSaveName(name)
                    vm.joinRoom(name, room)
                }
            },
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = SecondaryNeon)
        ) {
            Text("Join Room", fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun RoomScreen(state: GameState, vm: GameViewModel) {
    BackHandler { vm.resetToHome() }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Room Created ✅", style = MaterialTheme.typography.headlineMedium, color = PrimaryNeon)
            Spacer(Modifier.height(16.dp))

            Text("Share this Room ID with your opponent:", style = MaterialTheme.typography.bodyLarge, color = Color.LightGray)
            Spacer(Modifier.height(16.dp))
            
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.5f),
                shape = RoundedCornerShape(16.dp),
                shadowElevation = 8.dp
            ) {
                Text(
                    state.roomId,
                    style = MaterialTheme.typography.displayMedium.copy(letterSpacing = 4.sp, fontWeight = FontWeight.Bold),
                    modifier = Modifier.padding(horizontal = 32.dp, vertical = 24.dp),
                    color = Color.White
                )
            }

            Spacer(Modifier.height(32.dp))
            CircularProgressIndicator(color = SecondaryNeon)
            Spacer(Modifier.height(16.dp))
            Text(state.message, color = Color.LightGray)
            
            Spacer(Modifier.height(32.dp))
            Button(onClick = { vm.resetToHome() }, colors = ButtonDefaults.textButtonColors()) {
                Text("Cancel", color = Color.Gray)
            }
        }
    }
}

@OptIn(ExperimentalAnimationApi::class)
@Composable
fun GameScreen(vm: GameViewModel, state: GameState) {
    BackHandler { vm.resetToHome() }
    
    var input by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Score Board
        Surface(
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.4f),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("YOU", fontWeight = FontWeight.Black, color = PrimaryNeon)
                    Text("${state.myScore}", style = MaterialTheme.typography.headlineLarge)
                }
                
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("ROUND", fontWeight = FontWeight.Bold, color = Color.LightGray)
                    Text("${state.round} / 5", style = MaterialTheme.typography.titleLarge)
                }
                
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("OPPONENT", fontWeight = FontWeight.Black, color = SecondaryNeon)
                    Text("${state.oppScore}", style = MaterialTheme.typography.headlineLarge)
                }
            }
        }
        
        Spacer(Modifier.height(40.dp))

        // Target letters
        if (state.startLetter.isNotEmpty() || state.endLetter.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                LetterBox("Starts With", state.startLetter, PrimaryNeon)
                LetterBox("Ends With", state.endLetter, SecondaryNeon)
            }
        }

        Spacer(Modifier.weight(1f))

        AnimatedContent(targetState = state.phase, label = "GamePhaseTransition") { phase ->
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                when (phase) {
                    GamePhase.IDENTIFY, GamePhase.WAIT_READY -> {
                        CircularProgressIndicator(color = PrimaryNeon)
                        Spacer(Modifier.height(16.dp))
                        Text(state.message, color = Color.LightGray)
                    }

                    GamePhase.PICK_LETTER -> {
                        Text("Pick a Letter", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(24.dp))

                        OutlinedTextField(
                            value = input,
                            onValueChange = { 
                                input = it.filter { ch -> ch.isLetter() }.take(1).uppercase()
                            },
                            singleLine = true,
                            textStyle = LocalTextStyle.current.copy(textAlign = TextAlign.Center, fontSize = 32.sp, fontWeight = FontWeight.Bold),
                            modifier = Modifier.width(120.dp),
                            shape = RoundedCornerShape(16.dp)
                        )

                        Spacer(Modifier.height(24.dp))

                        Button(
                            onClick = {
                                if (input.isNotBlank()) {
                                    vm.submitLetter(input)
                                    input = ""
                                }
                            },
                            modifier = Modifier.fillMaxWidth().height(56.dp),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryNeon)
                        ) {
                            Text("Submit Letter", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    GamePhase.WAIT_LETTER -> {
                        CircularProgressIndicator(color = SecondaryNeon)
                        Spacer(Modifier.height(16.dp))
                        Text(state.message, color = Color.LightGray)
                    }

                    GamePhase.PLAYING -> {
                        Text("Type your word fast!", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(24.dp))

                        OutlinedTextField(
                            value = input,
                            onValueChange = {
                                input = it.filter { ch -> ch.isLetter() }
                            },
                            singleLine = true,
                            textStyle = LocalTextStyle.current.copy(fontSize = 24.sp),
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = PrimaryNeon
                            )
                        )

                        Spacer(Modifier.height(24.dp))

                        Button(
                            onClick = {
                                if (input.isNotBlank()) {
                                    vm.submitWord(input)
                                    input = ""
                                }
                            },
                            modifier = Modifier.fillMaxWidth().height(56.dp),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryNeon)
                        ) {
                            Text("Submit Word", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    GamePhase.ROUND_OVER -> {
                        val iWon = state.myScore > state.oppScore || state.message.contains("You") // Simplistic check just for coloring
                        val resultColor = if (iWon) Color(0xFF4ADE80) else Color(0xFFF87171)
                        
                        Text(
                            text = state.message, 
                            style = MaterialTheme.typography.headlineMedium, 
                            color = resultColor,
                            fontWeight = FontWeight.Black
                        )
                        if (state.winningWord.isNotEmpty()) {
                            Spacer(Modifier.height(24.dp))
                            Text("Winning Word:", color = Color.LightGray)
                            Text(
                                text = state.winningWord.uppercase(), 
                                style = MaterialTheme.typography.displayMedium,
                                fontWeight = FontWeight.Black,
                                color = Color.White
                            )
                        }
                        Spacer(Modifier.height(32.dp))
                        CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp)
                        Spacer(Modifier.height(16.dp))
                        Text("Preparing next round...", color = Color.LightGray)
                    }
                    
                    else -> {}
                }
            }
        }

        Spacer(Modifier.weight(1f))
        
        Text(
            text = if (state.phase == GamePhase.PLAYING || state.phase == GamePhase.WAIT_LETTER) state.message else "", 
            color = Color(0xFFF87171),
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(bottom = 20.dp)
        )
    }
}

@Composable
fun LetterBox(label: String, letter: String, glowColor: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = Color.LightGray)
        Spacer(Modifier.height(12.dp))
        Surface(
            color = Color(0xFF1E293B).copy(alpha = 0.8f),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.size(100.dp),
            shadowElevation = 8.dp
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.background(
                    Brush.radialGradient(
                        colors = listOf(glowColor.copy(alpha = 0.3f), Color.Transparent),
                        radius = 120f
                    )
                )
            ) {
                Text(
                    text = if (letter.isNotEmpty()) letter else "?",
                    style = MaterialTheme.typography.displayMedium,
                    fontWeight = FontWeight.Black,
                    color = Color.White
                )
            }
        }
    }
}

@Composable
fun MatchOverScreen(state: GameState, vm: GameViewModel) {
    BackHandler { vm.resetToHome() }
    
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        val iWon = state.myScore > state.oppScore
        
        Text(
            if (iWon) "🏆" else "😢",
            fontSize = 100.sp
        )
        Spacer(Modifier.height(32.dp))
        
        Text(
            text = state.message, 
            style = MaterialTheme.typography.headlineMedium, 
            textAlign = TextAlign.Center,
            fontWeight = FontWeight.Black,
            color = if (iWon) Color(0xFF4ADE80) else Color(0xFFF87171)
        )
        
        Spacer(Modifier.height(48.dp))
        
        Surface(
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.5f),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("Final Score", style = MaterialTheme.typography.titleLarge, color = Color.LightGray)
                Spacer(Modifier.height(24.dp))
                
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceAround
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("YOU", fontWeight = FontWeight.Bold, color = PrimaryNeon)
                        Text("${state.myScore}", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Black)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("OPPONENT", fontWeight = FontWeight.Bold, color = SecondaryNeon)
                        Text("${state.oppScore}", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Black)
                    }
                }
            }
        }
        
        Spacer(Modifier.height(48.dp))
        
        Button(
            onClick = { vm.resetToHome() },
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = PrimaryNeon)
        ) {
            Text("Back to Home", fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
    }
}