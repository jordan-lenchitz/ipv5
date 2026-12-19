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
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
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
    var inputValue by mutableStateOf(TextFieldValue(""))
    var editorPath by mutableStateOf<String?>(null)
    var editorMode by mutableStateOf(EditorMode.NANO)
    var editorText by mutableStateOf("")
    var editorOriginalText by mutableStateOf("")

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

    var historyCursor by remember { mutableStateOf(-1) }
    var runningJob by remember { mutableStateOf<Job?>(null) }
    var isBooting by remember { mutableStateOf(!IPv5OsHolder.booted) }
    var skipBoot by remember { mutableStateOf(false) }
    var promptText by remember { mutableStateOf(IPv5OsHolder.engine.prompt()) }

    PlatformBackHandler(enabled = IPv5OsHolder.editorPath != null && IPv5OsHolder.editorMode == EditorMode.NANO) {
        IPv5OsHolder.editorPath = null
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

    LaunchedEffect(IPv5OsHolder.lines.size, runningJob != null) {
        val lastIdx = IPv5OsHolder.lines.lastIndex + (if (runningJob != null) 1 else 0)
        if (lastIdx >= 0) {
            listState.scrollToItem(lastIdx)
        }
    }

    fun submitCommand(rawCmd: String) {
        if (isBooting || runningJob != null) return
        val cmd = rawCmd.trim()
        val activePrompt = IPv5OsHolder.engine.prompt()
        IPv5OsHolder.lines.add(TerminalLine("$activePrompt$cmd", LineKind.COMMAND))
        IPv5OsHolder.inputValue = TextFieldValue("")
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
                    IPv5OsHolder.editorPath = res.openEditorPath
                    IPv5OsHolder.editorMode = res.openEditorMode
                    val initial = if (res.openEditorPath == "[No Name]") {
                        ""
                    } else {
                        IPv5OsHolder.vfs.readFile(res.openEditorPath).getOrDefault("")
                    }
                    IPv5OsHolder.editorText = initial
                    IPv5OsHolder.editorOriginalText = initial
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
        val cur = IPv5OsHolder.inputValue
        val t = cur.text
        val sel = cur.selection
        val start = sel.min.coerceIn(0, t.length)
        val end = sel.max.coerceIn(0, t.length)
        val next = t.substring(0, start) + snippet + t.substring(end)
        val cursor = start + snippet.length
        IPv5OsHolder.inputValue = TextFieldValue(next, TextRange(cursor))
        focusInputAndShowKeyboard()
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
            .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))
    ) {
        val computedCols = ((maxWidth.value - 20f) / (IPv5OsHolder.fontSizeSp * 0.62f)).toInt().coerceIn(30, 140)
        LaunchedEffect(computedCols) {
            IPv5OsHolder.engine.columns = computedCols
        }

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

                if (!isBooting && runningJob != null) {
                    item {
                        Text(
                            text = "... running (tap Ctrl+C to cancel)",
                            color = palette.dim,
                            fontFamily = FontFamily.Monospace,
                            fontSize = fontSize
                        )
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
                    val completed = IPv5OsHolder.engine.tabComplete(IPv5OsHolder.inputValue.text)
                    IPv5OsHolder.inputValue = TextFieldValue(completed, TextRange(completed.length))
                    focusInputAndShowKeyboard()
                }
                QuickKeyChip("↑", palette) {
                    val hist = IPv5OsHolder.engine.history
                    if (hist.isNotEmpty()) {
                        val nextIdx = if (historyCursor == -1) hist.lastIndex else (historyCursor - 1).coerceAtLeast(0)
                        historyCursor = nextIdx
                        val h = hist[nextIdx]
                        IPv5OsHolder.inputValue = TextFieldValue(h, TextRange(h.length))
                        focusInputAndShowKeyboard()
                    }
                }
                QuickKeyChip("↓", palette) {
                    val hist = IPv5OsHolder.engine.history
                    if (historyCursor != -1) {
                        if (historyCursor >= hist.lastIndex) {
                            historyCursor = -1
                            IPv5OsHolder.inputValue = TextFieldValue("")
                        } else {
                            historyCursor++
                            val h = hist[historyCursor]
                            IPv5OsHolder.inputValue = TextFieldValue(h, TextRange(h.length))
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
                        IPv5OsHolder.inputValue = TextFieldValue("")
                    }
                }
                QuickKeyChip("clear", palette) {
                    IPv5OsHolder.lines.clear()
                }
            }

            // Single active prompt + input bar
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
                    if (IPv5OsHolder.inputValue.text.isEmpty()) {
                        Text(
                            text = "type command...",
                            color = palette.dim.copy(alpha = 0.7f),
                            fontFamily = FontFamily.Monospace,
                            fontSize = fontSize
                        )
                    }
                    BasicTextField(
                        value = IPv5OsHolder.inputValue,
                        onValueChange = { IPv5OsHolder.inputValue = it },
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
                            onSend = { submitCommand(IPv5OsHolder.inputValue.text) }
                        )
                    )
                }
                Spacer(Modifier.width(6.dp))
                QuickKeyChip("↵", palette, highlight = true) {
                    submitCommand(IPv5OsHolder.inputValue.text)
                }
            }
        }

        // Inline editor overlays (nano / vim / view)
        val activeEdit = IPv5OsHolder.editorPath
        if (activeEdit != null) {
            if (IPv5OsHolder.editorMode == EditorMode.NANO) {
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
                            IPv5OsHolder.editorPath = null
                        }
                        Spacer(Modifier.width(8.dp))
                        QuickKeyChip("Save", palette, highlight = true) {
                            val raw = IPv5OsHolder.editorText
                            val content = if (raw.isNotEmpty() && !raw.endsWith("\n")) "$raw\n" else raw
                            val res = IPv5OsHolder.vfs.writeFile(activeEdit, content, append = false)
                            if (res.isSuccess) {
                                IPv5OsHolder.lines.add(TerminalLine("Saved $activeEdit (${content.length} bytes).", LineKind.SYSTEM))
                            } else {
                                IPv5OsHolder.lines.add(TerminalLine("Save failed: ${res.exceptionOrNull()?.message}", LineKind.ERROR))
                            }
                            IPv5OsHolder.editorPath = null
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    BasicTextField(
                        value = IPv5OsHolder.editorText,
                        onValueChange = { IPv5OsHolder.editorText = it },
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
            } else {
                VimEditorOverlay(
                    initialPath = activeEdit,
                    initialReadOnly = IPv5OsHolder.editorMode == EditorMode.VIEW,
                    palette = palette,
                    fontSizeSp = IPv5OsHolder.fontSizeSp,
                    onExit = {
                        IPv5OsHolder.editorPath = null
                        focusInputAndShowKeyboard()
                    }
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

private enum class VimMode {
    NORMAL, INSERT, COMMAND
}

@Composable
private fun VimEditorOverlay(
    initialPath: String,
    initialReadOnly: Boolean,
    palette: TerminalPalette,
    fontSizeSp: Int,
    onExit: () -> Unit
) {
    val fontSize = fontSizeSp.sp
    val lineHeight = (fontSizeSp + 4).sp
    val keyboardController = LocalSoftwareKeyboardController.current
    val insertFocusRequester = remember { FocusRequester() }
    val cmdFocusRequester = remember { FocusRequester() }
    val normalListState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    var currentPath by remember(initialPath) { mutableStateOf(initialPath) }
    var isReadOnly by remember(initialPath, initialReadOnly) { mutableStateOf(initialReadOnly) }
    var vimMode by remember { mutableStateOf(VimMode.NORMAL) }
    var showLineNumbers by remember { mutableStateOf(false) }
    var cursorLine by remember { mutableStateOf(0) }
    var commandText by remember { mutableStateOf("") }
    var warnedReadOnlyEdit by remember { mutableStateOf(false) }

    val isModified = IPv5OsHolder.editorText != IPv5OsHolder.editorOriginalText

    val initialBanner = remember(initialPath, initialReadOnly) {
        val text = IPv5OsHolder.editorText
        val lineCount = if (text.isEmpty()) 0 else text.trimEnd('\n').lines().size
        val roTag = if (initialReadOnly) " [readonly]" else ""
        if (initialPath == "[No Name]") {
            "\"[No Name]\" [New] -- type :q<Enter> to quit"
        } else if (IPv5OsHolder.vfs.resolve(initialPath) == null) {
            "\"$initialPath\" [New]$roTag"
        } else {
            "\"$initialPath\"$roTag ${lineCount}L, ${text.length}B"
        }
    }
    var statusMessage by remember(initialPath) { mutableStateOf(initialBanner) }
    var statusIsError by remember { mutableStateOf(false) }

    // Classic Vim trap: Back NEVER exits Vim; you must use :q / :q! / :wq
    PlatformBackHandler(enabled = true) {
        vimMode = VimMode.NORMAL
        commandText = ""
        statusMessage = "Type  :qa  and press <Enter> to exit Vim"
        statusIsError = false
    }

    LaunchedEffect(vimMode) {
        when (vimMode) {
            VimMode.INSERT -> {
                delay(40)
                try {
                    insertFocusRequester.requestFocus()
                    keyboardController?.show()
                } catch (_: Exception) {
                }
            }
            VimMode.COMMAND -> {
                delay(40)
                try {
                    cmdFocusRequester.requestFocus()
                    keyboardController?.show()
                } catch (_: Exception) {
                }
            }
            VimMode.NORMAL -> {
                keyboardController?.hide()
            }
        }
    }

    fun writeBuffer(targetArg: String?, force: Boolean): Boolean {
        val destPath = when {
            !targetArg.isNullOrBlank() -> IPv5OsHolder.vfs.normalizePath(IPv5OsHolder.engine.cwd, targetArg.trim())
            currentPath == "[No Name]" -> {
                statusMessage = "E32: No file name (use :w <file>)"
                statusIsError = true
                return false
            }
            else -> currentPath
        }
        if (isReadOnly && !force) {
            statusMessage = "E45: 'readonly' option is set (add ! to override)"
            statusIsError = true
            return false
        }
        val raw = IPv5OsHolder.editorText
        val content = if (raw.isNotEmpty() && !raw.endsWith("\n")) "$raw\n" else raw
        val res = IPv5OsHolder.vfs.writeFile(destPath, content, append = false)
        return if (res.isSuccess) {
            currentPath = destPath
            IPv5OsHolder.editorPath = destPath
            IPv5OsHolder.editorText = content
            IPv5OsHolder.editorOriginalText = content
            val linesCount = if (content.isEmpty()) 0 else content.trimEnd('\n').lines().size
            statusMessage = "\"$destPath\" ${linesCount}L, ${content.length}B written"
            statusIsError = false
            true
        } else {
            statusMessage = "E212: Can't open file for writing: ${res.exceptionOrNull()?.message}"
            statusIsError = true
            false
        }
    }

    fun executeExCommand(rawCmd: String) {
        val trimmed = rawCmd.trim()
        vimMode = VimMode.NORMAL
        commandText = ""
        if (trimmed.isEmpty()) return

        val parts = trimmed.split(Regex("\\s+"), limit = 2)
        val cmd = parts[0]
        val arg = parts.getOrNull(1)?.trim()

        when (cmd) {
            "q", "qa", "quit" -> {
                if (isModified) {
                    statusMessage = "E37: No write since last change (add ! to override)"
                    statusIsError = true
                } else {
                    onExit()
                }
            }
            "q!", "qa!", "quit!" -> {
                onExit()
            }
            "w", "write" -> {
                writeBuffer(arg, force = false)
            }
            "w!", "write!" -> {
                writeBuffer(arg, force = true)
            }
            "wq", "x", "wqa" -> {
                if (writeBuffer(arg, force = false)) onExit()
            }
            "wq!", "x!", "wqa!" -> {
                if (writeBuffer(arg, force = true)) onExit()
            }
            "set" -> {
                when (arg?.lowercase()) {
                    "nu", "number" -> {
                        showLineNumbers = true
                        statusMessage = "number enabled"
                        statusIsError = false
                    }
                    "nonu", "nonumber" -> {
                        showLineNumbers = false
                        statusMessage = "number disabled"
                        statusIsError = false
                    }
                    "ro", "readonly" -> {
                        isReadOnly = true
                        statusMessage = "readonly enabled"
                        statusIsError = false
                    }
                    "noro", "noreadonly" -> {
                        isReadOnly = false
                        statusMessage = "readonly disabled"
                        statusIsError = false
                    }
                    else -> {
                        statusMessage = "E518: Unknown option: ${arg ?: ""}"
                        statusIsError = true
                    }
                }
            }
            "h", "help" -> {
                statusMessage = "ESC->Normal | i->Insert | :w->Save | :q->Quit | :q!->Force quit"
                statusIsError = false
            }
            else -> {
                statusMessage = "E492: Not an editor command: $trimmed"
                statusIsError = true
            }
        }
    }

    val bufferLines = remember(IPv5OsHolder.editorText) {
        if (IPv5OsHolder.editorText.isEmpty()) listOf("")
        else IPv5OsHolder.editorText.trimEnd('\n').split('\n')
    }
    if (cursorLine > bufferLines.lastIndex) {
        cursorLine = bufferLines.lastIndex.coerceAtLeast(0)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
            .onPreviewKeyEvent { ev ->
                if (ev.type == KeyEventType.KeyDown && ev.key == Key.Escape) {
                    if (vimMode != VimMode.NORMAL) {
                        vimMode = VimMode.NORMAL
                        commandText = ""
                        statusMessage = ""
                        statusIsError = false
                        true
                    } else {
                        false
                    }
                } else {
                    false
                }
            }
    ) {
        // Main Vim buffer viewport
        if (vimMode == VimMode.INSERT) {
            BasicTextField(
                value = IPv5OsHolder.editorText,
                onValueChange = { updated ->
                    IPv5OsHolder.editorText = updated
                    if (isReadOnly && !warnedReadOnlyEdit) {
                        warnedReadOnlyEdit = true
                        statusMessage = "W10: Warning: Changing a readonly file"
                        statusIsError = true
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .focusRequester(insertFocusRequester)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                textStyle = TextStyle(
                    color = palette.fg,
                    fontFamily = FontFamily.Monospace,
                    fontSize = fontSize,
                    lineHeight = lineHeight
                ),
                cursorBrush = SolidColor(palette.fg),
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false)
            )
        } else {
            LazyColumn(
                state = normalListState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                itemsIndexed(bufferLines) { idx, line ->
                    val isCurrent = idx == cursorLine
                    val lineBg = if (isCurrent) palette.chipBg else Color.Transparent
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(lineBg)
                            .clickable { cursorLine = idx }
                            .padding(vertical = 1.dp)
                    ) {
                        if (showLineNumbers) {
                            Text(
                                text = (idx + 1).toString().padStart(3) + " ",
                                color = palette.dim,
                                fontFamily = FontFamily.Monospace,
                                fontSize = fontSize,
                                lineHeight = lineHeight
                            )
                        }
                        Text(
                            text = line.ifEmpty { " " },
                            color = palette.fg,
                            fontFamily = FontFamily.Monospace,
                            fontSize = fontSize,
                            lineHeight = lineHeight
                        )
                    }
                }
                // Classic Vim '~' empty lines below EOF
                items(12) {
                    Text(
                        text = "~",
                        color = palette.dim,
                        fontFamily = FontFamily.Monospace,
                        fontSize = fontSize,
                        lineHeight = lineHeight
                    )
                }
            }
        }

        // Vim mobile quick-key strip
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
            QuickKeyChip("ESC", palette, highlight = vimMode != VimMode.NORMAL) {
                vimMode = VimMode.NORMAL
                commandText = ""
                statusIsError = false
                if (statusMessage.startsWith("-- ")) statusMessage = ""
            }
            QuickKeyChip(":", palette, highlight = vimMode == VimMode.COMMAND) {
                vimMode = VimMode.COMMAND
                commandText = ""
                statusIsError = false
            }
            QuickKeyChip("i", palette, highlight = vimMode == VimMode.INSERT) {
                vimMode = VimMode.INSERT
                statusIsError = false
                statusMessage = if (isReadOnly) "-- INSERT -- (readonly)" else "-- INSERT --"
            }
            QuickKeyChip("j", palette) {
                if (vimMode == VimMode.NORMAL && cursorLine < bufferLines.lastIndex) {
                    cursorLine++
                    scope.launch { normalListState.scrollToItem(cursorLine) }
                }
            }
            QuickKeyChip("k", palette) {
                if (vimMode == VimMode.NORMAL && cursorLine > 0) {
                    cursorLine--
                    scope.launch { normalListState.scrollToItem(cursorLine) }
                }
            }
            QuickKeyChip("dd", palette) {
                if (vimMode == VimMode.NORMAL && bufferLines.isNotEmpty()) {
                    val mutable = bufferLines.toMutableList()
                    mutable.removeAt(cursorLine.coerceIn(0, mutable.lastIndex))
                    IPv5OsHolder.editorText = if (mutable.isEmpty()) "" else mutable.joinToString("\n") + "\n"
                    cursorLine = cursorLine.coerceAtMost((mutable.size - 1).coerceAtLeast(0))
                    if (isReadOnly && !warnedReadOnlyEdit) {
                        warnedReadOnlyEdit = true
                        statusMessage = "W10: Warning: Changing a readonly file"
                        statusIsError = true
                    }
                }
            }
            QuickKeyChip("gg", palette) {
                if (vimMode == VimMode.NORMAL) {
                    cursorLine = 0
                    scope.launch { normalListState.scrollToItem(0) }
                }
            }
            QuickKeyChip("G", palette) {
                if (vimMode == VimMode.NORMAL) {
                    cursorLine = bufferLines.lastIndex.coerceAtLeast(0)
                    scope.launch { normalListState.scrollToItem(cursorLine) }
                }
            }
            QuickKeyChip("Ctrl+C", palette) {
                vimMode = VimMode.NORMAL
                commandText = ""
                statusMessage = "Type  :qa  and press <Enter> to exit Vim"
                statusIsError = false
            }
        }

        // Inverted Vim status bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.fg)
                .padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val flags = buildString {
                if (isReadOnly) append(" [RO]")
                if (isModified) append(" [+]")
            }
            Text(
                text = "${if (initialReadOnly) "view" else "vim"}: $currentPath$flags",
                color = palette.bg,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "${vimMode.name}  ${cursorLine + 1}/${bufferLines.size}",
                color = palette.bg,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }

        // Bottom ex command / status line
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.bg)
                .padding(horizontal = 8.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (vimMode == VimMode.COMMAND) {
                Text(
                    text = ":",
                    color = palette.prompt,
                    fontFamily = FontFamily.Monospace,
                    fontSize = fontSize,
                    fontWeight = FontWeight.Bold
                )
                BasicTextField(
                    value = commandText,
                    onValueChange = { commandText = it },
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(cmdFocusRequester),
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
                        onSend = { executeExCommand(commandText) }
                    )
                )
                Spacer(Modifier.width(6.dp))
                QuickKeyChip("↵", palette, highlight = true) {
                    executeExCommand(commandText)
                }
            } else {
                Text(
                    text = if (vimMode == VimMode.INSERT && !statusIsError) {
                        if (isReadOnly) "-- INSERT -- (readonly)" else "-- INSERT --"
                    } else {
                        statusMessage.ifEmpty { " " }
                    },
                    color = if (statusIsError) palette.error else palette.prompt,
                    fontFamily = FontFamily.Monospace,
                    fontSize = fontSize,
                    fontWeight = if (vimMode == VimMode.INSERT || statusIsError) FontWeight.Bold else FontWeight.Normal
                )
            }
        }
    }
}
