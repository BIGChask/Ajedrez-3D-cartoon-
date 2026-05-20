package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.model.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID

// Representation of details for comic balloon popups
data class ComicPopup(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val col: Float,
    val row: Float,
    val colorHex: Long,
    val durationMs: Long = 1000L
)

// Particle for decorative visual sparkles
data class SparkleParticle(
    val id: String = UUID.randomUUID().toString(),
    val col: Float,
    val row: Float,
    val speedX: Float,
    val speedY: Float,
    val speedZ: Float,
    val colorHex: Long,
    val scale: Float,
    val rotation: Float,
    val life: Float // 1.0 down to 0.0
)

// Active animation state
data class MoveAnimationState(
    val from: Position,
    val to: Position,
    val piece: ChessPiece,
    val capturedPiece: ChessPiece?,
    val isRookCastle: Pair<Position, Position>? = null, // Castle rook move if any
    val progress: Float = 0f, // 0 to 1
    val isImpactTriggered: Boolean = false
)

class ChessViewModel : ViewModel() {

    // Gameplay Board and Turn representation
    private val _boardState = MutableStateFlow<Map<Position, ChessPiece>>(emptyMap())
    val boardState: StateFlow<Map<Position, ChessPiece>> = _boardState.asStateFlow()

    private val _currentTurn = MutableStateFlow(ChessColor.WHITE)
    val currentTurn: StateFlow<ChessColor> = _currentTurn.asStateFlow()

    // Configuration states
    private val _selectedPosition = MutableStateFlow<Position?>(null)
    val selectedPosition: StateFlow<Position?> = _selectedPosition.asStateFlow()

    private val _highlightedPositions = MutableStateFlow<List<Position>>(emptyList())
    val highlightedPositions: StateFlow<List<Position>> = _highlightedPositions.asStateFlow()

    private val _lastMove = MutableStateFlow<Pair<Position, Position>?>(null)
    val lastMove: StateFlow<Pair<Position, Position>?> = _lastMove.asStateFlow()

    // Captured lists
    private val _capturedLightPieces = MutableStateFlow<List<ChessPiece>>(emptyList())
    val capturedLightPieces: StateFlow<List<ChessPiece>> = _capturedLightPieces.asStateFlow()

    private val _capturedDarkPieces = MutableStateFlow<List<ChessPiece>>(emptyList())
    val capturedDarkPieces: StateFlow<List<ChessPiece>> = _capturedDarkPieces.asStateFlow()

    // Game stats overview
    private val _winner = MutableStateFlow<ChessColor?>(null)
    val winner: StateFlow<ChessColor?> = _winner.asStateFlow()

    private val _isCheck = MutableStateFlow(false)
    val isCheck: StateFlow<Boolean> = _isCheck.asStateFlow()

    private val _isCheckmate = MutableStateFlow(false)
    val isCheckmate: StateFlow<Boolean> = _isCheckmate.asStateFlow()

    private val _isStalemate = MutableStateFlow(false)
    val isStalemate: StateFlow<Boolean> = _isStalemate.asStateFlow()

    // Visual animations and effects state
    private val _activeAnimation = MutableStateFlow<MoveAnimationState?>(null)
    val activeAnimation: StateFlow<MoveAnimationState?> = _activeAnimation.asStateFlow()

    private val _comicPopups = MutableStateFlow<List<ComicPopup>>(emptyList())
    val comicPopups: StateFlow<List<ComicPopup>> = _comicPopups.asStateFlow()

    private val _sparkles = MutableStateFlow<List<SparkleParticle>>(emptyList())
    val sparkles: StateFlow<List<SparkleParticle>> = _sparkles.asStateFlow()

    // Game modes
    private val _vsAI = MutableStateFlow(true) // Play against Computer
    val vsAI: StateFlow<Boolean> = _vsAI.asStateFlow()

    private val _aiLevel = MutableStateFlow("Medio") // "Fácil", "Medio", "Difícil"
    val aiLevel: StateFlow<String> = _aiLevel.asStateFlow()

    private val _playerColor = MutableStateFlow(ChessColor.WHITE) // Player color in vs AI
    val playerColor: StateFlow<ChessColor> = _playerColor.asStateFlow()

    // Camera variables for custom drag manipulation
    private val _yawDegrees = MutableStateFlow(45f)
    val yawDegrees: StateFlow<Float> = _yawDegrees.asStateFlow()

    private val _pitchDegrees = MutableStateFlow(50f)
    val pitchDegrees: StateFlow<Float> = _pitchDegrees.asStateFlow()

    private val _boardZoom = MutableStateFlow(1f)
    val boardZoom: StateFlow<Float> = _boardZoom.asStateFlow()

    // Clocks
    private val _clocksEnabled = MutableStateFlow(true)
    val clocksEnabled: StateFlow<Boolean> = _clocksEnabled.asStateFlow()

    private val _whiteTimeMs = MutableStateFlow(300_000L) // 5 minutes
    val whiteTimeMs: StateFlow<Long> = _whiteTimeMs.asStateFlow()

    private val _blackTimeMs = MutableStateFlow(300_000L)
    val blackTimeMs: StateFlow<Long> = _blackTimeMs.asStateFlow()

    private var activeTimerJob: Job? = null
    private var activeSparkleJob: Job? = null

    init {
        startNewGame()
        startSparkleUpdateLoop()
        startGameClocksLoop()
    }

    fun startNewGame() {
        _boardState.value = ChessEngine.createInitialBoard()
        _currentTurn.value = ChessColor.WHITE
        _selectedPosition.value = null
        _highlightedPositions.value = emptyList()
        _lastMove.value = null
        _capturedLightPieces.value = emptyList()
        _capturedDarkPieces.value = emptyList()
        _winner.value = null
        _isCheck.value = false
        _isCheckmate.value = false
        _isStalemate.value = false
        _activeAnimation.value = null
        _comicPopups.value = emptyList()
        _whiteTimeMs.value = 300_000L
        _blackTimeMs.value = 300_000L

        // Auto move if player is Black and AI starts first
        if (_vsAI.value && _playerColor.value == ChessColor.BLACK) {
            triggerAIMove()
        }
    }

    fun setOpponentMode(playVsAI: Boolean) {
        _vsAI.value = playVsAI
        startNewGame()
    }

    fun setDifficultyLevel(level: String) {
        _aiLevel.value = level
    }

    fun selectPlayerColor(color: ChessColor) {
        _playerColor.value = color
        startNewGame()
    }

    fun toggleClocks(enabled: Boolean) {
        _clocksEnabled.value = enabled
    }

    fun updateCameraRotation(deltaYaw: Float, deltaPitch: Float) {
        _yawDegrees.value = (_yawDegrees.value + deltaYaw) % 360f
        _pitchDegrees.value = (_pitchDegrees.value + deltaPitch).coerceIn(20f, 85f)
    }

    fun updateZoom(factor: Float) {
        _boardZoom.value = (_boardZoom.value * factor).coerceIn(0.7f, 1.5f)
    }

    fun resetCamera() {
        _yawDegrees.value = if (_playerColor.value == ChessColor.BLACK && _vsAI.value) 225f else 45f
        _pitchDegrees.value = 50f
        _boardZoom.value = 1f
    }

    // Handles user grid cell tap selection
    fun handleTileSelected(pos: Position) {
        if (_activeAnimation.value != null || _winner.value != null) return // Block input during moves or mate

        // Is it AI's turn? Block player input
        val isAITurn = _vsAI.value && _currentTurn.value != _playerColor.value
        if (isAITurn) return

        val board = _boardState.value
        val piece = board[pos]

        if (_highlightedPositions.value.contains(pos)) {
            // Apply selected move!
            val from = _selectedPosition.value ?: return
            val legalMoves = _highlightedPositions.value
            if (legalMoves.contains(pos)) {
                executePlayerMove(from, pos)
            }
            _selectedPosition.value = null
            _highlightedPositions.value = emptyList()
        } else if (piece != null && piece.color == _currentTurn.value) {
            // Highlight moves for standard owned piece
            _selectedPosition.value = pos
            _highlightedPositions.value = ChessEngine.getLegalMoves(board, pos)
        } else {
            // Deselect/invalid tap
            _selectedPosition.value = null
            _highlightedPositions.value = emptyList()
        }
    }

    private fun executePlayerMove(from: Position, to: Position) {
        val board = _boardState.value
        val piece = board[from] ?: return
        val capturedPiece = board[to]

        // Check if movement is Castling so we can animate Rook sliding alongside King!
        var isRookCastle: Pair<Position, Position>? = null
        if (piece.type == ChessPieceType.KING && Math.abs(to.col - from.col) == 2) {
            val rank = from.row
            val rookFromCol = if (to.col == 6) 7 else 0
            val rookToCol = if (to.col == 6) 5 else 3
            isRookCastle = Pair(Position(rookFromCol, rank), Position(rookToCol, rank))
        }

        // Initialize cartoon animation glide flow
        val animState = MoveAnimationState(
            from = from,
            to = to,
            piece = piece,
            capturedPiece = capturedPiece,
            isRookCastle = isRookCastle,
            progress = 0f
        )

        _activeAnimation.value = animState

        // Remove pieces temporarily from actual board so they ONLY draw via animation
        val hiddenPieceBoard = board.toMutableMap()
        hiddenPieceBoard.remove(from)
        if (isRookCastle != null) {
            hiddenPieceBoard.remove(isRookCastle.first)
        }
        _boardState.value = hiddenPieceBoard

        // Run slide animation inside Coroutine
        viewModelScope.launch {
            val durationMs = 1500L
            val intervals = 40
            val delayMs = durationMs / intervals

            for (i in 1..intervals) {
                delay(delayMs)
                val newProgress = i.toFloat() / intervals
                val currentAnim = _activeAnimation.value ?: break

                // Trigger comic boom impact and flying stars near 70% progress (when characters reach destination!)
                var triggeredCount = currentAnim.isImpactTriggered
                if (newProgress >= 0.70f && !triggeredCount) {
                    triggeredCount = true
                    viewModelScope.launch { triggerVisualImpact(to, capturedPiece) }
                }

                _activeAnimation.value = currentAnim.copy(
                    progress = newProgress,
                    isImpactTriggered = triggeredCount
                )
            }

            // Animation sequence finished. Apply physical logical state updates!
            finalizeMove(from, to, piece, capturedPiece)
        }
    }

    private fun finalizeMove(from: Position, to: Position, piece: ChessPiece, capturedPiece: ChessPiece?) {
        val originalBoard = _boardState.value.toMutableMap()
        // Put pieces back properly with simulation to apply real physics, castle swaps, pawn promotion to Queens!
        // Re-inject original piece first since we simulates on final representation.
        originalBoard[from] = piece

        val nextBoard = ChessEngine.simulateMove(originalBoard, from, to)
        _boardState.value = nextBoard

        // If there was a captured piece, append to statistics lists
        if (capturedPiece != null) {
            if (capturedPiece.color == ChessColor.WHITE) {
                _capturedLightPieces.value = _capturedLightPieces.value + capturedPiece
            } else {
                _capturedDarkPieces.value = _capturedDarkPieces.value + capturedPiece
            }
        }

        _lastMove.value = Pair(from, to)
        _activeAnimation.value = null

        // Flip Turn Active Mode and Evaluate Check/Mates
        val nextTurnColor = if (_currentTurn.value == ChessColor.WHITE) ChessColor.BLACK else ChessColor.WHITE
        _currentTurn.value = nextTurnColor

        val inCheck = ChessEngine.isInCheck(nextBoard, nextTurnColor)
        val hasMoves = ChessEngine.hasLegalMoves(nextBoard, nextTurnColor)

        _isCheck.value = inCheck

        if (inCheck && !hasMoves) {
            // CHECKMATE!
            _isCheckmate.value = true
            _winner.value = _currentTurn.value // Active moving turn wins!
            triggerConfettiExplosion()
        } else if (!inCheck && !hasMoves) {
            // STALEMATE
            _isStalemate.value = true
        } else if (inCheck) {
            // Just regular check popup
            spawnComicPopup("¡JAQUE!", to.col.toFloat(), to.row.toFloat() - 0.7f, 0xFFFF3B30)
        }

        // If playing vs AI and it is AI turns now, invoke computerized thinking
        if (_winner.value == null && !_isStalemate.value) {
            if (_vsAI.value && nextTurnColor != _playerColor.value) {
                triggerAIMove()
            }
        }
    }

    private fun triggerAIMove() {
        viewModelScope.launch {
            delay(1200L) // Wait a brief cartoon pause to let board feel alive
            val move = ChessAI.getBestMove(_boardState.value, _currentTurn.value, _aiLevel.value)
            if (move != null) {
                // Execute using exact same cartoon transitions!
                executePlayerMove(move.first, move.second)
            }
        }
    }

    private fun triggerVisualImpact(dest: Position, capturedPiece: ChessPiece?) {
        val cx = dest.col.toFloat()
        val cy = dest.row.toFloat()

        if (capturedPiece != null) {
            // Standard action list
            val bubbleTexts = listOf("¡PUM!", "¡ZAP!", "¡KAPOW!", "¡POOM!", "¡BOOM!", "¡PLAS!")
            spawnComicPopup(bubbleTexts.random(), cx, cy - 0.3f, 0xFFFFCC00)

            // Spawn massive cloud particles flying outwards
            spawnExplosionParticles(cx, cy, colorSeed = 0xFFFF5722)
            spawnExplosionParticles(cx, cy, colorSeed = 0xFF4CAF50)
        } else {
            // Little tap puff when normal pieces slide in
            spawnExplosionParticles(cx, cy, colorSeed = 0xFFFFFFFF, count = 6)
        }
    }

    private fun spawnComicPopup(text: String, col: Float, row: Float, colorHex: Long) {
        val popup = ComicPopup(text = text, col = col, row = row, colorHex = colorHex)
        _comicPopups.value = _comicPopups.value + popup

        // Clear after 1 second
        viewModelScope.launch {
            delay(1000L)
            _comicPopups.value = _comicPopups.value.filter { it.id != popup.id }
        }
    }

    private fun spawnExplosionParticles(col: Float, row: Float, colorSeed: Long, count: Int = 12) {
        val newParticles = mutableListOf<SparkleParticle>()
        for (i in 0 until count) {
            val angle = Math.random() * 2 * Math.PI
            val speed = 0.05f + (Math.random() * 0.08f).toFloat()
            val dx = (Math.cos(angle) * speed).toFloat()
            val dy = (Math.sin(angle) * speed).toFloat()
            val dz = 0.05f + (Math.random() * 0.1f).toFloat()

            newParticles.add(
                SparkleParticle(
                    col = col,
                    row = row,
                    speedX = dx,
                    speedY = dy,
                    speedZ = dz,
                    colorHex = colorSeed,
                    scale = 0.6f + (Math.random() * 0.8f).toFloat(),
                    rotation = (Math.random() * 360).toFloat(),
                    life = 1f
                )
            )
        }
        _sparkles.value = _sparkles.value + newParticles
    }

    private fun triggerConfettiExplosion() {
        // Confetti falling from the top skies
        val confettiColors = listOf(0xFFFFEB3B, 0xFFE91E63, 0xFF2196F3, 0xFF4CAF50, 0xFFFF9800)
        val list = mutableListOf<SparkleParticle>()
        for (i in 0..60) {
            list.add(
                SparkleParticle(
                    col = (Math.random() * 8).toFloat(),
                    row = (Math.random() * 8).toFloat(),
                    speedX = (-0.02f + Math.random() * 0.04f).toFloat(),
                    speedY = (-0.02f + Math.random() * 0.04f).toFloat(),
                    speedZ = -0.05f - (Math.random() * 0.10f).toFloat(), // Fall down from skies
                    colorHex = confettiColors.random(),
                    scale = 0.5f + (Math.random() * 0.8f).toFloat(),
                    rotation = (Math.random() * 360).toFloat(),
                    life = 1.0f
                )
            )
        }
        _sparkles.value = _sparkles.value + list
    }

    private fun startSparkleUpdateLoop() {
        activeSparkleJob?.cancel()
        activeSparkleJob = viewModelScope.launch {
            while (true) {
                delay(30L)
                val current = _sparkles.value
                if (current.isNotEmpty()) {
                    _sparkles.value = current.map { s ->
                        s.copy(
                            col = s.col + s.speedX,
                            row = s.row + s.speedY,
                            speedZ = s.speedZ - 0.015f, // Gravity acceleration!
                            scale = s.scale,
                            rotation = s.rotation + 5f,
                            life = s.life - 0.04f // Fades down
                        )
                    }.filter { it.life > 0f && it.col in -2f..10f && it.row in -2f..10f }
                }
            }
        }
    }

    private fun startGameClocksLoop() {
        activeTimerJob?.cancel()
        activeTimerJob = viewModelScope.launch {
            while (true) {
                delay(1000L)
                if (_clocksEnabled.value && _winner.value == null && !_isStalemate.value && _activeAnimation.value == null) {
                    if (_currentTurn.value == ChessColor.WHITE) {
                        _whiteTimeMs.value = (_whiteTimeMs.value - 1000L).coerceAtLeast(0L)
                        if (_whiteTimeMs.value == 0L) {
                            _winner.value = ChessColor.BLACK
                            _isCheckmate.value = true // Force end on time out
                        }
                    } else {
                        _blackTimeMs.value = (_blackTimeMs.value - 1000L).coerceAtLeast(0L)
                        if (_blackTimeMs.value == 0L) {
                            _winner.value = ChessColor.WHITE
                            _isCheckmate.value = true
                        }
                    }
                }
            }
        }
    }

    override fun onCleared() {
        activeTimerJob?.cancel()
        activeSparkleJob?.cancel()
        super.onCleared()
    }
}
