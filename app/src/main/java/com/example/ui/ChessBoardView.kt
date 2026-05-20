package com.example.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import com.example.model.*
import java.util.UUID
import kotlin.math.*

// Items to render in the custom Painter's Algorithm 3D stack
sealed class RenderItem(val depth: Float) : Comparable<RenderItem> {
    override fun compareTo(other: RenderItem): Int {
        return this.depth.compareTo(other.depth)
    }

    class TileItem(
        depth: Float,
        val pos: Position,
        val isLight: Boolean,
        val isSelected: Boolean,
        val isHighlighted: Boolean,
        val isLastMove: Boolean,
        val isChecked: Boolean
    ) : RenderItem(depth)

    class PieceItem(
        depth: Float,
        val col: Float,
        val row: Float,
        val height: Float,
        val piece: ChessPiece,
        val scale: Float = 1.0f,
        val rotation: Float = 0f,
        val isSelected: Boolean = false
    ) : RenderItem(depth)

    class CharacterItem(
        depth: Float,
        val col: Float,
        val row: Float,
        val height: Float,
        val color: ChessColor,
        val type: ChessPieceType,
        val state: String = "Idle", // "Idle", "Running", "Dancing"
        val animationProgress: Float = 0f
    ) : RenderItem(depth)

    class ParticleItem(
        depth: Float,
        val col: Float,
        val row: Float,
        val height: Float,
        val particle: SparkleParticle
    ) : RenderItem(depth)

    class ComicItem(
        depth: Float,
        val col: Float,
        val row: Float,
        val popup: ComicPopup
    ) : RenderItem(depth)
}

@Composable
fun ChessBoard3D(
    viewModel: ChessViewModel,
    modifier: Modifier = Modifier
) {
    val boardState by viewModel.boardState.collectAsState()
    val highlightedPositions by viewModel.highlightedPositions.collectAsState()
    val selectedPosition by viewModel.selectedPosition.collectAsState()
    val lastMove by viewModel.lastMove.collectAsState()
    val isCheck by viewModel.isCheck.collectAsState()
    val winner by viewModel.winner.collectAsState()

    val yawDegrees by viewModel.yawDegrees.collectAsState()
    val pitchDegrees by viewModel.pitchDegrees.collectAsState()
    val boardZoom by viewModel.boardZoom.collectAsState()

    val activeAnim by viewModel.activeAnimation.collectAsState()
    val sparkles by viewModel.sparkles.collectAsState()
    val comicPopups by viewModel.comicPopups.collectAsState()

    var canvasSize by remember { mutableStateOf(Size.Zero) }

    // Live continuous breathing timer for cartoon bobs
    var idleTime by remember { mutableStateOf(0f) }
    if (!ChessAnimationConfig.isTesting) {
        LaunchedEffect(Unit) {
            while (true) {
                withFrameMillis { ms ->
                    idleTime = (ms % 100000) / 1000f
                }
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                // Interactive Drag rotation/tilt
                detectDragGestures(
                    onDrag = { change, dragAmount ->
                        change.consume()
                        // Sensitivity variables
                        val yawDelta = dragAmount.x * 0.4f
                        val pitchDelta = -dragAmount.y * 0.3f
                        viewModel.updateCameraRotation(yawDelta, pitchDelta)
                    }
                )
            }
            .pointerInput(Unit) {
                // Interactive pinch zoom
                detectTransformGestures { _, _, zoom, _ ->
                    if (zoom != 1f) {
                        viewModel.updateZoom(zoom)
                    }
                }
            }
            .pointerInput(boardState, highlightedPositions, yawDegrees, pitchDegrees, boardZoom) {
                // Touch selection projection using highly responsive Tap gestures
                detectTapGestures(
                    onTap = { offset ->
                        val cx = canvasSize.width / 2f
                        val cy = canvasSize.height / 2f

                        // Find closest projected center of the 64 board tiles or piece bodies to prevent selection bugs
                        var closestTile: Position? = null
                        var minDistance = Float.MAX_VALUE

                        // Basic dynamic screen scale (matching baseScale visually)
                        val scale = min(canvasSize.width, canvasSize.height) * 0.081f * boardZoom

                        val radYaw = Math.toRadians(yawDegrees.toDouble())
                        val radPitch = Math.toRadians(pitchDegrees.toDouble())
                        val cosY = cos(radYaw).toFloat()
                        val sinY = sin(radYaw).toFloat()
                        val cosP = cos(radPitch).toFloat()
                        val sinP = sin(radPitch).toFloat()

                        for (col in 0..7) {
                            for (row in 0..7) {
                                val pos = Position(col, row)
                                val c = col - 3.5f
                                val r = row - 3.5f

                                val rx = c * cosY - r * sinY
                                val ry = c * sinY + r * cosY

                                // Distance to the flat tile center
                                val sxFlat = cx + rx * scale
                                val syFlat = cy + (ry * cosP) * scale
                                val dxFlat = offset.x - sxFlat
                                val dyFlat = offset.y - syFlat
                                val distFlat = sqrt(dxFlat * dxFlat + dyFlat * dyFlat)

                                var dist = distFlat

                                // If there is a piece on this tile, the user might have tapped the standing cartoon piece body
                                // We check distance to the approximate center of the piece (h = 0.55f) to eliminate 3D parallax selection bugs
                                if (boardState.containsKey(pos)) {
                                    val sxPiece = sxFlat
                                    val syPiece = cy + (ry * cosP - 0.55f * sinP) * scale
                                    val dxPiece = offset.x - sxPiece
                                    val dyPiece = offset.y - syPiece
                                    val distPiece = sqrt(dxPiece * dxPiece + dyPiece * dyPiece)

                                    if (distPiece < dist) {
                                        dist = distPiece
                                    }
                                }

                                if (dist < minDistance) {
                                    minDistance = dist
                                    closestTile = pos
                                }
                            }
                        }

                        // Select if inside a reasonable bound of a tile
                        // We scale the hit threshold dynamically to match the tile size (0.95x tile width), ensuring highly reliable selection on any screen size or split-window format
                        if (closestTile != null && minDistance < scale * 0.95f) {
                            viewModel.handleTileSelected(closestTile)
                        }
                    }
                )
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            canvasSize = size
            val cx = size.width / 2f
            val cy = size.height / 2f

            // Scale calculations (makes board fit visually adaptively)
            val baseScale = min(size.width, size.height) * 0.081f * boardZoom

            val radYaw = Math.toRadians(yawDegrees.toDouble())
            val radPitch = Math.toRadians(pitchDegrees.toDouble())
            val cosY = cos(radYaw).toFloat()
            val sinY = sin(radYaw).toFloat()
            val cosP = cos(radPitch).toFloat()
            val sinP = sin(radPitch).toFloat()

            // Helper to project 3D point (col, row, height) onto 2D screen coordinate
            fun project(c: Float, r: Float, h: Float): Offset {
                // Offset around center (0,0)
                val cNorm = c - 3.5f
                val rNorm = r - 3.5f

                val rx = cNorm * cosY - rNorm * sinY
                val ry = cNorm * sinY + rNorm * cosY

                val sx = cx + rx * baseScale
                val sy = cy + (ry * cosP - h * sinP) * baseScale
                return Offset(sx, sy)
            }

            // Depth calculator for back-to-front sorting (Painter's Algorithm)
            fun getDepth(c: Float, r: Float, h: Float): Float {
                val cNorm = c - 3.5f
                val rNorm = r - 3.5f
                val rx = cNorm * cosY - rNorm * sinY
                val ry = cNorm * sinY + rNorm * cosY
                return (ry * sinP + h * cosP)
            }

            // 1. DRAW BOARD SLAB VOLUMETRIC BOTTOM/WALLS (Provides delicious 3D thickness!)
            drawBoard3DThicknessSlab(cx, cy, baseScale, cosY, sinY, cosP, sinP)

            // Let's assemble all render items for sorting
            val renderStack = mutableListOf<RenderItem>()

            // Add Tiles
            for (col in 0..7) {
                for (row in 0..7) {
                    val pos = Position(col, row)
                    val isLight = (col + row) % 2 == 0
                    val isSelected = selectedPosition == pos
                    val isHighlighted = highlightedPositions.contains(pos)
                    val isLMove = lastMove?.first == pos || lastMove?.second == pos
                    // Is Checked King?
                    val kingInCheck = isCheck && boardState[pos]?.let { it.type == ChessPieceType.KING && it.color == viewModel.currentTurn.value } == true

                    val depth = getDepth(col.toFloat(), row.toFloat(), 0f) - 0.2f // Tiles draw slightly behind pieces
                    renderStack.add(
                        RenderItem.TileItem(
                            depth = depth,
                            pos = pos,
                            isLight = isLight,
                            isSelected = isSelected,
                            isHighlighted = isHighlighted,
                            isLastMove = isLMove,
                            isChecked = kingInCheck
                        )
                    )
                }
            }

            // Gather standard standing pieces on the board
            for (entry in boardState) {
                val pos = entry.key
                val piece = entry.value

                // If this is currently being animated, it is handled separately!
                var isBeingAnimated = false
                val anim = activeAnim
                if (anim != null) {
                    if (anim.from == pos || (anim.isRookCastle != null && anim.isRookCastle.first == pos)) {
                        isBeingAnimated = true
                    }
                }

                if (!isBeingAnimated) {
                    val floatCol = pos.col.toFloat()
                    val floatRow = pos.row.toFloat()

                    // Idle bobbing!
                    val idleOffset = sin(idleTime * 4.5f + (pos.col * 2.3f) + pos.row) * 0.05f
                    val idleHeight = (idleOffset).coerceAtLeast(0f)

                    val depth = getDepth(floatCol, floatRow, idleHeight)
                    val itemSelected = selectedPosition == pos

                    renderStack.add(
                        RenderItem.PieceItem(
                            depth = depth,
                            col = floatCol,
                            row = floatRow,
                            height = idleHeight,
                            piece = piece,
                            isSelected = itemSelected
                        )
                    )

                    // Add corresponding cute mini doll!
                    renderStack.add(
                        RenderItem.CharacterItem(
                            depth = depth + 0.05f, // Stand slightly in front of piece
                            col = floatCol + 0.22f, // Stand slightly to the right side
                            row = floatRow + 0.22f, // and slightly forward
                            height = idleHeight,
                            color = piece.color,
                            type = piece.type,
                            state = "Idle"
                        )
                    )
                }
            }

            // Gather elements currently animating (sliding / captured flying)
            val anim = activeAnim
            if (anim != null) {
                val p = anim.progress

                // 2. Main sliding piece + character
                // Moving progress split:
                // From 0.0 to 0.7: Physical sliding
                val inTravel = p <= 0.7f
                val slideP = if (inTravel) p / 0.7f else 1.0f

                val currCol = anim.from.col + (anim.to.col - anim.from.col) * slideP
                val currRow = anim.from.row + (anim.to.row - anim.from.row) * slideP

                // Vertical bunny hopping
                val hop = sin(slideP * Math.PI).toFloat() * 0.35f
                // Slanted tilt in walk direction
                val dx = (anim.to.col - anim.from.col).toFloat()
                val dy = (anim.to.row - anim.from.row).toFloat()
                val moveAngle = atan2(dy, dx) * 180f / Math.PI.toFloat()

                val pieceDepth = getDepth(currCol, currRow, hop)
                renderStack.add(
                    RenderItem.PieceItem(
                        depth = pieceDepth,
                        col = currCol,
                        row = currRow,
                        height = hop,
                        piece = anim.piece,
                        rotation = if (inTravel) 8f * sin(slideP * 12f) else 0f
                    )
                )

                // The Helper Doll doing the physical haul!
                val runningGaitHeight = if (inTravel) abs(sin(slideP * Math.PI * 10f)).toFloat() * 0.12f else 0f
                val characterState = if (inTravel) "Running" else "Dancing"

                // Put character slightly behind/next to board piece depending on path
                val charCol = currCol + (if (inTravel) -0.15f * (dx / max(1f, abs(dx))) else 0.22f)
                val charRow = currRow + (if (inTravel) -0.15f * (dy / max(1f, abs(dy))) else 0.22f)

                renderStack.add(
                    RenderItem.CharacterItem(
                        depth = pieceDepth + 0.08f,
                        col = charCol,
                        row = charRow,
                        height = (if (inTravel) runningGaitHeight else sin(idleTime * 15f) * 0.15f + 0.05f).coerceAtLeast(0f),
                        color = anim.piece.color,
                        type = anim.piece.type,
                        state = characterState,
                        animationProgress = p
                    )
                )

                // 2a. Castle Rook animate
                val rCastle = anim.isRookCastle
                if (rCastle != null) {
                    val rFrom = rCastle.first
                    val rTo = rCastle.second
                    val rCurrCol = rFrom.col + (rTo.col - rFrom.col) * slideP
                    val rCurrRow = rFrom.row + (rTo.row - rFrom.row) * slideP
                    val rHop = sin(slideP * Math.PI).toFloat() * 0.25f

                    val boardC = boardState[rFrom] // Just safety fallback
                    val rPiece = boardC ?: ChessPiece(UUID.randomUUID().toString(), ChessPieceType.ROOK, anim.piece.color)

                    val rDepth = getDepth(rCurrCol, rCurrRow, rHop)
                    renderStack.add(
                        RenderItem.PieceItem(depth = rDepth, col = rCurrCol, row = rCurrRow, height = rHop, piece = rPiece)
                    )
                    renderStack.add(
                        RenderItem.CharacterItem(
                            depth = rDepth + 0.05f,
                            col = rCurrCol + 0.22f,
                            row = rCurrRow + 0.22f,
                            height = rHop + runningGaitHeight,
                            color = anim.piece.color,
                            type = ChessPieceType.ROOK,
                            state = characterState,
                            animationProgress = p
                        )
                    )
                }

                // 3. Captured piece flying away starting at 70% progress
                val capturedP = anim.capturedPiece
                if (capturedP != null && p > 0.70f) {
                    val capProgress = (p - 0.70f) / 0.30f // Normalizes to 0f -> 1f
                    val kickX = anim.to.col.toFloat() + sin(capProgress * Math.PI).toFloat() * 1.5f * (if (anim.piece.color == ChessColor.WHITE) 1f else -1f)
                    val kickY = anim.to.row.toFloat() + capProgress * 2.5f
                    val kickZ = sin(capProgress * Math.PI).toFloat() * 2.2f - capProgress * 1.8f // Parabolic vertical arc

                    val capDepth = getDepth(kickX, kickY, kickZ)
                    renderStack.add(
                        RenderItem.PieceItem(
                            depth = capDepth,
                            col = kickX,
                            row = kickY,
                            height = kickZ,
                            piece = capturedP,
                            scale = (1f - capProgress * 0.8f).coerceIn(0.1f, 1f),
                            rotation = capProgress * 720f // Mega kartoon spin!
                        )
                    )

                    // Captured piece's doll also flies spinning
                    renderStack.add(
                        RenderItem.CharacterItem(
                            depth = capDepth + 0.03f,
                            col = kickX + 0.2f,
                            row = kickY + 0.2f,
                            height = kickZ,
                            color = capturedP.color,
                            type = capturedP.type,
                            state = "Kicked",
                            animationProgress = capProgress
                        )
                    )
                }
            }

            // Gather decorative particles!
            for (s in sparkles) {
                val depth = getDepth(s.col, s.row, s.speedZ) // Simple height mapping
                renderStack.add(RenderItem.ParticleItem(depth, s.col, s.row, s.speedZ, s))
            }

            // Gather Comic Baloon Popups
            for (popup in comicPopups) {
                val depth = getDepth(popup.col, popup.row, 1.2f) + 1.0f // Ensure drawn on absolute front!
                renderStack.add(RenderItem.ComicItem(depth, popup.col, popup.row, popup))
            }

            // 4. DRAW STACK ORDERED BACK TO FRONT! (Painter's algorithm!)
            renderStack.sort()
            for (item in renderStack) {
                when (item) {
                    is RenderItem.TileItem -> {
                        drawTile3D(item, ::project)
                    }
                    is RenderItem.PieceItem -> {
                        // Soft round shadow first
                        drawShadow3D(item.col, item.row, item.height, item.scale, ::project)
                        // Then actual stylized piece
                        drawPiece3D(item.col, item.row, item.height, item.piece, item.scale, item.rotation, item.isSelected, ::project)
                    }
                    is RenderItem.CharacterItem -> {
                        // Soft character shadow
                        drawShadow3D(item.col, item.row, item.height, scale = 0.5f, ::project)
                        // Customize cartoon assist doll
                        drawCartoonDoll3D(item, ::project, idleTime)
                    }
                    is RenderItem.ParticleItem -> {
                        drawParticle3D(item.particle, ::project)
                    }
                    is RenderItem.ComicItem -> {
                        drawComicPopupBubble(item.popup, ::project)
                    }
                }
            }
        }
    }
}

// Draw the beveled, solid wooden frame thickness of board (Slab side walls)
private fun DrawScope.drawBoard3DThicknessSlab(
    cx: Float,
    cy: Float,
    scale: Float,
    cosY: Float,
    sinY: Float,
    cosP: Float,
    sinP: Float
) {
    // 3D box thickness depth (height = 0.35 in grid units)
    val hVal = 0.35f

    // Project board corners (which bounds the A-H / 1-8 coordinates)
    // Corners are at index -4.5f to 4.5f
    val bSize = 4.5f

    fun projCorner(cxOffset: Float, cyOffset: Float, h: Float): Offset {
        val rx = cxOffset * cosY - cyOffset * sinY
        val ry = cxOffset * sinY + cyOffset * cosY
        return Offset(cx + rx * scale, cy + (ry * cosP - h * sinP) * scale)
    }

    val tlTop = projCorner(-bSize, -bSize, 0f)
    val trTop = projCorner(bSize, -bSize, 0f)
    val brTop = projCorner(bSize, bSize, 0f)
    val blTop = projCorner(-bSize, bSize, 0f)

    val tlBot = projCorner(-bSize, -bSize, -hVal)
    val trBot = projCorner(bSize, -bSize, -hVal)
    val brBot = projCorner(bSize, bSize, -hVal)
    val blBot = projCorner(-bSize, bSize, -hVal)

    // Wood slab colors
    val woodCoverColor = Color(0xFF1E1B4B) // Deep Indigo 900
    val woodSideLeft = Color(0xFF110E3E)   // Darker shade
    val woodSideRight = Color(0xFF0F0B3A)  // Deepest shadow

    // Select which side walls are visible depending on the yaw angle to draw them!
    // For general 3D looks, drawing bottom-left and bottom-right thickness walls covers most default angles
    val leftWallPath = Path().apply {
        moveTo(blTop.x, blTop.y)
        lineTo(brTop.x, brTop.y)
        lineTo(brBot.x, brBot.y)
        lineTo(blBot.x, blBot.y)
        close()
    }
    drawPath(leftWallPath, color = woodSideLeft)

    val rightWallPath = Path().apply {
        moveTo(blTop.x, blTop.y)
        lineTo(tlTop.x, tlTop.y)
        lineTo(tlBot.x, tlBot.y)
        lineTo(blBot.x, blBot.y)
        close()
    }
    drawPath(rightWallPath, color = woodSideRight)

    // Beveled frame top border around board
    val topBorderPath = Path().apply {
        moveTo(tlTop.x, tlTop.y)
        lineTo(trTop.x, trTop.y)
        lineTo(brTop.x, brTop.y)
        lineTo(blTop.x, blTop.y)
        close()
    }
    drawPath(topBorderPath, color = woodCoverColor)

    // Add wooden border decorative line frame
    drawPath(topBorderPath, color = Color(0xFF818CF8), style = Stroke(width = 4f))
}

// Render dynamic 3D isometric flat tile box
private fun DrawScope.drawTile3D(
    item: RenderItem.TileItem,
    project: (Float, Float, Float) -> Offset
) {
    val col = item.pos.col.toFloat()
    val row = item.pos.row.toFloat()

    val pTL = project(col - 0.5f, row - 0.5f, 0f)
    val pTR = project(col + 0.5f, row - 0.5f, 0f)
    val pBR = project(col + 0.5f, row + 0.5f, 0f)
    val pBL = project(col - 0.5f, row + 0.5f, 0f)

    val path = Path().apply {
        moveTo(pTL.x, pTL.y)
        lineTo(pTR.x, pTR.y)
        lineTo(pBR.x, pBR.y)
        lineTo(pBL.x, pBL.y)
        close()
    }

    // Material 3 / Kids Cartoon style colors
    val baseColor = when {
        item.isLight -> Color(0xFFEEF2FF)  // Soft light periwinkle indigo
        else -> Color(0xFFC7D2FE)          // Medium smooth indigo periwinkle
    }

    drawPath(path, color = baseColor)

    // Overlay highlighted states
    if (item.isLastMove) {
        // Soft yellow highlighting for historical guidance
        drawPath(path, color = Color(0xFFFFEB3B).copy(alpha = 0.28f))
    }
    if (item.isSelected) {
        // Playful vibrant yellow select indicator to match active Selection Highlight
        drawPath(path, color = Color(0xFFFACC15).copy(alpha = 0.55f))
        drawPath(path, color = Color(0xFFFACC15), style = Stroke(width = 4f))
    }
    if (item.isHighlighted) {
        // Legal move indicator circle inside tile
        val center = project(col, row, 0f)
        val testRadius = baseScaleCenter(pTL, pTR, pBR, pBL) * 0.3f
        drawCircle(
            color = Color(0xFF00C853).copy(alpha = 0.45f),
            radius = testRadius,
            center = center
        )
        // Accent ring
        drawCircle(
            color = Color(0xFF00C853),
            radius = testRadius * 1.1f,
            center = center,
            style = Stroke(width = 3.5f)
        )
    }
    if (item.isChecked) {
        // Threat warning Red glowing pulsing
        drawPath(path, color = Color(0xFFFF1744).copy(alpha = 0.40f))
        drawPath(path, color = Color(0xFFFF1744), style = Stroke(width = 6f))
    }

    // Gentle tile bevel border inside
    drawPath(path, color = Color(0x22000000), style = Stroke(width = 1.5f))
}

private fun baseScaleCenter(p1: Offset, p2: Offset, p3: Offset, p4: Offset): Float {
    return sqrt((p1.x - p3.x) * (p1.x - p3.x) + (p1.y - p3.y) * (p1.y - p3.y)) / 2f
}

// Real-time projected soft shadow onto chessboard
private fun DrawScope.drawShadow3D(
    col: Float,
    row: Float,
    height: Float,
    scale: Float,
    project: (Float, Float, Float) -> Offset
) {
    val center = project(col, row, 0f) // Shadow is always on the floor (height 0)
    val radiusX = 22f * (1f - height * 0.15f).coerceAtLeast(0.3f) * scale
    val radiusY = 9f * (1f - height * 0.15f).coerceAtLeast(0.3f) * scale

    // Draw opaque shadow
    drawOval(
        color = Color(0x3B1F0A05), // Warm deep shadow
        topLeft = Offset(center.x - radiusX, center.y - radiusY),
        size = Size(radiusX * 2, radiusY * 2)
    )
}

// Core drawing method for customized stylized chess pieces
private fun DrawScope.drawPiece3D(
    col: Float,
    row: Float,
    height: Float,
    piece: ChessPiece,
    scaleFactor: Float,
    rotation: Float,
    isSelected: Boolean,
    project: (Float, Float, Float) -> Offset
) {
    val baseCenter = project(col, row, height)
    val sz = 40f * scaleFactor

    val pieceColor = if (piece.color == ChessColor.WHITE) {
        val glow = if (isSelected) Color(0xFFE0F2FE) else Color(0xFFBAE6FD)
        Brush.radialGradient(listOf(Color.White, glow, Color(0xFF0284C7)), center = baseCenter - Offset(sz * 0.2f, sz * 0.3f))
    } else {
        val glow = if (isSelected) Color(0xFFFFE4E6) else Color(0xFFFECDD3)
        Brush.radialGradient(listOf(Color.White, glow, Color(0xFFE11D48)), center = baseCenter - Offset(sz * 0.2f, sz * 0.3f))
    }

    val outlineColor = if (piece.color == ChessColor.WHITE) Color(0xFF075985) else Color(0xFF9F1239)

    // Drawing volumetric toy chess columns
    when (piece.type) {
        ChessPieceType.PAWN -> {
            // Draw Pedestal
            drawOval(brush = pieceColor, topLeft = baseCenter + Offset(-sz * 0.45f, -sz * 0.2f), size = Size(sz * 0.9f, sz * 0.38f))
            drawOval(color = outlineColor, topLeft = baseCenter + Offset(-sz * 0.45f, -sz * 0.2f), size = Size(sz * 0.9f, sz * 0.38f), style = Stroke(width = 3f))

            // Body stem
            val stemPath = Path().apply {
                val tL = baseCenter + Offset(-sz * 0.26f, -sz * 0.8f)
                val tR = baseCenter + Offset(sz * 0.26f, -sz * 0.8f)
                val bR = baseCenter + Offset(sz * 0.38f, -sz * 0.05f)
                val bL = baseCenter + Offset(-sz * 0.38f, -sz * 0.05f)
                moveTo(tL.x, tL.y)
                lineTo(tR.x, tR.y)
                lineTo(bR.x, bR.y)
                lineTo(bL.x, bL.y)
                close()
            }
            drawPath(stemPath, brush = pieceColor)
            drawPath(stemPath, color = outlineColor, style = Stroke(width = 3f))

            // Sphere head
            drawCircle(brush = pieceColor, radius = sz * 0.26f, center = baseCenter + Offset(0f, -sz * 0.95f))
            drawCircle(color = outlineColor, radius = sz * 0.26f, center = baseCenter + Offset(0f, -sz * 0.95f), style = Stroke(width = 3f))
        }

        ChessPieceType.ROOK -> {
            // Draw thick base
            drawOval(brush = pieceColor, topLeft = baseCenter + Offset(-sz * 0.5f, -sz * 0.2f), size = Size(sz * 1.0f, sz * 0.4f))
            drawOval(color = outlineColor, topLeft = baseCenter + Offset(-sz * 0.5f, -sz * 0.2f), size = Size(sz * 1.0f, sz * 0.4f), style = Stroke(width = 3f))

            // Strong castle base columns
            val towerPath = Path().apply {
                val tL = baseCenter + Offset(-sz * 0.32f, -sz * 0.9f)
                val tR = baseCenter + Offset(sz * 0.32f, -sz * 0.9f)
                val bR = baseCenter + Offset(sz * 0.42f, -sz * 0.05f)
                val bL = baseCenter + Offset(-sz * 0.42f, -sz * 0.05f)
                moveTo(tL.x, tL.y)
                lineTo(tR.x, tR.y)
                lineTo(bR.x, bR.y)
                lineTo(bL.x, bL.y)
                close()
            }
            drawPath(towerPath, brush = pieceColor)
            drawPath(towerPath, color = outlineColor, style = Stroke(width = 3f))

            // Castle Fort Head Crown
            val crownPath = Path().apply {
                val baseLeft = baseCenter + Offset(-sz * 0.38f, -sz * 0.9f)
                val bR = baseCenter + Offset(sz * 0.38f, -sz * 0.9f)
                val tR = baseCenter + Offset(sz * 0.38f, -sz * 1.25f)
                val tL = baseCenter + Offset(-sz * 0.38f, -sz * 1.25f)

                moveTo(baseLeft.x, baseLeft.y)
                lineTo(bR.x, bR.y)
                lineTo(tR.x, tR.y)
                // Fort battlements
                lineTo(baseCenter.x + sz * 0.22f, baseCenter.y - sz * 1.25f)
                lineTo(baseCenter.x + sz * 0.22f, baseCenter.y - sz * 1.08f)
                lineTo(baseCenter.x + sz * 0.08f, baseCenter.y - sz * 1.08f)
                lineTo(baseCenter.x + sz * 0.08f, baseCenter.y - sz * 1.25f)
                lineTo(baseCenter.x - sz * 0.08f, baseCenter.y - sz * 1.25f)
                lineTo(baseCenter.x - sz * 0.08f, baseCenter.y - sz * 1.08f)
                lineTo(baseCenter.x - sz * 0.22f, baseCenter.y - sz * 1.08f)
                lineTo(baseCenter.x - sz * 0.22f, baseCenter.y - sz * 1.25f)
                lineTo(tL.x, tL.y)
                close()
            }
            drawPath(crownPath, brush = pieceColor)
            drawPath(crownPath, color = outlineColor, style = Stroke(width = 3f))
        }

        ChessPieceType.KNIGHT -> {
            // Draw standard base
            drawOval(brush = pieceColor, topLeft = baseCenter + Offset(-sz * 0.5f, -sz * 0.2f), size = Size(sz * 1.0f, sz * 0.4f))
            drawOval(color = outlineColor, topLeft = baseCenter + Offset(-sz * 0.5f, -sz * 0.2f), size = Size(sz * 1.0f, sz * 0.4f), style = Stroke(width = 3f))

            // Draw cartoon wooden horse body pointing forward (interactive slanted look!)
            val sideSign = if (piece.color == ChessColor.WHITE) 1f else -1f
            val horsePath = Path().apply {
                moveTo(baseCenter.x - sz * 0.38f * sideSign, baseCenter.y - sz * 0.05f)
                lineTo(baseCenter.x + sz * 0.38f * sideSign, baseCenter.y - sz * 0.05f)
                // back arch up
                quadraticTo(
                    baseCenter.x + sz * 0.35f * sideSign, baseCenter.y - sz * 0.7f,
                    baseCenter.x + sz * 0.2f * sideSign, baseCenter.y - sz * 1.0f
                )
                // horse neck and cute nose
                lineTo(baseCenter.x - sz * 0.25f * sideSign, baseCenter.y - sz * 1.15f)
                lineTo(baseCenter.x - sz * 0.45f * sideSign, baseCenter.y - sz * 0.95f)
                lineTo(baseCenter.x - sz * 0.25f * sideSign, baseCenter.y - sz * 0.7f)
                // horse chest down
                quadraticTo(
                    baseCenter.x - sz * 0.15f * sideSign, baseCenter.y - sz * 0.4f,
                    baseCenter.x - sz * 0.38f * sideSign, baseCenter.y - sz * 0.05f
                )
                close()
            }
            drawPath(horsePath, brush = pieceColor)
            drawPath(horsePath, color = outlineColor, style = Stroke(width = 3f))

            // Prick ears
            val earPath = Path().apply {
                moveTo(baseCenter.x + sz * 0.15f * sideSign, baseCenter.y - sz * 1.0f)
                lineTo(baseCenter.x + sz * 0.22f * sideSign, baseCenter.y - sz * 1.28f)
                lineTo(baseCenter.x + sz * 0.05f * sideSign, baseCenter.y - sz * 1.05f)
                close()
            }
            drawPath(earPath, brush = pieceColor)
            drawPath(earPath, color = outlineColor, style = Stroke(width = 2.5f))
        }

        ChessPieceType.BISHOP -> {
            // Standard pedestal
            drawOval(brush = pieceColor, topLeft = baseCenter + Offset(-sz * 0.5f, -sz * 0.2f), size = Size(sz * 1.00f, sz * 0.4f))
            drawOval(color = outlineColor, topLeft = baseCenter + Offset(-sz * 0.5f, -sz * 0.2f), size = Size(sz * 1.00f, sz * 0.4f), style = Stroke(width = 3f))

            // Tall stem
            val stemPath = Path().apply {
                val tL = baseCenter + Offset(-sz * 0.22f, -sz * 0.85f)
                val tR = baseCenter + Offset(sz * 0.22f, -sz * 0.85f)
                val bR = baseCenter + Offset(sz * 0.38f, -sz * 0.05f)
                val bL = baseCenter + Offset(-sz * 0.38f, -sz * 0.05f)
                moveTo(tL.x, tL.y)
                lineTo(tR.x, tR.y)
                lineTo(bR.x, bR.y)
                lineTo(bL.x, bL.y)
                close()
            }
            drawPath(stemPath, brush = pieceColor)
            drawPath(stemPath, color = outlineColor, style = Stroke(width = 3f))

            // Elongated Miter Dome head
            drawOval(brush = pieceColor, topLeft = baseCenter + Offset(-sz * 0.28f, -sz * 1.35f), size = Size(sz * 0.56f, sz * 0.65f))
            drawOval(color = outlineColor, topLeft = baseCenter + Offset(-sz * 0.28f, -sz * 1.35f), size = Size(sz * 0.56f, sz * 0.65f), style = Stroke(width = 3f))

            // Golden star sphere on top
            drawCircle(color = Color(0xFFFFD54F), radius = sz * 0.08f, center = baseCenter + Offset(0f, -sz * 1.45f))
            drawCircle(color = outlineColor, radius = sz * 0.08f, center = baseCenter + Offset(0f, -sz * 1.45f), style = Stroke(width = 2f))
        }

        ChessPieceType.QUEEN -> {
            // Elegant Pedestal
            drawOval(brush = pieceColor, topLeft = baseCenter + Offset(-sz * 0.55f, -sz * 0.22f), size = Size(sz * 1.10f, sz * 0.44f))
            drawOval(color = outlineColor, topLeft = baseCenter + Offset(-sz * 0.55f, -sz * 0.22f), size = Size(sz * 1.10f, sz * 0.44f), style = Stroke(width = 3f))

            // Body stem curves inwards stylishly
            val bodyPath = Path().apply {
                moveTo(baseCenter.x - sz * 0.42f, baseCenter.y - sz * 0.05f)
                lineTo(baseCenter.x + sz * 0.42f, baseCenter.y - sz * 0.05f)
                quadraticTo(baseCenter.x + sz * 0.15f, baseCenter.y - sz * 0.6f, baseCenter.x + sz * 0.26f, baseCenter.y - sz * 1.15f)
                lineTo(baseCenter.x - sz * 0.26f, baseCenter.y - sz * 1.15f)
                quadraticTo(baseCenter.x - sz * 0.15f, baseCenter.y - sz * 0.6f, baseCenter.x - sz * 0.42f, baseCenter.y - sz * 0.05f)
                close()
            }
            drawPath(bodyPath, brush = pieceColor)
            drawPath(bodyPath, color = outlineColor, style = Stroke(width = 3f))

            // Wide multi-pointed spiked crown
            val crownPath = Path().apply {
                val bL = baseCenter + Offset(-sz * 0.32f, -sz * 1.12f)
                val bR = baseCenter + Offset(sz * 0.32f, -sz * 1.12f)
                moveTo(bL.x, bL.y)
                lineTo(bR.x, bR.y)
                // Spikes
                lineTo(baseCenter.x + sz * 0.44f, baseCenter.y - sz * 1.45f)
                lineTo(baseCenter.x + sz * 0.2f, baseCenter.y - sz * 1.25f)
                lineTo(baseCenter.x, baseCenter.y - sz * 1.55f)
                lineTo(baseCenter.x - sz * 0.2f, baseCenter.y - sz * 1.25f)
                lineTo(baseCenter.x - sz * 0.44f, baseCenter.y - sz * 1.45f)
                close()
            }
            drawPath(crownPath, brush = pieceColor)
            drawPath(crownPath, color = outlineColor, style = Stroke(width = 3f))

            // Little pink/cyan crown jewel on top center
            val jewelColor = if (piece.color == ChessColor.WHITE) Color(0xFF00FF88) else Color(0xFFFF007F)
            drawCircle(color = jewelColor, radius = sz * 0.07f, center = baseCenter + Offset(0f, -sz * 1.58f))
            drawCircle(color = outlineColor, radius = sz * 0.07f, center = baseCenter + Offset(0f, -sz * 1.58f), style = Stroke(width = 2f))
        }

        ChessPieceType.KING -> {
            // Majestic Pedestal
            drawOval(brush = pieceColor, topLeft = baseCenter + Offset(-sz * 0.58f, -sz * 0.24f), size = Size(sz * 1.16f, sz * 0.48f))
            drawOval(color = outlineColor, topLeft = baseCenter + Offset(-sz * 0.58f, -sz * 0.24f), size = Size(sz * 1.16f, sz * 0.48f), style = Stroke(width = 3f))

            // Big regal column stem
            val bodyPath = Path().apply {
                moveTo(baseCenter.x - sz * 0.46f, baseCenter.y - sz * 0.05f)
                lineTo(baseCenter.x + sz * 0.46f, baseCenter.y - sz * 0.05f)
                quadraticTo(baseCenter.x + sz * 0.18f, baseCenter.y - sz * 0.6f, baseCenter.x + sz * 0.3f, baseCenter.y - sz * 1.2f)
                lineTo(baseCenter.x - sz * 0.3f, baseCenter.y - sz * 1.2f)
                quadraticTo(baseCenter.x - sz * 0.18f, baseCenter.y - sz * 0.6f, baseCenter.x - sz * 0.46f, baseCenter.y - sz * 0.05f)
                close()
            }
            drawPath(bodyPath, brush = pieceColor)
            drawPath(bodyPath, color = outlineColor, style = Stroke(width = 3f))

            // Curved bulbous head ending with cross
            drawOval(brush = pieceColor, topLeft = baseCenter + Offset(-sz * 0.35f, -sz * 1.5f), size = Size(sz * 0.70f, sz * 0.36f))
            drawOval(color = outlineColor, topLeft = baseCenter + Offset(-sz * 0.35f, -sz * 1.5f), size = Size(sz * 0.70f, sz * 0.36f), style = Stroke(width = 3f))

            // King golden cross
            val crossPath = Path().apply {
                val cxO = baseCenter.x
                val cyO = baseCenter.y - sz * 1.62f
                val w = sz * 0.08f
                val h = sz * 0.24f
                // Vertical
                moveTo(cxO - w, cyO)
                lineTo(cxO + w, cyO)
                lineTo(cxO + w, cyO - h)
                lineTo(cxO - w, cyO - h)
                close()
                // Horizontal crossbar
                moveTo(cxO - h * 0.45f, cyO - h * 0.7f)
                lineTo(cxO + h * 0.45f, cyO - h * 0.7f)
                lineTo(cxO + h * 0.45f, cyO - h * 0.4f)
                lineTo(cxO - h * 0.45f, cyO - h * 0.4f)
                close()
            }
            drawPath(crossPath, color = Color(0xFFFFD54F))
            drawPath(crossPath, color = outlineColor, style = Stroke(width = 2.5f))
        }
    }
}

// Drawing our extremely lovable cartoon dolls beside their pieces
private fun DrawScope.drawCartoonDoll3D(
    item: RenderItem.CharacterItem,
    project: (Float, Float, Float) -> Offset,
    idleTime: Float
) {
    val base = project(item.col, item.row, item.height)
    val factor = 18f // Base size factor for mini characters (makes them cute and pint-sized!)

    // Colors and names mapped to team
    val skinColor = if (item.color == ChessColor.WHITE) Color(0xFFFFD1A9) else Color(0xFFC5E1A5) // Light pinkish peach vs funny green toy skin
    val shirtColor = if (item.color == ChessColor.WHITE) {
        // Light friendly guys
        when (item.type) {
            ChessPieceType.PAWN -> Color(0xFF64B5F6)   // Blue
            ChessPieceType.KNIGHT -> Color(0xFF00ACC1) // Teal
            ChessPieceType.BISHOP -> Color(0xFFF06292) // Princess pink
            ChessPieceType.ROOK -> Color(0xFFFFB74D)   // Toy yellow
            ChessPieceType.QUEEN -> Color(0xFFCE93D8)  // Purple
            ChessPieceType.KING -> Color(0xFFE57373)   // Soft red cape
        }
    } else {
        // Dark funny goblins/monsters
        when (item.type) {
            ChessPieceType.PAWN -> Color(0xFFE53935)   // Deep ruby red
            ChessPieceType.KNIGHT -> Color(0xFF43A047) // Goblin green jersey
            ChessPieceType.BISHOP -> Color(0xFF5E35B1) // Dark evil wizard purple
            ChessPieceType.ROOK -> Color(0xFF546E7A)   // Heavy industrial granite grey
            ChessPieceType.QUEEN -> Color(0xFF8E24AA)  // Alien neon magenta
            ChessPieceType.KING -> Color(0xFFBF360C)   // Pumpkin Emperor deep orange
        }
    }

    val outline = Color(0xFF212121)

    // Body bubble bobbing with walking strides
    val cycle = if (item.state == "Running") item.animationProgress * 30f else idleTime * 5f
    val legSwing = sin(cycle) * 7f
    val armSwing = cos(cycle) * 8f

    // 1. Draw Feet/Legs
    val footL = base + Offset(-factor * 0.35f, -factor * 0.05f + sin(cycle).coerceAtLeast(0f) * 2f)
    val footR = base + Offset(factor * 0.35f, -factor * 0.05f + cos(cycle).coerceAtLeast(0f) * 2f)

    drawCircle(color = outline, radius = factor * 0.22f, center = footL)
    drawCircle(color = shirtColor, radius = factor * 0.18f, center = footL)

    drawCircle(color = outline, radius = factor * 0.22f, center = footR)
    drawCircle(color = shirtColor, radius = factor * 0.18f, center = footR)

    // 2. Draw Round Chubby Body (like mini dolls)
    val bodyCenter = base + Offset(0f, -factor * 0.55f)
    val bodyRadiusX = factor * 0.55f
    val bodyRadiusY = factor * 0.65f

    drawOval(
        color = outline,
        topLeft = Offset(bodyCenter.x - bodyRadiusX, bodyCenter.y - bodyRadiusY),
        size = Size(bodyRadiusX * 2, bodyRadiusY * 2)
    )
    drawOval(
        color = shirtColor,
        topLeft = Offset(bodyCenter.x - bodyRadiusX * 0.9f, bodyCenter.y - bodyRadiusY * 0.9f),
        size = Size(bodyRadiusX * 1.8f, bodyRadiusY * 1.8f)
    )

    // 3. Draw Little Hands/Arms
    val handL = bodyCenter + Offset(-factor * 0.65f, factor * 0.2f + armSwing)
    val handR = bodyCenter + Offset(factor * 0.65f, factor * 0.2f - armSwing)

    drawCircle(color = outline, radius = factor * 0.14f, center = handL)
    drawCircle(color = skinColor, radius = factor * 0.11f, center = handL)

    drawCircle(color = outline, radius = factor * 0.14f, center = handR)
    drawCircle(color = skinColor, radius = factor * 0.11f, center = handR)

    // 4. Draw adorable round head
    val headCenter = bodyCenter + Offset(0f, -factor * 0.85f)
    val headRadius = factor * 0.52f

    drawCircle(color = outline, radius = headRadius, center = headCenter)
    drawCircle(color = skinColor, radius = headRadius * 0.9f, center = headCenter)

    // 5. Draw big eyes with twinkling cartoon specs!
    val eyeOffset = factor * 0.18f
    val eyeY = headCenter.y - factor * 0.05f
    val eyeRadius = factor * 0.09f

    // Eyes backgrounds
    drawCircle(color = outline, radius = eyeRadius, center = Offset(headCenter.x - eyeOffset, eyeY))
    drawCircle(color = outline, radius = eyeRadius, center = Offset(headCenter.x + eyeOffset, eyeY))

    // Happy glowing twinkles inside eyes
    drawCircle(color = Color.White, radius = eyeRadius * 0.35f, center = Offset(headCenter.x - eyeOffset - 1.5f, eyeY - 1.5f))
    drawCircle(color = Color.White, radius = eyeRadius * 0.35f, center = Offset(headCenter.x + eyeOffset - 1.5f, eyeY - 1.5f))

    // Smiling curved mouth
    val mouthPath = Path().apply {
         moveTo(headCenter.x - factor * 0.12f, headCenter.y + factor * 0.15f)
         quadraticTo(headCenter.x, headCenter.y + factor * 0.28f, headCenter.x + factor * 0.12f, headCenter.y + factor * 0.15f)
    }
    drawPath(mouthPath, color = outline, style = Stroke(width = 2.5f, cap = StrokeCap.Round))

    // 6. Draw piece-specific accessories (hats, crowns, robes) to identify their character
    drawCharacterAccessories(item, headCenter, factor, outline)
}

private fun DrawScope.drawCharacterAccessories(
    item: RenderItem.CharacterItem,
    head: Offset,
    f: Float,
    outline: Color
) {
    when (item.type) {
        ChessPieceType.PAWN -> {
            // Draw cute little hardhat/construction cap
            val capPath = Path().apply {
                moveTo(head.x - f * 0.52f, head.y - f * 0.15f)
                quadraticTo(head.x, head.y - f * 0.85f, head.x + f * 0.52f, head.y - f * 0.15f)
                close()
            }
            val capColor = if (item.color == ChessColor.WHITE) Color(0xFFFFEB3B) else Color(0xFFFF5722)
            drawPath(capPath, color = capColor)
            drawPath(capPath, color = outline, style = Stroke(width = 2f))
        }

        ChessPieceType.KNIGHT -> {
            // Cute plush horse hood ears on top!
            val earL = Path().apply {
                moveTo(head.x - f * 0.38f, head.y - f * 0.35f)
                lineTo(head.x - f * 0.50f, head.y - f * 0.82f)
                lineTo(head.x - f * 0.15f, head.y - f * 0.48f)
                close()
            }
            val earR = Path().apply {
                moveTo(head.x + f * 0.38f, head.y - f * 0.35f)
                lineTo(head.x + f * 0.50f, head.y - f * 0.82f)
                lineTo(head.x + f * 0.15f, head.y - f * 0.48f)
                close()
            }
            val horseColor = if (item.color == ChessColor.WHITE) Color(0xFF00BCD4) else Color(0xFF4CAF50)
            drawPath(earL, color = horseColor)
            drawPath(earL, color = outline, style = Stroke(width = 2f))
            drawPath(earR, color = horseColor)
            drawPath(earR, color = outline, style = Stroke(width = 2f))
        }

        ChessPieceType.BISHOP -> {
            // Pointy Wizard Hat!
            val hat = Path().apply {
                moveTo(head.x - f * 0.55f, head.y - f * 0.26f)
                lineTo(head.x, head.y - f * 1.15f)
                lineTo(head.x + f * 0.55f, head.y - f * 0.26f)
                close()
            }
            val wizardColor = if (item.color == ChessColor.WHITE) Color(0xFFEC407A) else Color(0xFF673AB7)
            drawPath(hat, color = wizardColor)
            drawPath(hat, color = outline, style = Stroke(width = 2f))

            // Star tip
            drawCircle(color = Color(0xFFFFD54F), radius = f * 0.12f, center = head + Offset(0f, -f * 1.18f))
        }

        ChessPieceType.ROOK -> {
            // Heavy metallic block construction head crest
            val crest = Path().apply {
                val tL = head + Offset(-f * 0.38f, -f * 0.85f)
                val tR = head + Offset(f * 0.38f, -f * 0.85f)
                val bR = head + Offset(f * 0.38f, -f * 0.42f)
                val bL = head + Offset(-f * 0.38f, -f * 0.42f)
                moveTo(tL.x, tL.y)
                // Ridges
                lineTo(head.x - f * 0.15f, head.y - f * 0.85f)
                lineTo(head.x - f * 0.15f, head.y - f * 0.70f)
                lineTo(head.x + f * 0.15f, head.y - f * 0.70f)
                lineTo(head.x + f * 0.15f, head.y - f * 0.85f)
                lineTo(tR.x, tR.y)
                lineTo(bR.x, bR.y)
                lineTo(bL.x, bL.y)
                close()
            }
            val blockColor = if (item.color == ChessColor.WHITE) Color(0xFF78909C) else Color(0xFF455A64)
            drawPath(crest, color = blockColor)
            drawPath(crest, color = outline, style = Stroke(width = 2f))
        }

        ChessPieceType.QUEEN -> {
            // Miniature golden princess crown!
            val crown = Path().apply {
                moveTo(head.x - f * 0.38f, head.y - f * 0.42f)
                lineTo(head.x - f * 0.46f, head.y - f * 0.82f)
                lineTo(head.x - f * 0.15f, head.y - f * 0.58f)
                lineTo(head.x, head.y - f * 0.9f)
                lineTo(head.x + f * 0.15f, head.y - f * 0.58f)
                lineTo(head.x + f * 0.46f, head.y - f * 0.82f)
                lineTo(head.x + f * 0.38f, head.y - f * 0.42f)
                close()
            }
            drawPath(crown, color = Color(0xFFFFD54F))
            drawPath(crown, color = outline, style = Stroke(width = 2f))
        }

        ChessPieceType.KING -> {
            // Emperor tall crown with small red velvet center
            val kingCrown = Path().apply {
                moveTo(head.x - f * 0.36f, head.y - f * 0.42f)
                lineTo(head.x - f * 0.42f, head.y - f * 0.88f)
                lineTo(head.x - f * 0.12f, head.y - f * 0.62f)
                lineTo(head.x, head.y - f * 0.95f)
                lineTo(head.x + f * 0.12f, head.y - f * 0.62f)
                lineTo(head.x + f * 0.42f, head.y - f * 0.88f)
                lineTo(head.x + f * 0.36f, head.y - f * 0.42f)
                close()
            }
            drawPath(kingCrown, color = Color(0xFFE53935)) // red interior velvet
            drawPath(kingCrown, color = Color(0xFFFFD54F), style = Stroke(width = 4.5f))
            drawPath(kingCrown, color = outline, style = Stroke(width = 2f))
        }
    }
}

// Drawing star and round comic sparkles
private fun DrawScope.drawParticle3D(
    s: SparkleParticle,
    project: (Float, Float, Float) -> Offset
) {
    val center = project(s.col, s.row, s.speedY * 5f) // Use height index for depth
    val sizeVal = 10f * s.scale * s.life

    // Draw little vector stars by combining 2 crossed triangles
    val p1 = Path().apply {
        moveTo(center.x, center.y - sizeVal)
        lineTo(center.x + sizeVal * 0.8f, center.y + sizeVal * 0.5f)
        lineTo(center.x - sizeVal * 0.8f, center.y + sizeVal * 0.5f)
        close()
    }
    val p2 = Path().apply {
        moveTo(center.x, center.y + sizeVal)
        lineTo(center.x + sizeVal * 0.8f, center.y - sizeVal * 0.5f)
        lineTo(center.x - sizeVal * 0.8f, center.y - sizeVal * 0.5f)
        close()
    }

    drawPath(p1, color = Color(s.colorHex).copy(alpha = s.life))
    drawPath(p2, color = Color(s.colorHex).copy(alpha = s.life))
}

// Drawing action text popup balloons (Kapow, Zap!) in comic-style
private fun DrawScope.drawComicPopupBubble(
    popup: ComicPopup,
    project: (Float, Float, Float) -> Offset
) {
    val center = project(popup.col, popup.row, 1.2f)
    val width = 120f
    val height = 48f

    // Exploding spiky cartoon star path
    val spikyPath = Path().apply {
        val spikes = 10
        val outerRadius = width * 0.62f
        val innerRadius = width * 0.31f
        val angleStep = (2 * Math.PI / spikes).toFloat()

        for (i in 0 until spikes) {
            val angle = i * angleStep
            val outerX = center.x + cos(angle) * outerRadius
            val outerY = center.y + sin(angle) * outerRadius

            if (i == 0) moveTo(outerX, outerY) else lineTo(outerX, outerY)

            val nextAngle = angle + angleStep / 2f
            val innerX = center.x + cos(nextAngle) * innerRadius
            val innerY = center.y + sin(nextAngle) * innerRadius
            lineTo(innerX, innerY)
        }
        close()
    }

    // Outer outline for high definition pop
    drawPath(spikyPath, color = Color(0xFF212121))
    // Vibrant comic fill
    drawPath(spikyPath, color = Color(popup.colorHex))
}
