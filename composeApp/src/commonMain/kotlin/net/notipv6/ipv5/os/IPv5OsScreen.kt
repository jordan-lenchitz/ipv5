package net.notipv6.ipv5.os

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.Surface
import androidx.compose.material.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import net.notipv6.ipv5.GlobalAppState
import net.notipv6.ipv5.IPv5Address
import net.notipv6.ipv5.LiveSensorReadings
import net.notipv6.ipv5.PlatformBackHandler
import net.notipv6.ipv5.rememberLiveSensorReadings

enum class LineKind {
    BOOT, COMMAND, OUTPUT, ERROR, SYSTEM
}

data class TerminalLine(
    val text: String,
    val kind: LineKind = LineKind.OUTPUT
)

private data class TerminalPalette(
    val bg: Color,
    val fg: Color,
    val prompt: Color,
    val dim: Color,
    val error: Color,
    val chipBg: Color,
    val border: Color
)

object IPv5OsHolder {
    private var latestSensors: LiveSensorReadings = LiveSensorReadings()
    private val sessionAddress: IPv5Address = IPv5Address.generateQuantum()

    val vfs: VirtualFs by lazy {
        VirtualFs(
            sensorProvider = { latestSensors },
            ipv5AddressProvider = { sessionAddress }
        )
    }

    val engine: ShellEngine by lazy {
        ShellEngine(
            vfs = vfs,
            ipv5Provider = { sessionAddress }
        )
    }

    val lines = mutableStateListOf<TerminalLine>()
    var booted by mutableStateOf(false)
    var themeName by mutableStateOf("green")
    var fontSizeSp by mutableStateOf(13)

    private var syncedMeta = false

    fun updateSensors(readings: LiveSensorReadings) {
        latestSensors = readings
    }

    fun syncMetadataFromVfs() {
        if (!syncedMeta) {
            themeName = vfs.savedTheme
            fontSizeSp = vfs.savedFontSize
            syncedMeta = true
        }
    }

    fun refreshMetadataFromVfs() {
        themeName = vfs.savedTheme
        fontSizeSp = vfs.savedFontSize
    }

    fun appendBlock(text: String, kind: LineKind = LineKind.OUTPUT) {
        if (text.isEmpty()) return
        val split = text.trimEnd('\n').split('\n')
        for (line in split) {
            lines.add(TerminalLine(line, kind))
        }
        while (lines.size > 600) {
            lines.removeAt(0)
        }
    }
}

private fun resolvePalette(theme: String, accessible: Boolean): TerminalPalette {
    if (accessible) {
        return TerminalPalette(
            bg = Color.White,
            fg = Color.Black,
            prompt = Color(0xFF0B5394),
            dim = Color(0xFF555555),
            error = Color(0xFFB00020),
            chipBg = Color(0xFFE8E8E8),
            border = Color(0xFF888888)
        )
    }
    return when (theme) {
        "amber" -> TerminalPalette(
            bg = Color(0xFF120B03),
            fg = Color(0xFFFFB84D),
            prompt = Color(0xFFFFD68A),
            dim = Color(0xFFAA7428),
            error = Color(0xFFFF6B57),
            chipBg = Color(0xFF241707),
            border = Color(0xFF5C3B11)
        )
        "ice" -> TerminalPalette(
            bg = Color(0xFF071018),
            fg = Color(0xFF7AE8FF),
            prompt = Color(0xFFB5F4FF),
            dim = Color(0xFF42899C),
            error = Color(0xFFFF7A8A),
            chipBg = Color(0xFF0E2130),
            border = Color(0xFF234F69)
        )
        "chaos" -> TerminalPalette(
            bg = Color(0xFF12061A),
            fg = Color(0xFF50FA7B),
            prompt = Color(0xFFFF79C6),
            dim = Color(0xFFBD93F9),
            error = Color(0xFFFF5555),
            chipBg = Color(0xFF231033),
            border = Color(0xFF62388A)
        )
        else -> TerminalPalette(
            bg = Color(0xFF080D09),
            fg = Color(0xFF4AF678),
            prompt = Color(0xFF9BFFB6),
            dim = Color(0xFF2B8C46),
            error = Color(0xFFFF6B6B),
            chipBg = Color(0xFF112115),
            border = Color(0xFF245431)
        )
    }
}

@Composable
fun IPv5OsScreen() {
    val isAccessible = GlobalAppState.accessibilityMode.value
    val sensors by rememberLiveSensorReadings(enabled = true)
    LaunchedEffect(sensors) {
        IPv5OsHolder.updateSensors(sensors)
    }
    LaunchedEffect(Unit) {
        IPv5OsHolder.syncMetadataFromVfs()
    }

    val palette = resolvePalette(IPv5OsHolder.themeName, isAccessible)
    val fontSize = IPv5OsHolder.fontSizeSp.sp
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }
    val listState = rememberLazyListState()

    var input by remember { mutableStateOf(TextFieldValue("")) }
    var historyCursor by remember { mutableStateOf(-1) }
    var runningJob by remember { mutableStateOf<Job?>(null) }
    var isBooting by remember { mutableStateOf(!IPv5OsHolder.booted) }
    var skipBoot by remember { mutableStateOf(false) }
    var promptText by remember { mutableStateOf(IPv5OsHolder.engine.prompt()) }
    var cursorVisible by remember { mutableStateOf(true) }

    // Inline nano/edit modal state
    var editorPath by remember { mutableStateOf<String?>(null) }
    var editorText by remember { mutableStateOf("") }

    PlatformBackHandler(enabled = editorPath != null) {
        editorPath = null
    }

    // Blinking cursor for the live inline prompt
    LaunchedEffect(Unit) {
        while (true) {
            delay(550)
            cursorVisible = !cursorVisible
        }
    }

    fun focusInputAndShowKeyboard() {
        try {
            focusRequester.requestFocus()
            keyboardController?.show()
        } catch (_: Exception) {
        }
    }

    suspend fun runBootSequence() {
        isBooting = true
        skipBoot = false
        IPv5OsHolder.lines.clear()
        try {
            val bootLines = listOf(
                "PDP-11/70 MIIS-BIOS v0.5  [POST OK]",
                "REG 077400: BIT 3 SMOKE DETECTED (FEATURE)",
                "NET: eth5 QUANTUM 5-OCTET LINK UP (MTU 5555)",
                "MUMPS: ^GLOBAL SPARSE TREE MOUNTED RW (${IPv5OsHolder.vfs.mumpsGlobals.size} keys)",
                "VFS: /home PERSISTENT STORE READY (${(IPv5OsHolder.vfs.homeUsedBytes() + 1023) / 1024}KB used)",
                "",
                "IPv5 OS 5.0.0-miis tty0 - type 'help' or 'dig example.com'"
            )
            for (bl in bootLines) {
                IPv5OsHolder.lines.add(TerminalLine(bl, LineKind.BOOT))
                if (!skipBoot) delay(100)
            }
            val rcOut = IPv5OsHolder.engine.loadRcFile()
            if (rcOut.isNotBlank()) {
                IPv5OsHolder.appendBlock(rcOut, LineKind.SYSTEM)
            }
        } catch (e: Exception) {
            IPv5OsHolder.lines.add(TerminalLine("boot warning: ${e.message}", LineKind.ERROR))
        } finally {
            IPv5OsHolder.refreshMetadataFromVfs()
            promptText = IPv5OsHolder.engine.prompt()
            IPv5OsHolder.booted = true
            isBooting = false
        }
    }

    LaunchedEffect(Unit) {
        if (!IPv5OsHolder.booted) {
            runBootSequence()
        } else {
            promptText = IPv5OsHolder.engine.prompt()
        }
        delay(80)
        focusInputAndShowKeyboard()
    }

    LaunchedEffect(IPv5OsHolder.lines.size, isBooting, runningJob != null) {
        val totalItems = IPv5OsHolder.lines.size + 1
        if (totalItems > 0) {
            listState.scrollToItem((totalItems - 1).coerceAtLeast(0))
        }
    }

    fun submitCommand(rawCmd: String) {
        if (isBooting || runningJob != null) return
        val cmd = rawCmd.trim()
        val activePrompt = IPv5OsHolder.engine.prompt()
        IPv5OsHolder.lines.add(TerminalLine("$activePrompt$cmd", LineKind.COMMAND))
        input = TextFieldValue("")
        historyCursor = -1
        if (cmd.isEmpty()) return

        runningJob = scope.launch {
            try {
                val res = IPv5OsHolder.engine.execute(cmd)
                IPv5OsHolder.refreshMetadataFromVfs()
                if (res.clearScreen) {
                    IPv5OsHolder.lines.clear()
                }
                if (res.copyToClipboard != null) {
                    clipboard.setText(AnnotatedString(res.copyToClipboard))
                }
                if (res.output.isNotEmpty()) {
                    val kind = if (res.exitCode != 0) LineKind.ERROR else LineKind.OUTPUT
                    IPv5OsHolder.appendBlock(res.output, kind)
                }
                if (res.openEditorPath != null) {
                    editorPath = res.openEditorPath
                    editorText = IPv5OsHolder.vfs.readFile(res.openEditorPath).getOrDefault("")
                }
                if (res.triggerReboot) {
                    IPv5OsHolder.booted = false
                    runningJob = null
                    runBootSequence()
                    return@launch
                }
            } catch (_: CancellationException) {
                IPv5OsHolder.lines.add(TerminalLine("^C", LineKind.ERROR))
            } catch (e: Exception) {
                IPv5OsHolder.lines.add(TerminalLine("shell error: ${e.message}", LineKind.ERROR))
            } finally {
                promptText = IPv5OsHolder.engine.prompt()
                runningJob = null
            }
        }
    }

    fun insertAtCursor(snippet: String) {
        val t = input.text
        val sel = input.selection
        val start = sel.min.coerceIn(0, t.length)
        val end = sel.max.coerceIn(0, t.length)
        val next = t.substring(0, start) + snippet + t.substring(end)
        val cursor = start + snippet.length
        input = TextFieldValue(next, TextRange(cursor))
        focusInputAndShowKeyboard()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
            .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Terminal output scrollback (tap anywhere to skip boot or focus keyboard)
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        if (isBooting) {
                            skipBoot = true
                        } else {
                            focusInputAndShowKeyboard()
                        }
                    }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                itemsIndexed(IPv5OsHolder.lines) { _, item ->
                    val color = when (item.kind) {
                        LineKind.BOOT -> palette.dim
                        LineKind.COMMAND -> palette.prompt
                        LineKind.ERROR -> palette.error
                        LineKind.SYSTEM -> palette.dim
                        LineKind.OUTPUT -> palette.fg
                    }
                    Text(
                        text = item.text,
                        color = color,
                        fontFamily = FontFamily.Monospace,
                        fontSize = fontSize,
                        lineHeight = (IPv5OsHolder.fontSizeSp + 4).sp,
                        fontWeight = if (item.kind == LineKind.COMMAND) FontWeight.Bold else FontWeight.Normal
                    )
                }

                // Inline live prompt right underneath the last output line
                if (!isBooting) {
                    item {
                        if (runningJob != null) {
                            Text(
                                text = "... running (tap Ctrl+C to cancel)",
                                color = palette.dim,
                                fontFamily = FontFamily.Monospace,
                                fontSize = fontSize
                            )
                        } else {
                            val block = if (cursorVisible) "█" else " "
                            Text(
                                text = "$promptText${input.text}$block",
                                color = palette.prompt,
                                fontFamily = FontFamily.Monospace,
                                fontSize = fontSize,
                                lineHeight = (IPv5OsHolder.fontSizeSp + 4).sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                    }
                }
            }

            // Quick-key toolbar for mobile typing
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.chipBg)
                    .border(width = 0.5.dp, color = palette.border)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 6.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                QuickKeyChip("Tab", palette) {
                    val completed = IPv5OsHolder.engine.tabComplete(input.text)
                    input = TextFieldValue(completed, TextRange(completed.length))
                    focusInputAndShowKeyboard()
                }
                QuickKeyChip("↑", palette) {
                    val hist = IPv5OsHolder.engine.history
                    if (hist.isNotEmpty()) {
                        val nextIdx = if (historyCursor == -1) hist.lastIndex else (historyCursor - 1).coerceAtLeast(0)
                        historyCursor = nextIdx
                        val h = hist[nextIdx]
                        input = TextFieldValue(h, TextRange(h.length))
                        focusInputAndShowKeyboard()
                    }
                }
                QuickKeyChip("↓", palette) {
                    val hist = IPv5OsHolder.engine.history
                    if (historyCursor != -1) {
                        if (historyCursor >= hist.lastIndex) {
                            historyCursor = -1
                            input = TextFieldValue("")
                        } else {
                            historyCursor++
                            val h = hist[historyCursor]
                            input = TextFieldValue(h, TextRange(h.length))
                        }
                        focusInputAndShowKeyboard()
                    }
                }
                QuickKeyChip("|", palette) { insertAtCursor(" | ") }
                QuickKeyChip(">", palette) { insertAtCursor(" > ") }
                QuickKeyChip("~", palette) { insertAtCursor("~") }
                QuickKeyChip("^", palette) { insertAtCursor("^") }
                QuickKeyChip("Ctrl+C", palette, highlight = runningJob != null) {
                    val job = runningJob
                    if (job != null) {
                        job.cancel()
                    } else if (IPv5OsHolder.engine.activeMumps != null) {
                        IPv5OsHolder.engine.activeMumps = null
                        promptText = IPv5OsHolder.engine.prompt()
                        IPv5OsHolder.lines.add(TerminalLine("^C (exited MUMPS)", LineKind.ERROR))
                    } else {
                        input = TextFieldValue("")
                    }
                }
                QuickKeyChip("clear", palette) {
                    IPv5OsHolder.lines.clear()
                }
            }

            // Active prompt + input bar (always visibly bordered & tappable)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.chipBg)
                    .clickable { focusInputAndShowKeyboard() }
                    .padding(horizontal = 10.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = promptText,
                    color = palette.prompt,
                    fontFamily = FontFamily.Monospace,
                    fontSize = fontSize,
                    fontWeight = FontWeight.Bold
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 2.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (input.text.isEmpty()) {
                        Text(
                            text = "type command...",
                            color = palette.dim.copy(alpha = 0.7f),
                            fontFamily = FontFamily.Monospace,
                            fontSize = fontSize
                        )
                    }
                    BasicTextField(
                        value = input,
                        onValueChange = { input = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester),
                        singleLine = true,
                        textStyle = TextStyle(
                            color = palette.fg,
                            fontFamily = FontFamily.Monospace,
                            fontSize = fontSize
                        ),
                        cursorBrush = SolidColor(palette.fg),
                        keyboardOptions = KeyboardOptions(
                            imeAction = ImeAction.Send,
                            autoCorrectEnabled = false
                        ),
                        keyboardActions = KeyboardActions(
                            onSend = { submitCommand(input.text) }
                        )
                    )
                }
                Spacer(Modifier.width(6.dp))
                QuickKeyChip("↵", palette, highlight = true) {
                    submitCommand(input.text)
                }
            }
        }

        // Inline nano / edit overlay
        val activeEdit = editorPath
        if (activeEdit != null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(palette.bg)
                    .padding(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.chipBg)
                        .border(1.dp, palette.border)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "nano: $activeEdit",
                        color = palette.prompt,
                        fontFamily = FontFamily.Monospace,
                        fontSize = fontSize,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    QuickKeyChip("Cancel", palette) {
                        editorPath = null
                    }
                    Spacer(Modifier.width(8.dp))
                    QuickKeyChip("Save", palette, highlight = true) {
                        val content = if (editorText.isNotEmpty() && !editorText.endsWith("\n")) "$editorText\n" else editorText
                        val res = IPv5OsHolder.vfs.writeFile(activeEdit, content, append = false)
                        if (res.isSuccess) {
                            IPv5OsHolder.lines.add(TerminalLine("Saved $activeEdit (${content.length} bytes).", LineKind.SYSTEM))
                        } else {
                            IPv5OsHolder.lines.add(TerminalLine("Save failed: ${res.exceptionOrNull()?.message}", LineKind.ERROR))
                        }
                        editorPath = null
                    }
                }
                Spacer(Modifier.height(8.dp))
                BasicTextField(
                    value = editorText,
                    onValueChange = { editorText = it },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .border(1.dp, palette.border)
                        .padding(8.dp),
                    textStyle = TextStyle(
                        color = palette.fg,
                        fontFamily = FontFamily.Monospace,
                        fontSize = fontSize,
                        lineHeight = (IPv5OsHolder.fontSizeSp + 4).sp
                    ),
                    cursorBrush = SolidColor(palette.fg)
                )
            }
        }
    }
}

@Composable
private fun QuickKeyChip(
    label: String,
    palette: TerminalPalette,
    highlight: Boolean = false,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(4.dp),
        color = if (highlight) palette.fg else palette.bg,
        border = BorderStroke(1.dp, palette.border),
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            color = if (highlight) palette.bg else palette.fg,
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}
