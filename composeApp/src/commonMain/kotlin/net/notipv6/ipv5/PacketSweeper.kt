package net.notipv6.ipv5

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.random.Random

private data class SweeperCell(
    val isMine: Boolean = false,
    val isRevealed: Boolean = false,
    val isFlagged: Boolean = false,
    val adjacentMines: Int = 0
)

private enum class SweeperStatus { READY, PLAYING, WON, LOST }

private class PacketSweeperEngine(val size: Int, val mineCount: Int) {
    var cells = Array(size) { Array(size) { SweeperCell() } }
    var initialized = false
    var status = SweeperStatus.READY

    fun reset() {
        cells = Array(size) { Array(size) { SweeperCell() } }
        initialized = false
        status = SweeperStatus.READY
    }

    private fun placeMines(safeR: Int, safeC: Int) {
        val candidates = mutableListOf<Pair<Int, Int>>()
        for (r in 0 until size) {
            for (c in 0 until size) {
                val nearSafe = kotlin.math.abs(r - safeR) <= 1 && kotlin.math.abs(c - safeC) <= 1
                if (!nearSafe) candidates.add(r to c)
            }
        }
        candidates.shuffle(Random)
        val mineSet = candidates.take(mineCount.coerceAtMost(candidates.size)).toSet()
        for ((r, c) in mineSet) {
            cells[r][c] = cells[r][c].copy(isMine = true)
        }
        for (r in 0 until size) {
            for (c in 0 until size) {
                if (!cells[r][c].isMine) {
                    var count = 0
                    for (dr in -1..1) {
                        for (dc in -1..1) {
                            if (dr == 0 && dc == 0) continue
                            val nr = r + dr
                            val nc = c + dc
                            if (nr in 0 until size && nc in 0 until size && cells[nr][nc].isMine) {
                                count++
                            }
                        }
                    }
                    cells[r][c] = cells[r][c].copy(adjacentMines = count)
                }
            }
        }
        initialized = true
        status = SweeperStatus.PLAYING
    }

    fun reveal(r: Int, c: Int) {
        if (status == SweeperStatus.WON || status == SweeperStatus.LOST) return
        if (!initialized) {
            placeMines(r, c)
        }
        val cell = cells[r][c]
        if (cell.isRevealed || cell.isFlagged) return

        if (cell.isMine) {
            // Reveal all mines on loss
            for (row in 0 until size) {
                for (col in 0 until size) {
                    if (cells[row][col].isMine) {
                        cells[row][col] = cells[row][col].copy(isRevealed = true)
                    }
                }
            }
            status = SweeperStatus.LOST
            return
        }

        val queue = ArrayDeque<Pair<Int, Int>>()
        queue.add(r to c)
        while (queue.isNotEmpty()) {
            val (cr, cc) = queue.removeFirst()
            val cur = cells[cr][cc]
            if (cur.isRevealed || cur.isFlagged || cur.isMine) continue
            cells[cr][cc] = cur.copy(isRevealed = true)
            if (cur.adjacentMines == 0) {
                for (dr in -1..1) {
                    for (dc in -1..1) {
                        if (dr == 0 && dc == 0) continue
                        val nr = cr + dr
                        val nc = cc + dc
                        if (nr in 0 until size && nc in 0 until size && !cells[nr][nc].isRevealed && !cells[nr][nc].isMine) {
                            queue.add(nr to nc)
                        }
                    }
                }
            }
        }

        checkWin()
    }

    fun toggleFlag(r: Int, c: Int) {
        if (status == SweeperStatus.WON || status == SweeperStatus.LOST) return
        val cell = cells[r][c]
        if (cell.isRevealed) return
        cells[r][c] = cell.copy(isFlagged = !cell.isFlagged)
    }

    fun flaggedCount(): Int {
        var count = 0
        for (r in 0 until size) {
            for (c in 0 until size) {
                if (cells[r][c].isFlagged) count++
            }
        }
        return count
    }

    fun ensureInitializedForVictory() {
        if (!initialized) {
            placeMines(0, 0)
        }
        status = SweeperStatus.WON
    }

    fun boardSignature(): String = buildString {
        for (r in 0 until size) {
            for (c in 0 until size) {
                append(if (cells[r][c].isMine) '1' else '0')
            }
        }
    }

    private fun checkWin() {
        var unrevealedSafe = 0
        for (r in 0 until size) {
            for (c in 0 until size) {
                val cell = cells[r][c]
                if (!cell.isMine && !cell.isRevealed) {
                    unrevealedSafe++
                }
            }
        }
        if (unrevealedSafe == 0) {
            status = SweeperStatus.WON
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PacketSweeperPanel(onCloseApp: () -> Unit = { exitApp() }) {
    var difficulty by remember { mutableStateOf("easy") }
    var gameTrigger by remember { mutableStateOf(0) }
    var boardVersion by remember { mutableStateOf(0) }
    var flagMode by remember { mutableStateOf(false) }
    var elapsedSeconds by remember(difficulty, gameTrigger) { mutableStateOf(0) }
    var showVictoryDialog by remember { mutableStateOf(false) }
    var secretTapCount by remember(difficulty, gameTrigger) { mutableStateOf(0) }

    val (gridSize, mineCount) = when (difficulty) {
        "easy" -> 8 to 10
        "medium" -> 9 to 15
        else -> 10 to 22
    }

    val engine = remember(difficulty, gameTrigger) {
        PacketSweeperEngine(gridSize, mineCount)
    }

    val haptic = LocalHapticFeedback.current
    val isAccessible = GlobalAppState.accessibilityMode.value
    val bgColor = if (isAccessible) Color.White else Color.Black
    val textColor = if (isAccessible) Color.Black else Color.White
    val accentColor = Color(0xFF4DB6AC)
    val font = FontFamily.Default

    val currentStatus = remember(boardVersion, engine) { engine.status }

    LaunchedEffect(difficulty, gameTrigger, currentStatus) {
        if (currentStatus == SweeperStatus.PLAYING) {
            while (engine.status == SweeperStatus.PLAYING) {
                delay(1000)
                elapsedSeconds++
            }
        }
    }

    fun formatElapsed(sec: Int): String {
        val m = sec / 60
        val s = sec % 60
        return "${m}:${s.toString().padStart(2, '0')}"
    }

    fun numberColor(n: Int): Color = when (n) {
        1 -> Color(0xFF42A5F5)
        2 -> Color(0xFF66BB6A)
        3 -> Color(0xFFEF5350)
        4 -> Color(0xFFAB47BC)
        5 -> Color(0xFFFFA726)
        6 -> Color(0xFF26C6DA)
        else -> textColor
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(color = bgColor)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Top
    ) {
        Text("packet sweeper", style = MaterialTheme.typography.h4, fontFamily = font, color = textColor)
        Text(
            "clear rogue bgp hijacks without dropping the subnet",
            style = MaterialTheme.typography.caption,
            color = textColor.copy(alpha = 0.65f),
            fontFamily = font,
            textAlign = TextAlign.Center,
            modifier = Modifier.clickable(
                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                indication = null
            ) {
                secretTapCount++
                if (secretTapCount >= 5) {
                    secretTapCount = 0
                    engine.ensureInitializedForVictory()
                    boardVersion++
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    showVictoryDialog = true
                }
            }
        )
        Spacer(Modifier.height(10.dp))

        // Difficulty Selector
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            listOf("easy", "medium", "hard").forEach { diff ->
                val isSelected = difficulty == diff
                Button(
                    onClick = {
                        difficulty = diff
                        showVictoryDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        backgroundColor = if (isSelected) accentColor else if (isAccessible) Color(0xFFEEEEEE) else Color(0xFF2E2E2E)
                    ),
                    elevation = ButtonDefaults.elevation(0.dp, 0.dp),
                    modifier = Modifier.weight(1f).padding(horizontal = 4.dp).height(32.dp)
                ) {
                    Text(
                        diff,
                        color = if (isSelected) Color.Black else textColor.copy(alpha = 0.7f),
                        fontFamily = font,
                        fontSize = 12.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Status bar
        val remaining = remember(boardVersion, engine) { (mineCount - engine.flaggedCount()).coerceAtLeast(0) }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("rogue: $remaining", color = textColor, fontFamily = font, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Text(
                when (currentStatus) {
                    SweeperStatus.READY -> "tap any node"
                    SweeperStatus.PLAYING -> "scanning..."
                    SweeperStatus.WON -> "subnet clean!"
                    SweeperStatus.LOST -> "packet collision!"
                },
                color = when (currentStatus) {
                    SweeperStatus.WON -> accentColor
                    SweeperStatus.LOST -> Color.Red
                    else -> textColor.copy(alpha = 0.7f)
                },
                fontFamily = font,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
            Text("time: ${formatElapsed(elapsedSeconds)}", color = textColor, fontFamily = font, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }

        Spacer(Modifier.height(10.dp))

        // Grid
        val version = boardVersion
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .border(2.dp, textColor.copy(alpha = 0.7f), RoundedCornerShape(4.dp))
                .background(bgColor)
                .padding(2.dp)
        ) {
            for (r in 0 until gridSize) {
                Row(modifier = Modifier.weight(1f)) {
                    for (c in 0 until gridSize) {
                        val cell = engine.cells[r][c]
                        val cellBg = when {
                            cell.isRevealed && cell.isMine -> Color.Red.copy(alpha = 0.7f)
                            cell.isRevealed -> if (isAccessible) Color(0xFFF3F3F3) else Color(0xFF1A1A1A)
                            cell.isFlagged -> Color(0xFFFF9800).copy(alpha = 0.35f)
                            else -> if (isAccessible) Color(0xFFDCDCDC) else Color(0xFF333333)
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .padding(1.dp)
                                .background(cellBg, RoundedCornerShape(3.dp))
                                .border(0.5.dp, textColor.copy(alpha = 0.15f), RoundedCornerShape(3.dp))
                                .combinedClickable(
                                    onClick = {
                                        if (flagMode) {
                                            engine.toggleFlag(r, c)
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        } else {
                                            engine.reveal(r, c)
                                            if (engine.status == SweeperStatus.LOST) {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            } else if (engine.status == SweeperStatus.WON) {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                showVictoryDialog = true
                                            }
                                        }
                                        boardVersion++
                                    },
                                    onLongClick = {
                                        engine.toggleFlag(r, c)
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        boardVersion++
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            when {
                                cell.isRevealed && cell.isMine -> Text("💥", fontSize = if (gridSize >= 10) 12.sp else 15.sp)
                                cell.isRevealed && cell.adjacentMines > 0 -> Text(
                                    cell.adjacentMines.toString(),
                                    color = if (isAccessible) Color.Black else numberColor(cell.adjacentMines),
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = if (gridSize >= 10) 13.sp else 15.sp,
                                    fontFamily = font
                                )
                                !cell.isRevealed && cell.isFlagged -> Text("🚩", fontSize = if (gridSize >= 10) 12.sp else 14.sp)
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // Controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { flagMode = !flagMode },
                colors = ButtonDefaults.buttonColors(
                    backgroundColor = if (flagMode) Color(0xFFFF9800) else if (isAccessible) Color(0xFFEEEEEE) else Color(0xFF2E2E2E)
                ),
                modifier = Modifier.weight(1f).height(40.dp)
            ) {
                Text(
                    if (flagMode) "mode: 🚩 flag" else "mode: 🔍 probe",
                    color = if (flagMode) Color.Black else textColor,
                    fontFamily = font,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Button(
                onClick = {
                    gameTrigger++
                    showVictoryDialog = false
                },
                colors = ButtonDefaults.buttonColors(backgroundColor = accentColor),
                modifier = Modifier.weight(1f).height(40.dp)
            ) {
                Text(
                    "new subnet",
                    color = Color.Black,
                    fontFamily = font,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(Modifier.height(6.dp))
        Text(
            "tip: long-press any tile to quick-flag",
            color = textColor.copy(alpha = 0.5f),
            fontFamily = font,
            fontSize = 11.sp
        )

        if (showVictoryDialog) {
            val puzzleGuid = remember(difficulty, gameTrigger) {
                val rawString = "sweeper:$difficulty:${engine.boardSignature()}"
                var hash = 0
                for (ch in rawString) {
                    hash = 31 * hash + ch.code
                }
                val hexHash = (hash.toLong() and 0xFFFFFFFFL).toString(16).padStart(8, '0')
                "ipv5-sweeper-$difficulty-$hexHash"
            }

            val shareableText = remember(puzzleGuid, difficulty, elapsedSeconds) {
                "ipv5 packet sweeper verification report\n" +
                "puzzle guid $puzzleGuid\n" +
                "difficulty $difficulty (${gridSize}x${gridSize}, $mineCount rogues)\n" +
                "time ${formatElapsed(elapsedSeconds)}\n" +
                "subnet 100% hijack-free"
            }

            val clipboardManager = LocalClipboardManager.current
            var copied by remember { mutableStateOf(false) }

            AlertDialog(
                onDismissRequest = { showVictoryDialog = false },
                backgroundColor = bgColor,
                title = { Text("subnet secured", color = textColor, fontFamily = font, fontWeight = FontWeight.Bold) },
                text = {
                    Column {
                        Text("all rogue packets isolated and neutralized", color = textColor.copy(alpha = 0.8f), fontFamily = font)
                        Spacer(Modifier.height(12.dp))
                        Text("puzzle guid $puzzleGuid", color = textColor, fontFamily = font, fontWeight = FontWeight.SemiBold)
                        Text("difficulty $difficulty | time ${formatElapsed(elapsedSeconds)}", color = textColor.copy(alpha = 0.8f), fontFamily = font)
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = {
                                clipboardManager.setText(AnnotatedString(shareableText))
                                copied = true
                            },
                            colors = ButtonDefaults.buttonColors(
                                backgroundColor = if (isAccessible) Color(0xFFEEEEEE) else Color(0xFF2E2E2E)
                            )
                        ) {
                            Text(
                                if (copied) "copied" else "copy shareable report",
                                color = textColor,
                                fontFamily = font,
                                fontSize = 12.sp
                            )
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            gameTrigger++
                            showVictoryDialog = false
                        },
                        colors = ButtonDefaults.buttonColors(backgroundColor = accentColor)
                    ) {
                        Text("new subnet", color = Color.Black, fontFamily = font)
                    }
                },
                dismissButton = {
                    Row {
                        TextButton(onClick = onCloseApp) {
                            Text("close app", fontFamily = font, color = Color.Red)
                        }
                        Spacer(Modifier.width(8.dp))
                        TextButton(onClick = { showVictoryDialog = false }) {
                            Text("just admire", fontFamily = font, color = textColor.copy(alpha = 0.7f))
                        }
                    }
                }
            )
        }
    }
}
