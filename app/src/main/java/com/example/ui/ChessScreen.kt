package com.example.ui

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.model.ChessColor
import com.example.model.ChessPieceType
import com.example.model.ChessPiece

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChessGameScreen(
    viewModel: ChessViewModel = viewModel()
) {
    val currentTurn by viewModel.currentTurn.collectAsState()
    val isCheckmate by viewModel.isCheckmate.collectAsState()
    val isStalemate by viewModel.isStalemate.collectAsState()
    val winner by viewModel.winner.collectAsState()
    val hasCheck by viewModel.isCheck.collectAsState()

    val vsAI by viewModel.vsAI.collectAsState()
    val aiLevel by viewModel.aiLevel.collectAsState()
    val playerColor by viewModel.playerColor.collectAsState()

    val whiteTimeMs by viewModel.whiteTimeMs.collectAsState()
    val blackTimeMs by viewModel.blackTimeMs.collectAsState()
    val clocksEnabled by viewModel.clocksEnabled.collectAsState()

    val capturedLightPieces by viewModel.capturedLightPieces.collectAsState()
    val capturedDarkPieces by viewModel.capturedDarkPieces.collectAsState()

    var showHelpDialog by remember { mutableStateOf(false) }
    var showConfigBottomSheet by remember { mutableStateOf(false) }

    // Rotate board view automatic option
    val yawDegrees by viewModel.yawDegrees.collectAsState()
    val dynamicRotationEnabled = remember { mutableStateOf(false) }

    // Synchronize rotation with active playing turn in Local 2-Player mode
    LaunchedEffect(currentTurn, vsAI) {
        if (!vsAI && dynamicRotationEnabled.value) {
            if (currentTurn == ChessColor.BLACK) {
                // Smooth glide rotation for local player 2
                viewModel.updateCameraRotation(180f, 0f)
            } else {
                viewModel.updateCameraRotation(-180f, 0f)
            }
        }
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "SEASON 1: TOY BOX",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Black,
                                letterSpacing = 1.6.sp,
                                color = Color(0xFF4F46E5) // Indigo 600
                            )
                        )
                        Text(
                            text = "Toon Checkmate",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Black,
                                color = Color(0xFF1E293B) // Slate 800
                            )
                        )
                    }
                },
                navigationIcon = {
                    Box(
                        modifier = Modifier
                            .padding(start = 12.dp)
                            .size(42.dp)
                            .background(Color.White, RoundedCornerShape(12.dp))
                            .border(2.dp, Color(0xFFE2E8F0), RoundedCornerShape(12.dp))
                            .clickable { showHelpDialog = true }
                            .testTag("help_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = "Ayuda de Juego",
                            tint = Color(0xFF4F46E5),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                },
                actions = {
                    Box(
                        modifier = Modifier
                            .padding(end = 12.dp)
                            .size(42.dp)
                            .background(Color.White, RoundedCornerShape(12.dp))
                            .border(2.dp, Color(0xFFE2E8F0), RoundedCornerShape(12.dp))
                            .clickable { showConfigBottomSheet = true }
                            .testTag("settings_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "Ajustes de Juego",
                            tint = Color(0xFF4F46E5),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = Color(0xFFF3F0FF)
                )
            )
        },
        containerColor = Color(0xFFF3F0FF) // Immersive UI soft lavender background
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(modifier = Modifier.height(4.dp))

                // 1. OPPONENT CARD / BLACK STATS
                PlayerCard(
                    playerName = if (vsAI) "Robot $aiLevel" else "Fichas Negras",
                    playerColor = ChessColor.BLACK,
                    isActive = currentTurn == ChessColor.BLACK && winner == null,
                    clockTimeMs = blackTimeMs,
                    clocksEnabled = clocksEnabled,
                    capturedLabels = getCapturedCountList(capturedLightPieces) // White captured by Black
                )

                Spacer(modifier = Modifier.height(4.dp))

                // 2. MAIN 3D CHESS BOARD
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 2.dp)
                        .border(8.dp, Color(0xFF1E1B4B), RoundedCornerShape(24.dp)) // Thick Indigo-900 border
                        .clip(RoundedCornerShape(24.dp))
                ) {
                    ChessBoard3D(viewModel = viewModel)

                    // Overlay interactive navigation hints
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 12.dp)
                            .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(20.dp))
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = "Rotar", tint = Color.White, modifier = Modifier.size(16.dp))
                            Text(
                                "Arrastra para Rotar o Inclinar la Mesa",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    // Floating Danger Indicator for Checked state
                    if (hasCheck && winner == null) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 16.dp)
                                .background(Color(0xFFFF1744), RoundedCornerShape(24.dp))
                                .border(2.dp, Color.White, RoundedCornerShape(24.dp))
                                .padding(horizontal = 18.dp, vertical = 8.dp)
                        ) {
                            Text(
                                "⚠️ ¡JAQUE! Reacciona de prisa",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // 3. BOTTOM CONTROLLER: WHITE ELEVATED FOOTER DRAWER
                Card(
                    modifier = Modifier
                        .fillMaxWidth(),
                    shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    elevation = CardDefaults.cardElevation(defaultElevation = 12.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        PlayerCard(
                            playerName = if (vsAI) "Tú (Fichas Blancas)" else "Fichas Blancas",
                            playerColor = ChessColor.WHITE,
                            isActive = currentTurn == ChessColor.WHITE && winner == null,
                            clockTimeMs = whiteTimeMs,
                            clocksEnabled = clocksEnabled,
                            capturedLabels = getCapturedCountList(capturedDarkPieces) // Black captured by White
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        // Modern controls row
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = { viewModel.startNewGame() },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .testTag("reset_game_btn"),
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFFE11D48), // Rose 500 CTA button from Design HTML
                                    contentColor = Color.White
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PlayArrow,
                                    contentDescription = "Iniciar Copa",
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Iniciar Copa",
                                    fontWeight = FontWeight.Black,
                                    fontSize = 15.sp
                                )
                            }

                            Spacer(modifier = Modifier.width(12.dp))

                            IconButton(
                                onClick = { viewModel.resetCamera() },
                                modifier = Modifier
                                    .size(50.dp)
                                    .background(Color(0xFFE0E7FF), RoundedCornerShape(16.dp)) // Indigo 100 bg
                                    .border(2.dp, Color(0xFFC7D2FE), RoundedCornerShape(16.dp))
                            ) {
                                Icon(
                                    imageVector = Icons.Default.LocationOn,
                                    contentDescription = "Centrar Cámara",
                                    tint = Color(0xFF4F46E5), // Indigo 600 tint icon
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
            }

            // GAME END DISPLAY MODALS
            if (isCheckmate && winner != null) {
                GameEndOverlay(
                    statusTitle = "¡JAQUE MATE!",
                    statusColor = Color(0xFFFFCC00),
                    statusDescription = if (winner == ChessColor.WHITE) "¡Has salido victorioso! Las Blancas ganaron." else "La computadora ha ganado. ¡Más suerte para la próxima!",
                    buttonText = "Volver a Competir",
                    onRestart = { viewModel.startNewGame() }
                )
            } else if (isStalemate) {
                GameEndOverlay(
                    statusTitle = "¡TABLAS!",
                    statusColor = Color.LightGray,
                    statusDescription = "La partida ha concluido en un empate pacífico (Ahogado).",
                    buttonText = "Nuevo Round",
                    onRestart = { viewModel.startNewGame() }
                )
            }

            // HELP MANUAL DIALOG
            if (showHelpDialog) {
                HelpTutorialDialog(onDismiss = { showHelpDialog = false })
            }

            // SETTINGS OPTIONS BOTTOM SHEET
            if (showConfigBottomSheet) {
                ModalBottomSheet(
                    onDismissRequest = { showConfigBottomSheet = false },
                    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                    containerColor = Color(0xFFFFF1EB)
                ) {
                    AppSettingsPanel(
                        vsAI = vsAI,
                        aiLevel = aiLevel,
                        playerColor = playerColor,
                        clocksEnabled = clocksEnabled,
                        dynamicRotation = dynamicRotationEnabled.value,
                        onVsAIChanged = { viewModel.setOpponentMode(it) },
                        onLevelChanged = { viewModel.setDifficultyLevel(it) },
                        onColorChanged = { viewModel.selectPlayerColor(it) },
                        onClocksToggled = { viewModel.toggleClocks(it) },
                        onDynamicRotationChanged = { dynamicRotationEnabled.value = it },
                        onDismiss = { showConfigBottomSheet = false }
                    )
                }
            }
        }
    }
}

@Composable
fun PlayerCard(
    playerName: String,
    playerColor: ChessColor,
    isActive: Boolean,
    clockTimeMs: Long,
    clocksEnabled: Boolean,
    capturedLabels: List<CapturedItemDisplay>
) {
    val checkGlowColor = if (isActive) {
        if (playerColor == ChessColor.WHITE) Color(0xFF6366F1) else Color(0xFFFB7185)
    } else Color.Transparent

    val activeBorderModifier = if (isActive) {
        Modifier.border(3.dp, checkGlowColor, RoundedCornerShape(18.dp))
    } else Modifier

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 4.dp)
            .then(activeBorderModifier),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (playerColor == ChessColor.WHITE) {
                if (isActive) Color.White else Color(0xFFF1F5F9)
            } else {
                if (isActive) Color(0xFF1E1B4B) else Color(0xFF0F172A)
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isActive) 6.dp else 2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                // Miniature round avatar representing light or dark dolls with theme color
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .background(
                            if (playerColor == ChessColor.WHITE) Color(0xFFBAE6FD) else Color(0xFFFECDD3),
                            CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (playerColor == ChessColor.WHITE) Icons.Default.Face else Icons.Default.Warning,
                        contentDescription = "Avatar",
                        tint = if (playerColor == ChessColor.WHITE) Color(0xFF0284C7) else Color(0xFFE11D48),
                        modifier = Modifier.size(20.dp)
                    )
                }

                Spacer(modifier = Modifier.width(10.dp))

                Column {
                    Text(
                        text = playerName,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 15.sp,
                        color = if (playerColor == ChessColor.WHITE) Color(0xFF1E293B) else Color.White
                    )
                    // Captured scroll row
                    if (capturedLabels.isNotEmpty()) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(top = 2.dp)
                        ) {
                            items(capturedLabels) { item ->
                                Box(
                                    modifier = Modifier
                                        .background(Color.Gray.copy(alpha = 0.15f), CircleShape)
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        "${item.icon} x${item.count}",
                                        fontSize = 11.sp,
                                        color = if (playerColor == ChessColor.WHITE) Color(0xFF64748B) else Color(0xFF94A3B8)
                                    )
                                }
                            }
                        }
                    } else {
                        Text(
                            "Sin capturas",
                            fontSize = 11.sp,
                            color = if (playerColor == ChessColor.WHITE) Color(0xFFBAD2FF) else Color(0xFF475569)
                        )
                    }
                }
            }

            // Timers Clock
            if (clocksEnabled) {
                val secTotal = (clockTimeMs / 1000L)
                val m = secTotal / 60L
                val s = secTotal % 60L
                val clockStr = String.format("%02d:%02d", m, s)

                val clockBackground = if (clockTimeMs < 60_000L && isActive) {
                    Color(0xFFFFE4E6) // Danger Rose alert light fill
                } else if (isActive) {
                    Color(0xFFE0E7FF) // Indigo active clock fill
                } else {
                    Color(0x1F000000)
                }

                val clockTextColor = if (clockTimeMs < 60_000L && isActive) {
                    Color(0xFFE11D48) // Red Rose text
                } else if (isActive) {
                    Color(0xFF4F46E5) // Indigo active clock text
                } else if (playerColor == ChessColor.WHITE) {
                    Color(0xFF64748B)
                } else {
                    Color(0xFF94A3B8)
                }

                Box(
                    modifier = Modifier
                        .background(clockBackground, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = clockStr,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = clockTextColor
                    )
                }
            }
        }
    }
}

data class CapturedItemDisplay(val icon: String, val count: Int)

private fun getCapturedCountList(capturedList: List<ChessPiece>): List<CapturedItemDisplay> {
    val counts = capturedList.groupBy { it.type }
    return counts.map { (type, list) ->
        val emoji = when (type) {
            ChessPieceType.PAWN -> "♟️"
            ChessPieceType.KNIGHT -> "♞"
            ChessPieceType.BISHOP -> "♝"
            ChessPieceType.ROOK -> "♜"
            ChessPieceType.QUEEN -> "♛"
            ChessPieceType.KING -> "♚"
        }
        CapturedItemDisplay(emoji, list.size)
    }.sortedBy { it.count }
}

@Composable
fun AppSettingsPanel(
    vsAI: Boolean,
    aiLevel: String,
    playerColor: ChessColor,
    clocksEnabled: Boolean,
    dynamicRotation: Boolean,
    onVsAIChanged: (Boolean) -> Unit,
    onLevelChanged: (String) -> Unit,
    onColorChanged: (ChessColor) -> Unit,
    onClocksToggled: (Boolean) -> Unit,
    onDynamicRotationChanged: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            "Configuración del Tablero",
            fontWeight = FontWeight.ExtraBold,
            fontSize = 18.sp,
            color = Color(0xFF1E1B4B), // Indigo 900
            modifier = Modifier.padding(bottom = 12.dp)
        )

        HorizontalDivider(thickness = 1.5.dp, color = Color(0xFFCBD5E1))

        Spacer(modifier = Modifier.height(14.dp))

        // OPPONENT SELECTOR
        Text("Tipo de Oponente:", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color.Gray, modifier = Modifier.fillMaxWidth())
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val modifier = Modifier.weight(1f)
            FilterChip(
                selected = !vsAI,
                onClick = { onVsAIChanged(false) },
                label = { Text("Amigos (Local)") },
                modifier = modifier
            )
            FilterChip(
                selected = vsAI,
                onClick = { onVsAIChanged(true) },
                label = { Text("Computadora AI") },
                modifier = modifier
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // COMPUTER DIFFICULTY
        if (vsAI) {
            Text("Nivel del Robot:", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color.Gray, modifier = Modifier.fillMaxWidth())
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val levels = listOf("Fácil", "Medio", "Difícil")
                for (lvl in levels) {
                    ElevatedFilterChip(
                        selected = aiLevel == lvl,
                        onClick = { onLevelChanged(lvl) },
                        label = { Text(lvl) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // TEAM COLOR SELECTOR
            Text("Tu Color en combate:", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color.Gray, modifier = Modifier.fillMaxWidth())
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val modifier = Modifier.weight(1f)
                FilterChip(
                    selected = playerColor == ChessColor.WHITE,
                    onClick = { onColorChanged(ChessColor.WHITE) },
                    label = { Text("Blancas") },
                    modifier = modifier
                )
                FilterChip(
                    selected = playerColor == ChessColor.BLACK,
                    onClick = { onColorChanged(ChessColor.BLACK) },
                    label = { Text("Negras") },
                    modifier = modifier
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // CLOCK AND ROTATION SWTICHES
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Habilitar Clocks de Combate", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text("Límite de 5 minutos por bando", fontSize = 11.sp, color = Color.Gray)
                }
                Switch(checked = clocksEnabled, onCheckedChange = onClocksToggled)
            }

            if (!vsAI) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Giro de Cámara Local", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text("El tablero gira 180° cada turno", fontSize = 11.sp, color = Color.Gray)
                    }
                    Switch(checked = dynamicRotation, onCheckedChange = onDynamicRotationChanged)
                }
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        Button(
            onClick = onDismiss,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4F46E5)) // Indigo 600
        ) {
            Text("Listo, ¡A Jugar!", color = Color.White, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun HelpTutorialDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                "¿Cómo Jugar?",
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(6.dp)
            ) {
                Text(
                    "¡Bienvenido al mundo del Ajedrez 3D Cartoon!",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    "♟️ En esta divertida aventura, adorables compañeros de dibujos animados mueven las piezas por ti con divertidas animaciones sobre la mesa."
                )
                Text(
                    "🔄 Puedes deslizar tus dedos por la pantalla libremente para rotar el ángulo o inclinar el tablero en 3D."
                )
                Text(
                    "🔍 Realiza el gesto de pellizco en la pantalla para hacer zoom y mirar la jugada a detalle."
                )
                Text(
                    "💥 Al capturar una pieza enemiga presenciarás un divertido efecto especial de golpe de cómic."
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Cerrar Manual", fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
fun GameEndOverlay(
    statusTitle: String,
    statusColor: Color,
    statusDescription: String,
    buttonText: String,
    onRestart: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.72f)),
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier
                .padding(24.dp)
                .fillMaxWidth(0.9f),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Tropy visual symbol
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .background(Color(0xFFFFF9C4), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Star,
                        contentDescription = "Trofeo",
                        tint = statusColor,
                        modifier = Modifier.size(44.dp)
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = statusTitle,
                    fontWeight = FontWeight.Black,
                    fontSize = 26.sp,
                    color = Color(0xFF1E293B) // Slate 800
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = statusDescription,
                    textAlign = TextAlign.Center,
                    fontSize = 14.sp,
                    color = Color.DarkGray
                )

                Spacer(modifier = Modifier.height(20.dp))

                Button(
                    onClick = onRestart,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE11D48)) // Rose 600
                ) {
                    Text(buttonText, fontWeight = FontWeight.Bold, color = Color.White)
                }
            }
        }
    }
}
