package net.notipv6.ipv5.os

import kotlinx.coroutines.delay
import net.notipv6.ipv5.IPv5Address
import net.notipv6.ipv5.currentTimeMillis
import net.notipv6.ipv5.getBatteryLevel
import net.notipv6.ipv5.getDeviceTelemetry
import net.notipv6.ipv5.getHomeDiskRootPath

enum class EditorMode {
    NANO, VIM, VIEW
}

data class ShellResult(
    val output: String = "",
    val exitCode: Int = 0,
    val clearScreen: Boolean = false,
    val triggerReboot: Boolean = false,
    val openEditorPath: String? = null,
    val openEditorMode: EditorMode = EditorMode.NANO,
    val copyToClipboard: String? = null
)

class ShellEngine(
    val vfs: VirtualFs,
    private val ipv5Provider: () -> IPv5Address
) {
    var cwd: String = "/home"
    var columns: Int = 44
        set(value) {
            field = value.coerceIn(28, 160)
            env["COLUMNS"] = field.toString()
        }
    val env: MutableMap<String, String> = linkedMapOf(
        "USER" to "root",
        "HOME" to "/home",
        "SHELL" to "/bin/ipv5sh",
        "TERM" to "pdp11-tty0",
        "PATH" to "/bin:/usr/bin:/sbin",
        "HOSTNAME" to "ipv5-os",
        "COLUMNS" to "44"
    )
    val aliases: MutableMap<String, String> = linkedMapOf()
    val history: MutableList<String> = mutableListOf()
    var activeMumps: MumpsSession? = null

    private val serviceStates: MutableMap<String, String> = linkedMapOf(
        "ipv5d" to "active (running)",
        "mumps-tree-gardener" to "active (running)",
        "pigeon-carrierd" to "active (flapping)",
        "coffee-daemon" to "degraded (pot low)",
        "miis-dread" to "active (trembling)"
    )

    private val allCommands = listOf(
        "ls", "cd", "pwd", "cat", "touch", "mkdir", "rm", "cp", "mv", "chmod",
        "echo", "head", "tail", "wc", "grep", "find", "tree", "sort", "uniq",
        "rev", "tr", "nano", "edit", "vim", "vi", "view", "sh", "clip", "pbcopy", "clear", "history",
        "env", "export", "unset", "alias", "unalias", "help", "man", "uname",
        "whoami", "hostname", "date", "uptime", "dmesg", "ps", "top", "free",
        "df", "resizefs", "neofetch", "reboot", "factory-reset", "dig", "nslookup", "ip",
        "ifconfig", "ping", "curl", "whois", "traceroute", "ss", "netstat",
        "ipv5", "mumps", "miis", "fortune", "cowsay", "sl", "sudo", "ssh",
        "systemctl", "apt", "crontab", "theme", "fontsize"
    ).sorted()

    fun prompt(): String {
        val m = activeMumps
        if (m != null) {
            return if (m.miisMode) "MIIS-127> " else "IPV5-M> "
        }
        val displayDir = when {
            cwd == "/home" -> "~"
            cwd.startsWith("/home/") -> "~/" + cwd.removePrefix("/home/")
            else -> cwd
        }
        return "root@ipv5-os:$displayDir# "
    }

    suspend fun loadRcFile(): String {
        val rc = vfs.readFile("/home/.ipv5rc").getOrNull() ?: return ""
        val out = StringBuilder()
        for (raw in rc.lines()) {
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            val res = execute(line, recordHistory = false)
            if (res.output.isNotEmpty()) out.append(res.output)
        }
        return out.toString()
    }

    suspend fun execute(rawInput: String, recordHistory: Boolean = true): ShellResult {
        val line = rawInput.trim()
        if (line.isEmpty()) return ShellResult()

        // Interactive MUMPS / MIIS REPL
        val repl = activeMumps
        if (repl != null) {
            if (recordHistory) history.add(line)
            if (line.equals("exit", ignoreCase = true) || line.equals("quit", ignoreCase = true)) {
                activeMumps = null
                return ShellResult(output = "Exited MUMPS session.\n")
            }
            val out = repl.runProgram(line)
            if (repl.halted) {
                activeMumps = null
                return ShellResult(output = out + (if (out.isNotEmpty() && !out.endsWith("\n")) "\n" else "") + "HALT.\n")
            }
            return ShellResult(output = if (out.isNotEmpty() && !out.endsWith("\n")) "$out\n" else out)
        }

        if (recordHistory) {
            if (history.lastOrNull() != line) history.add(line)
            if (history.size > 200) history.removeAt(0)
        }

        val statements = splitControlOps(line)
        val combinedOut = StringBuilder()
        var lastExit = 0
        var clearFlag = false
        var rebootFlag = false
        var editorPath: String? = null
        var editorMode: EditorMode = EditorMode.NANO
        var clipText: String? = null

        for ((opBefore, stmt) in statements) {
            if (opBefore == "&&" && lastExit != 0) continue
            val res = executePipeline(stmt.trim())
            combinedOut.append(res.output)
            lastExit = res.exitCode
            if (res.clearScreen) clearFlag = true
            if (res.triggerReboot) rebootFlag = true
            if (res.openEditorPath != null) {
                editorPath = res.openEditorPath
                editorMode = res.openEditorMode
            }
            if (res.copyToClipboard != null) clipText = res.copyToClipboard
        }

        return ShellResult(
            output = combinedOut.toString(),
            exitCode = lastExit,
            clearScreen = clearFlag,
            triggerReboot = rebootFlag,
            openEditorPath = editorPath,
            openEditorMode = editorMode,
            copyToClipboard = clipText
        )
    }

    private suspend fun executePipeline(pipelineStr: String): ShellResult {
        if (pipelineStr.isEmpty()) return ShellResult()

        // Handle trailing redirect (> or >>) outside quotes
        val (pipePart, redirectPath, appendMode) = extractRedirect(pipelineStr)
        val stages = splitTopLevel(pipePart, '|').map { it.trim() }.filter { it.isNotEmpty() }
        if (stages.isEmpty()) return ShellResult()

        var stdin = ""
        var lastRes = ShellResult()
        for (stage in stages) {
            val expanded = expandAlias(stage)
            val tokens = tokenizeAndExpand(expanded)
            if (tokens.isEmpty()) continue
            val cmd = tokens[0]
            val args = tokens.drop(1)
            lastRes = runBuiltin(cmd, args, stdin)
            stdin = lastRes.output
            if (lastRes.clearScreen || lastRes.triggerReboot || lastRes.openEditorPath != null) {
                return lastRes
            }
        }

        if (redirectPath != null) {
            val abs = vfs.normalizePath(cwd, redirectPath)
            val writeRes = vfs.writeFile(abs, lastRes.output, append = appendMode)
            return if (writeRes.isSuccess) {
                ShellResult(output = "", exitCode = lastRes.exitCode, copyToClipboard = lastRes.copyToClipboard)
            } else {
                ShellResult(output = "${writeRes.exceptionOrNull()?.message}\n", exitCode = 1)
            }
        }
        return lastRes
    }

    private fun expandAlias(stage: String): String {
        val firstSpace = stage.indexOfFirst { it.isWhitespace() }
        val firstWord = if (firstSpace == -1) stage else stage.substring(0, firstSpace)
        val rest = if (firstSpace == -1) "" else stage.substring(firstSpace)
        val replacement = aliases[firstWord] ?: return stage
        return replacement + rest
    }

    private suspend fun runBuiltin(cmd: String, args: List<String>, stdin: String): ShellResult {
        return when (cmd) {
            "clear" -> ShellResult(clearScreen = true)
            "reboot" -> ShellResult(triggerReboot = true)
            "pwd" -> ShellResult(output = "$cwd\n")
            "whoami" -> ShellResult(output = "${env["USER"] ?: "root"}\n")
            "hostname" -> ShellResult(output = "${vfs.readFile("/etc/hostname").getOrDefault("ipv5-os").trim()}\n")
            "uname" -> {
                val all = args.any { it.contains("a") }
                val t = getDeviceTelemetry()
                val text = if (all) {
                    "IPv5OS ipv5-os 5.0.0-miis-chaos #5 SMP ${t.abi} PDP-11/ARM64 IPv5/GNU"
                } else {
                    "IPv5OS"
                }
                ShellResult(output = "$text\n")
            }
            "date" -> {
                val sec = currentTimeMillis() / 1000L
                val days = sec / 86400L
                val h = (sec % 86400L) / 3600L
                val m = (sec % 3600L) / 60L
                val s = sec % 60L
                val hh = h.toString().padStart(2, '0')
                val mm = m.toString().padStart(2, '0')
                val ss = s.toString().padStart(2, '0')
                ShellResult(output = "UTC $hh:$mm:$ss (epoch_day=$days, mumps_horolog=${47117L + days},${sec % 86400L})\n")
            }
            "uptime" -> ShellResult(output = vfs.readFile("/proc/uptime").getOrDefault("up 5m\n"))
            "dmesg" -> ShellResult(output = vfs.buildDmesgText())
            "cd" -> {
                val target = args.firstOrNull() ?: "/home"
                val abs = vfs.normalizePath(cwd, target)
                val node = vfs.resolve(abs)
                when {
                    node == null -> ShellResult("cd: $target: No such file or directory\n", 1)
                    node !is FsNode.Dir -> ShellResult("cd: $target: Not a directory\n", 1)
                    else -> {
                        cwd = abs
                        env["PWD"] = abs
                        ShellResult()
                    }
                }
            }
            "ls" -> runLs(args)
            "cat" -> runCat(args, stdin)
            "touch" -> {
                if (args.isEmpty()) return ShellResult("usage: touch <file>...\n", 1)
                val err = StringBuilder()
                var code = 0
                for (a in args) {
                    val res = vfs.touch(vfs.normalizePath(cwd, a))
                    if (res.isFailure) {
                        err.appendLine("touch: ${res.exceptionOrNull()?.message}")
                        code = 1
                    }
                }
                ShellResult(err.toString(), code)
            }
            "mkdir" -> {
                val parents = args.any { it == "-p" }
                val paths = args.filter { !it.startsWith("-") }
                if (paths.isEmpty()) return ShellResult("usage: mkdir [-p] <dir>...\n", 1)
                val err = StringBuilder()
                var code = 0
                for (p in paths) {
                    val res = vfs.mkdir(vfs.normalizePath(cwd, p), parents = parents)
                    if (res.isFailure) {
                        err.appendLine("mkdir: ${res.exceptionOrNull()?.message}")
                        code = 1
                    }
                }
                ShellResult(err.toString(), code)
            }
            "rm" -> runRm(args)
            "cp" -> {
                val rec = args.any { it == "-r" || it == "-R" || it == "-rf" }
                val paths = args.filter { !it.startsWith("-") }
                if (paths.size < 2) return ShellResult("usage: cp [-r] <src> <dst>\n", 1)
                val res = vfs.copy(vfs.normalizePath(cwd, paths[0]), vfs.normalizePath(cwd, paths[1]), recursive = rec)
                if (res.isSuccess) ShellResult()
                else ShellResult("${res.exceptionOrNull()?.message}\n", 1)
            }
            "mv" -> {
                val paths = args.filter { !it.startsWith("-") }
                if (paths.size < 2) return ShellResult("usage: mv <src> <dst>\n", 1)
                val res = vfs.move(vfs.normalizePath(cwd, paths[0]), vfs.normalizePath(cwd, paths[1]))
                if (res.isSuccess) ShellResult()
                else ShellResult("${res.exceptionOrNull()?.message}\n", 1)
            }
            "chmod" -> {
                if (args.size < 2) return ShellResult("usage: chmod <mode> <path>\n", 1)
                val res = vfs.chmod(vfs.normalizePath(cwd, args[1]), args[0])
                if (res.isSuccess) {
                    val note = res.getOrDefault("")
                    ShellResult(if (note.isNotEmpty()) "$note\n" else "")
                } else {
                    ShellResult("${res.exceptionOrNull()?.message}\n", 1)
                }
            }
            "echo" -> {
                val noNewline = args.firstOrNull() == "-n"
                val content = (if (noNewline) args.drop(1) else args).joinToString(" ")
                ShellResult(if (noNewline) content else "$content\n")
            }
            "head" -> runHeadTail(args, stdin, isHead = true)
            "tail" -> runHeadTail(args, stdin, isHead = false)
            "wc" -> runWc(args, stdin)
            "grep" -> runGrep(args, stdin)
            "find" -> runFind(args)
            "tree" -> runTree(args)
            "sort" -> {
                val rev = args.any { it == "-r" }
                val text = readArgsOrStdin(args.filter { !it.startsWith("-") }, stdin)
                val sorted = text.trimEnd('\n').lines().let { if (rev) it.sortedDescending() else it.sorted() }
                ShellResult(sorted.joinToString("\n") + "\n")
            }
            "uniq" -> {
                val text = readArgsOrStdin(args.filter { !it.startsWith("-") }, stdin)
                val out = mutableListOf<String>()
                for (l in text.trimEnd('\n').lines()) {
                    if (out.lastOrNull() != l) out.add(l)
                }
                ShellResult(out.joinToString("\n") + "\n")
            }
            "rev" -> {
                val text = readArgsOrStdin(args.filter { !it.startsWith("-") }, stdin)
                val out = text.trimEnd('\n').lines().joinToString("\n") { it.reversed() }
                ShellResult("$out\n")
            }
            "tr" -> {
                if (args.size < 2) return ShellResult("usage: tr <set1> <set2>\n", 1)
                val from = args[0]
                val to = args[1]
                val sb = StringBuilder(stdin.length)
                for (c in stdin) {
                    val idx = from.indexOf(c)
                    sb.append(if (idx >= 0) to[idx.coerceAtMost(to.length - 1)] else c)
                }
                ShellResult(sb.toString())
            }
            "nano", "edit" -> {
                val target = args.firstOrNull() ?: return ShellResult("usage: $cmd <file>\n", 1)
                val abs = vfs.normalizePath(cwd, target)
                val existing = vfs.resolve(abs)
                if (existing is FsNode.Dir) {
                    return ShellResult("$cmd: $target is a directory\n", 1)
                }
                if (abs.startsWith("/proc/")) {
                    return ShellResult("$cmd: cannot edit procfs file $abs\n", 1)
                }
                ShellResult(openEditorPath = abs, openEditorMode = EditorMode.NANO)
            }
            "vim", "vi", "view" -> {
                val mode = if (cmd == "view") EditorMode.VIEW else EditorMode.VIM
                val target = args.firstOrNull { !it.startsWith("-") }
                if (target == null) {
                    if (mode == EditorMode.VIEW) {
                        return ShellResult("usage: view <file>\n", 1)
                    }
                    return ShellResult(openEditorPath = "[No Name]", openEditorMode = EditorMode.VIM)
                }
                val abs = vfs.normalizePath(cwd, target)
                val existing = vfs.resolve(abs)
                if (existing is FsNode.Dir) {
                    return ShellResult("$cmd: $target is a directory\n", 1)
                }
                val isReadOnlyFlag = args.any { it == "-R" }
                val finalMode = if (isReadOnlyFlag) EditorMode.VIEW else mode
                ShellResult(openEditorPath = abs, openEditorMode = finalMode)
            }
            "sh" -> {
                val target = args.firstOrNull() ?: return ShellResult("usage: sh <script>\n", 1)
                val abs = vfs.normalizePath(cwd, target)
                val script = vfs.readFile(abs).getOrElse {
                    return ShellResult("sh: ${it.message}\n", 1)
                }
                val sb = StringBuilder()
                var code = 0
                for (rawLine in script.lines()) {
                    val trimmed = rawLine.trim()
                    if (trimmed.isEmpty() || trimmed.startsWith("#")) continue
                    val r = execute(trimmed, recordHistory = false)
                    sb.append(r.output)
                    code = r.exitCode
                }
                ShellResult(sb.toString(), code)
            }
            "clip", "pbcopy" -> {
                val text = if (args.isNotEmpty()) args.joinToString(" ") else stdin
                if (text.isEmpty()) return ShellResult("clip: nothing to copy (pipe something into clip)\n", 1)
                ShellResult(output = "Copied ${text.length} chars to clipboard.\n", copyToClipboard = text)
            }
            "env" -> ShellResult(env.entries.joinToString("\n") { "${it.key}=${it.value}" } + "\n")
            "export" -> {
                if (args.isEmpty()) return runBuiltin("env", emptyList(), "")
                for (a in args) {
                    val idx = a.indexOf('=')
                    if (idx > 0) env[a.substring(0, idx)] = a.substring(idx + 1)
                }
                ShellResult()
            }
            "unset" -> {
                args.forEach { env.remove(it) }
                ShellResult()
            }
            "alias" -> {
                if (args.isEmpty()) {
                    return ShellResult(
                        if (aliases.isEmpty()) "(no aliases)\n"
                        else aliases.entries.joinToString("\n") { "alias ${it.key}='${it.value}'" } + "\n"
                    )
                }
                val joined = args.joinToString(" ")
                val eq = joined.indexOf('=')
                if (eq > 0) {
                    val k = joined.substring(0, eq).trim()
                    val v = joined.substring(eq + 1).trim().removeSurrounding("'").removeSurrounding("\"")
                    aliases[k] = v
                    ShellResult()
                } else {
                    val v = aliases[joined]
                    if (v != null) ShellResult("alias $joined='$v'\n")
                    else ShellResult("alias: $joined: not found\n", 1)
                }
            }
            "unalias" -> {
                args.forEach { aliases.remove(it) }
                ShellResult()
            }
            "history" -> {
                val out = history.mapIndexed { i, h -> "${(i + 1).toString().padStart(4)}  $h" }.joinToString("\n")
                ShellResult(if (out.isEmpty()) "" else "$out\n")
            }
            "factory-reset" -> {
                if (args.firstOrNull() != "--confirm") {
                    return ShellResult("This resets /home, MUMPS ^GLOBALs, theme, and fontsize.\nRun: factory-reset --confirm\n")
                }
                vfs.resetHome()
                cwd = "/home"
                ShellResult("Factory reset complete. Default /home restored.\n")
            }

            // Networking
            "dig" -> ShellResult(NetCommands.runDig(args, vfs, columns))
            "nslookup" -> ShellResult(NetCommands.runNslookup(args, vfs))
            "ip" -> ShellResult(NetCommands.runIp(args, ipv5Provider()))
            "ifconfig" -> ShellResult(NetCommands.runIp(listOf("a"), ipv5Provider()))
            "ping" -> ShellResult(NetCommands.runPing(args, vfs))
            "curl" -> ShellResult(NetCommands.runCurl(args))
            "whois" -> ShellResult(NetCommands.runWhois(args))
            "traceroute" -> ShellResult(NetCommands.runTraceroute(args, vfs))
            "ss", "netstat" -> ShellResult(NetCommands.runSs(columns))
            "ipv5" -> {
                val count = args.firstOrNull()?.toIntOrNull()?.coerceIn(1, 10) ?: 1
                val out = (1..count).joinToString("\n") { IPv5Address.generateQuantum().toString() }
                ShellResult("$out\n")
            }

            // MUMPS / MIIS
            "mumps", "miis" -> runMumps(args, isMiis = (cmd == "miis"))

            // System & whimsical sysadmin commands
            "ps" -> runPs()
            "top" -> runTop()
            "free" -> runFree()
            "df" -> runDf()
            "resizefs" -> runResizeFs(args)
            "neofetch" -> runNeofetch()
            "systemctl" -> runSystemctl(args)
            "apt" -> runApt(args)
            "crontab" -> ShellResult(
                """
                # m h dom mon dow command
                */5 * * * * /sbin/invert-chaos-register --reg 077400
                0   3 * * * /usr/bin/mumps 'S ^COFFEE("POT")="EMPTY"'
                42  * * * * /sbin/pigeon-check --iface pigeon0
                """.trimIndent() + "\n"
            )
            "ssh" -> runSsh(args)
            "sudo" -> runSudo(args, stdin)
            "fortune" -> ShellResult(pickFortune() + "\n")
            "cowsay" -> {
                val msg = if (args.isNotEmpty()) args.joinToString(" ") else stdin.trim()
                ShellResult(renderFiveLeggedCow(msg.ifEmpty { "moo in 5 octets" }))
            }
            "sl" -> ShellResult(renderPacketTrain())
            "man" -> ShellResult(ManPages.render(args, columns))
            "help" -> ShellResult(renderHelp(args.firstOrNull()))
            "theme" -> {
                val valid = listOf("green", "amber", "ice", "chaos")
                val choice = args.firstOrNull()?.lowercase()
                if (choice == null || choice !in valid) {
                    ShellResult("current theme: ${vfs.savedTheme}\nusage: theme ${valid.joinToString("|")}\n")
                } else {
                    vfs.savedTheme = choice
                    vfs.persistState()
                    ShellResult("terminal theme set to $choice\n")
                }
            }
            "fontsize" -> {
                val size = args.firstOrNull()?.toIntOrNull()
                if (size == null || size !in 10..20) {
                    ShellResult("current fontsize: ${vfs.savedFontSize}\nusage: fontsize <10..20>\n")
                } else {
                    vfs.savedFontSize = size
                    vfs.persistState()
                    ShellResult("terminal fontsize set to $size\n")
                }
            }
            else -> {
                // Allow running a script directly via ./file or /path/file
                if (cmd.startsWith("./") || cmd.startsWith("/") || cmd.startsWith("~/")) {
                    val abs = vfs.normalizePath(cwd, cmd)
                    if (vfs.resolve(abs) is FsNode.File) {
                        return if (abs.endsWith(".m")) {
                            runMumps(listOf(abs), isMiis = false)
                        } else {
                            runBuiltin("sh", listOf(abs), stdin)
                        }
                    }
                }
                ShellResult("ipv5sh: $cmd: command not found (try 'help')\n", 127)
            }
        }
    }

    private fun runLs(args: List<String>): ShellResult {
        var showAll = false
        var longFmt = false
        val targets = mutableListOf<String>()
        for (a in args) {
            if (a.startsWith("-")) {
                if ('a' in a) showAll = true
                if ('l' in a) longFmt = true
            } else {
                targets.add(a)
            }
        }
        val targetPath = vfs.normalizePath(cwd, targets.firstOrNull() ?: ".")
        val node = vfs.resolve(targetPath)
            ?: return ShellResult("ls: cannot access '${targets.firstOrNull() ?: "."}': No such file or directory\n", 1)
        if (node !is FsNode.Dir) {
            val name = targetPath.substringAfterLast('/')
            return if (longFmt) {
                val sz = (node as? FsNode.File)?.content?.length ?: 0
                ShellResult("${node.perms} 1 root root ${sz.toString().padStart(6)} $name\n")
            } else {
                ShellResult("$name\n")
            }
        }
        val entries = node.children.entries
            .filter { showAll || !it.key.startsWith(".") }
            .sortedBy { it.key }
        if (!longFmt) {
            val names = entries.map { (k, v) -> if (v is FsNode.Dir) "$k/" else k }
            return ShellResult(if (names.isEmpty()) "" else names.joinToString("  ") + "\n")
        }
        val sb = StringBuilder()
        val compact = columns < 48
        if (showAll) {
            sb.appendLine(if (compact) "drwxr-xr-x     0 ." else "drwxr-xr-x 1 root root      0 .")
            sb.appendLine(if (compact) "drwxr-xr-x     0 .." else "drwxr-xr-x 1 root root      0 ..")
        }
        for ((name, child) in entries) {
            val sz = when (child) {
                is FsNode.File -> child.content.length
                is FsNode.Dir -> child.children.size
                is FsNode.DynamicFile -> 0
            }
            val suffix = if (child is FsNode.Dir) "/" else ""
            if (compact) {
                sb.appendLine("${child.perms} ${sz.toString().padStart(5)} $name$suffix")
            } else {
                sb.appendLine("${child.perms} 1 root root ${sz.toString().padStart(6)} $name$suffix")
            }
        }
        return ShellResult(sb.toString())
    }

    private fun runCat(args: List<String>, stdin: String): ShellResult {
        val paths = args.filter { !it.startsWith("-") }
        if (paths.isEmpty()) return ShellResult(stdin)
        val sb = StringBuilder()
        var code = 0
        for (p in paths) {
            val res = vfs.readFile(vfs.normalizePath(cwd, p))
            if (res.isSuccess) sb.append(res.getOrThrow())
            else {
                sb.appendLine("cat: ${res.exceptionOrNull()?.message}")
                code = 1
            }
        }
        return ShellResult(sb.toString(), code)
    }

    private suspend fun runRm(args: List<String>): ShellResult {
        val rec = args.any { it.startsWith("-") && ('r' in it || 'R' in it) }
        val force = args.any { it.startsWith("-") && 'f' in it }
        val targets = args.filter { !it.startsWith("-") }
        if (targets.isEmpty()) return ShellResult("usage: rm [-r] [-f] <path>...\n", 1)

        // Special Easter egg for rm -rf /
        if (targets.any { it == "/" || it == "/*" }) {
            delay(180)
            return ShellResult(
                """
                removing /boot/pdp11-kernel...
                removing /etc/spacetime...
                removing /dev/ipv5...
                rm: cannot remove '/dev/ipv5': Device is quantumly entangled with host phone.
                Aborted. Nice try. (/home untouched)
                """.trimIndent() + "\n",
                1
            )
        }

        val err = StringBuilder()
        var code = 0
        for (t in targets) {
            val res = vfs.remove(vfs.normalizePath(cwd, t), recursive = rec)
            if (res.isFailure && !force) {
                err.appendLine("rm: ${res.exceptionOrNull()?.message}")
                code = 1
            }
        }
        return ShellResult(err.toString(), code)
    }

    private fun runHeadTail(args: List<String>, stdin: String, isHead: Boolean): ShellResult {
        var n = 10
        val files = mutableListOf<String>()
        var i = 0
        while (i < args.size) {
            if (args[i] == "-n" && i + 1 < args.size) {
                n = args[i + 1].toIntOrNull()?.coerceAtLeast(1) ?: 10
                i += 2
            } else if (args[i].startsWith("-") && args[i].drop(1).toIntOrNull() != null) {
                n = args[i].drop(1).toInt().coerceAtLeast(1)
                i++
            } else {
                files.add(args[i])
                i++
            }
        }
        val text = readArgsOrStdin(files, stdin)
        val lines = text.trimEnd('\n').lines()
        val picked = if (isHead) lines.take(n) else lines.takeLast(n)
        return ShellResult(if (lines.isEmpty() || (lines.size == 1 && lines[0].isEmpty())) "" else picked.joinToString("\n") + "\n")
    }

    private fun runWc(args: List<String>, stdin: String): ShellResult {
        val flags = args.filter { it.startsWith("-") }.joinToString("")
        val files = args.filter { !it.startsWith("-") }
        val text = readArgsOrStdin(files, stdin)
        val lines = if (text.isEmpty()) 0 else text.count { it == '\n' }.let { if (text.endsWith('\n')) it else it + 1 }
        val words = text.trim().let { if (it.isEmpty()) 0 else it.split(Regex("\\s+")).size }
        val bytes = text.length
        val out = when {
            'l' in flags -> "$lines"
            'w' in flags -> "$words"
            'c' in flags -> "$bytes"
            else -> "${lines.toString().padStart(6)} ${words.toString().padStart(6)} ${bytes.toString().padStart(6)}"
        }
        return ShellResult("$out\n")
    }

    private fun runGrep(args: List<String>, stdin: String): ShellResult {
        var ignoreCase = false
        var lineNumbers = false
        var invert = false
        var recursive = false
        val positional = mutableListOf<String>()
        for (a in args) {
            if (a.startsWith("-") && a.length > 1) {
                if ('i' in a) ignoreCase = true
                if ('n' in a) lineNumbers = true
                if ('v' in a) invert = true
                if ('r' in a || 'R' in a) recursive = true
            } else {
                positional.add(a)
            }
        }
        val pattern = positional.firstOrNull() ?: return ShellResult("usage: grep [-invr] <pattern> [file...]\n", 1)
        val files = positional.drop(1)
        val regex = try {
            Regex(pattern, if (ignoreCase) setOf(RegexOption.IGNORE_CASE) else emptySet())
        } catch (e: Exception) {
            return ShellResult("grep: invalid pattern: ${e.message}\n", 2)
        }

        val sb = StringBuilder()
        fun matchText(text: String, prefix: String?) {
            text.trimEnd('\n').lines().forEachIndexed { idx, line ->
                val hit = regex.containsMatchIn(line)
                if (hit != invert) {
                    if (prefix != null) sb.append("$prefix:")
                    if (lineNumbers) sb.append("${idx + 1}:")
                    sb.appendLine(line)
                }
            }
        }

        if (files.isEmpty()) {
            matchText(stdin, null)
        } else {
            val targets = mutableListOf<String>()
            for (f in files) {
                val abs = vfs.normalizePath(cwd, f)
                val node = vfs.resolve(abs)
                if (node is FsNode.Dir && recursive) {
                    collectFiles(abs, node, targets)
                } else {
                    targets.add(abs)
                }
            }
            val showName = targets.size > 1 || recursive
            for (t in targets) {
                val res = vfs.readFile(t)
                if (res.isSuccess) matchText(res.getOrThrow(), if (showName) t else null)
                else sb.appendLine("grep: ${res.exceptionOrNull()?.message}")
            }
        }
        return ShellResult(sb.toString(), if (sb.isEmpty()) 1 else 0)
    }

    private fun runFind(args: List<String>): ShellResult {
        var startPath = "."
        var nameFilter: String? = null
        var i = 0
        while (i < args.size) {
            if (args[i] == "-name" && i + 1 < args.size) {
                nameFilter = args[i + 1]
                i += 2
            } else if (!args[i].startsWith("-")) {
                startPath = args[i]
                i++
            } else {
                i++
            }
        }
        val abs = vfs.normalizePath(cwd, startPath)
        val rootNode = vfs.resolve(abs) ?: return ShellResult("find: '$startPath': No such file or directory\n", 1)
        val nameRegex = nameFilter?.let {
            Regex("^" + Regex.escape(it).replace("\\*", ".*").replace("\\?", ".") + "$")
        }
        val sb = StringBuilder()
        fun walk(path: String, node: FsNode) {
            val base = path.substringAfterLast('/')
            if (nameRegex == null || nameRegex.matches(base)) {
                sb.appendLine(path)
            }
            if (node is FsNode.Dir) {
                for ((k, child) in node.children.entries.sortedBy { it.key }) {
                    val childPath = if (path == "/") "/$k" else "$path/$k"
                    walk(childPath, child)
                }
            }
        }
        walk(abs, rootNode)
        return ShellResult(sb.toString())
    }

    private fun runTree(args: List<String>): ShellResult {
        val showAll = args.any { it == "-a" }
        val target = args.firstOrNull { !it.startsWith("-") } ?: "."
        val abs = vfs.normalizePath(cwd, target)
        val node = vfs.resolve(abs) ?: return ShellResult("tree: '$target': No such file or directory\n", 1)
        val sb = StringBuilder()
        sb.appendLine(abs)
        fun walk(dir: FsNode.Dir, prefix: String, depth: Int) {
            if (depth > 4) return
            val entries = dir.children.entries
                .filter { showAll || !it.key.startsWith(".") }
                .sortedBy { it.key }
            entries.forEachIndexed { idx, (name, child) ->
                val last = idx == entries.lastIndex
                sb.appendLine("$prefix${if (last) "\\-- " else "|-- "}$name${if (child is FsNode.Dir) "/" else ""}")
                if (child is FsNode.Dir) {
                    walk(child, prefix + if (last) "    " else "|   ", depth + 1)
                }
            }
        }
        if (node is FsNode.Dir) walk(node, "", 0)
        return ShellResult(sb.toString())
    }

    private fun runMumps(args: List<String>, isMiis: Boolean): ShellResult {
        if (args.isEmpty()) {
            activeMumps = MumpsSession(vfs, miisMode = isMiis)
            val banner = if (isMiis) {
                "MIIS 1969 Interpretive Mode (ASCII 127 truthiness active). Type H to exit.\n"
            } else {
                "IPv5 MUMPS Interactive Shell (^GLOBALs persist across restarts). Type H to exit.\n"
            }
            return ShellResult(banner)
        }
        val first = args[0]
        val maybePath = vfs.normalizePath(cwd, first)
        val fileNode = vfs.resolve(maybePath)
        val code = if (args.size == 1 && fileNode is FsNode.File) {
            fileNode.content
        } else {
            args.joinToString(" ")
        }
        val session = MumpsSession(vfs, miisMode = isMiis)
        val out = session.runProgram(code)
        return ShellResult(if (out.isNotEmpty() && !out.endsWith("\n")) "$out\n" else out)
    }

    private fun runPs(): ShellResult {
        if (columns < 54) {
            return ShellResult(
                """
                PID  STAT COMMAND
                1    Ss   init-ipv5
                5    S<   ipv5d --octets=5
                42   S    mumps-tree-gardener
                127  D    miis-dread-watchdog
                404  Z    [ipv6-compat] <defunct>
                555  S    pigeon-carrierd
                774  R+   ipv5sh
                """.trimIndent() + "\n"
            )
        }
        return ShellResult(
            """
            PID   STAT  TIME   COMMAND
            1     Ss    0:05   /sbin/init-ipv5
            5     S<    1:21   /usr/sbin/ipv5d --octets=5 --mtu=5555
            42    S     0:19   /usr/sbin/mumps-tree-gardener --persist
            127   D     0:00   /sbin/miis-dread-watchdog
            404   Z     0:00   [ipv6-compat] <defunct>
            555   S     0:49   /usr/sbin/pigeon-carrierd --iface=pigeon0
            774   R+    0:01   /bin/ipv5sh
            """.trimIndent() + "\n"
        )
    }

    private fun runTop(): ShellResult {
        val t = getDeviceTelemetry()
        val pct = getBatteryLevel()?.let { "$it%" } ?: "n/a"
        val freeMb = (t.heapMaxMb - t.heapUsedMb).coerceAtLeast(1)
        if (columns < 52) {
            return ShellResult(
                """
                top - IPv5 OS | up ${t.uptimeFormatted} | batt $pct
                CPU: ${t.cpuCores}c (${t.abi}) | Mem: ${t.heapUsedMb}/${t.heapMaxMb}M
                Swap: 55M PDP-11 core (1M used)

                PID  %CPU  %MEM COMMAND
                5    55.5   4.2 ipv5d
                42    4.2   2.1 mumps-gardener
                555   1.4   0.9 pigeon-carrierd
                127  -1.2   0.1 miis-dread
                774   0.5   1.0 ipv5sh
                """.trimIndent() + "\n"
            )
        }
        return ShellResult(
            """
            top - IPv5 OS 5.0.0 | up ${t.uptimeFormatted} | batt $pct | ${t.cpuCores} cores (${t.abi})
            Mem: ${t.heapMaxMb}M total, ${t.heapUsedMb}M used, ${freeMb}M free
            Swap: 55M PDP-11 core, 1M used

            PID   USER   %CPU   %MEM  COMMAND
            5     root   55.5   4.2   ipv5d
            42    root    4.2   2.1   mumps-tree-gardener
            555   root    1.4   0.9   pigeon-carrierd
            127   root   -1.2   0.1   miis-dread-watchdog
            774   root    0.5   1.0   ipv5sh
            """.trimIndent() + "\n"
        )
    }

    private fun runFree(): ShellResult {
        val t = getDeviceTelemetry()
        val freeMb = (t.heapMaxMb - t.heapUsedMb).coerceAtLeast(1)
        return ShellResult(
            """
                  total   used   free
            Mem:  ${t.heapMaxMb}Mi  ${t.heapUsedMb}Mi  ${freeMb}Mi
            Swap: 55Mi    1Mi    54Mi (core)
            """.trimIndent() + "\n"
        )
    }

    private fun runDf(): ShellResult {
        val usedBytes = vfs.homeUsedBytes()
        val limitBytes = vfs.homeLimitBytes
        val usedStr = vfs.formatSize(usedBytes)
        val limitStr = vfs.formatSize(limitBytes)
        val availStr = vfs.formatSize((limitBytes - usedBytes).coerceAtLeast(0))
        val pct = ((usedBytes.toLong() * 100L) / limitBytes.toLong().coerceAtLeast(1L)).toInt().coerceIn(0, 100)
        if (columns < 56) {
            return ShellResult(
                """
                FS         USED/SIZE  USE% MOUNT
                tmpfs      128K/64M     1% /
                home-store ${"$usedStr/$limitStr".padEnd(10)} ${pct.toString().padStart(3)}% /home
                mumps-tree ${vfs.mumpsGlobals.size}K/55M     1% ^GLOBAL
                /dev/ipv5  5.8E/5.5E  105% /dev/ipv5
                """.trimIndent() + "\n"
            )
        }
        return ShellResult(
            """
            Filesystem     Size   Used   Avail  Use%  Mounted on
            tmpfs          64M    128K   63M     1%   /
            home-store     ${limitStr.padEnd(6)} ${usedStr.padEnd(6)} ${availStr.padEnd(6)} ${pct.toString().padStart(3)}%   /home
            mumps-tree     55M    ${vfs.mumpsGlobals.size}K    55M     1%   ^GLOBAL
            /dev/ipv5      5.5E   5.8E   -0.3E 105%   /dev/ipv5
            """.trimIndent() + "\n"
        )
    }

    private fun runResizeFs(args: List<String>): ShellResult {
        val usedBytes = vfs.homeUsedBytes()
        val minStr = vfs.formatSize(VirtualFs.MIN_HOME_LIMIT_BYTES)
        val maxStr = vfs.formatSize(VirtualFs.MAX_HOME_LIMIT_BYTES)
        if (args.isEmpty()) {
            return ShellResult(
                """
                /home quota : ${vfs.formatSize(vfs.homeLimitBytes)} (${vfs.formatSize(usedBytes)} used)
                allowed     : $minStr .. $maxStr
                host path   : ${getHomeDiskRootPath()}
                usage       : resizefs <size>  (e.g. resizefs 4M, resizefs 64M)
                """.trimIndent() + "\n"
            )
        }
        val raw = args[0].trim().uppercase()
        val bytesLong: Long = when {
            raw.endsWith("MB") -> raw.dropLast(2).toLongOrNull()?.let { it * 1024L * 1024L } ?: -1L
            raw.endsWith("M") -> raw.dropLast(1).toLongOrNull()?.let { it * 1024L * 1024L } ?: -1L
            raw.endsWith("KB") -> raw.dropLast(2).toLongOrNull()?.let { it * 1024L } ?: -1L
            raw.endsWith("K") -> raw.dropLast(1).toLongOrNull()?.let { it * 1024L } ?: -1L
            else -> -1L
        }
        if (bytesLong <= 0L) {
            return ShellResult("resizefs: invalid size '${args[0]}' (use K or M suffix, e.g. 512K, 8M, 64M)\n", 1)
        }
        if (bytesLong < VirtualFs.MIN_HOME_LIMIT_BYTES.toLong() || bytesLong > VirtualFs.MAX_HOME_LIMIT_BYTES.toLong()) {
            return ShellResult("resizefs: size must be between $minStr and $maxStr\n", 1)
        }
        val bytes = bytesLong.toInt()
        if (bytes < usedBytes) {
            return ShellResult("resizefs: cannot shrink below current /home usage (${vfs.formatSize(usedBytes)})\n", 1)
        }
        vfs.homeLimitBytes = bytes
        vfs.persistState()
        return ShellResult("Resized /home quota to ${vfs.formatSize(bytes)} (backed by ${getHomeDiskRootPath()}).\n")
    }

    private fun runNeofetch(): ShellResult {
        val t = getDeviceTelemetry()
        val v5 = ipv5Provider()
        val batt = getBatteryLevel()?.let { "$it%" } ?: "n/a"
        if (columns < 64) {
            return ShellResult(
                """
                 ___ ____        ____
                |_ _|  _ \__   _| ___|
                 | || |_) \ \ / /___ \
                 | ||  __/ \ V / ___) |
                |___|_|     \_/ |____/
                [5-OCTET CERTIFIED]

                root@ipv5-os
                ------------
                OS: IPv5 OS 5.0.0 (MIIS-Chaos)
                Host: ${t.model}
                Kernel: 5.0.0-pdp11 (${t.osVersion})
                CPU: ${t.cpuCores} cores (${t.abi})
                Display: ${t.screenResolution} @ ${t.refreshRateHz}Hz
                Memory: ${t.heapUsedMb}MiB / ${t.heapMaxMb}MiB
                Battery: $batt (${t.chargingSource})
                IPv5: ${v5.octets.joinToString(".")}
                Shell: ipv5sh 0.5 | Globals: ${vfs.mumpsGlobals.size}
                """.trimIndent() + "\n"
            )
        }
        return ShellResult(
            """
             ___ ____        ____
            |_ _|  _ \__   _| ___|   root@ipv5-os
             | || |_) \ \ / /___ \   -------------
             | ||  __/ \ V / ___) |  OS: IPv5 OS 5.0.0 (MIIS-Chaos)
            |___|_|     \_/ |____/   Host: ${t.model}
                                     Kernel: 5.0.0-pdp11 (${t.osVersion})
             [5-OCTET CERTIFIED]     CPU: ${t.cpuCores} cores (${t.abi})
                                     Display: ${t.screenResolution} @ ${t.refreshRateHz}Hz
                                     Memory: ${t.heapUsedMb}MiB / ${t.heapMaxMb}MiB
                                     Battery: $batt (${t.chargingSource})
                                     IPv5: ${v5.octets.joinToString(".")}
                                     Shell: ipv5sh 0.5 | Globals: ${vfs.mumpsGlobals.size}
            """.trimIndent() + "\n"
        )
    }

    private fun runSystemctl(args: List<String>): ShellResult {
        val action = args.firstOrNull()?.lowercase() ?: "status"
        val svc = args.getOrNull(1)
        return when (action) {
            "status", "list-units" -> {
                if (svc == null) {
                    val out = serviceStates.entries.joinToString("\n") { (k, v) ->
                        "  ${k.padEnd(22)} $v"
                    }
                    ShellResult("IPv5 OS service units:\n$out\n")
                } else {
                    val st = serviceStates[svc]
                        ?: return ShellResult("Unit $svc.service could not be found.\n", 4)
                    ShellResult(
                        """
                        * $svc.service - IPv5 OS daemon
                           Loaded: loaded (/etc/ipv5/$svc.service)
                           Active: $st
                        """.trimIndent() + "\n"
                    )
                }
            }
            "restart", "start" -> {
                if (svc == null) return ShellResult("usage: systemctl $action <service>\n", 1)
                if (!serviceStates.containsKey(svc)) {
                    return ShellResult("Failed to $action $svc.service: Unit not found.\n", 5)
                }
                serviceStates[svc] = if (svc == "coffee-daemon") "active (brewing)" else "active (running)"
                ShellResult("Restarted $svc.service -> ${serviceStates[svc]}\n")
            }
            "stop" -> {
                if (svc == null) return ShellResult("usage: systemctl stop <service>\n", 1)
                if (!serviceStates.containsKey(svc)) {
                    return ShellResult("Unit $svc.service not found.\n", 5)
                }
                serviceStates[svc] = "inactive (dead)"
                ShellResult("Stopped $svc.service.\n")
            }
            else -> ShellResult("usage: systemctl [status|start|stop|restart] [service]\n", 1)
        }
    }

    private suspend fun runApt(args: List<String>): ShellResult {
        val sub = args.firstOrNull()?.lowercase() ?: return ShellResult("usage: apt [update|install <pkg>]\n")
        return when (sub) {
            "update" -> {
                delay(150)
                ShellResult(
                    """
                    Hit:1 http://archive.ipv5.notipv6.net chaos InRelease
                    Get:2 http://mgh-basement.ipv5/miis 1969/main Packages [5,555 B]
                    Reading package lists... Done
                    55 packages can be downgraded to IPv5.
                    """.trimIndent() + "\n"
                )
            }
            "install" -> {
                val pkg = args.getOrNull(1) ?: return ShellResult("usage: apt install <package>\n", 1)
                delay(180)
                ShellResult(
                    """
                    Reading package lists... Done
                    The following NEW packages will be installed:
                      $pkg libflux-capacitor5 libc5-quantum
                    Unpacking $pkg (5.0.0-chaos)...
                    Setting up $pkg -> routed to /dev/null (virtual install complete).
                    """.trimIndent() + "\n"
                )
            }
            else -> ShellResult("apt: unknown command '$sub' (try update or install)\n", 1)
        }
    }

    private suspend fun runSsh(args: List<String>): ShellResult {
        val target = args.firstOrNull { !it.startsWith("-") } ?: return ShellResult("usage: ssh <host>\n", 1)
        val clean = target.substringAfter('@').lowercase()
        delay(180)
        return when (clean) {
            "pdp11", "pdp11.mgh.ipv5", "10.5.0.0.11" -> ShellResult(
                """
                Connected to PDP-11/70 (MGH Basement, 10.5.0.0.11).
                MIIS-NET SESSION BANNER:
                  REGISTER 077400: 0x09 (ERROR + SMOKE)
                  NOTE FROM NIGHT SHIFT: check /var/spool/miis/.field_notes
                Connection closed by remote host (coffee pot empty).
                """.trimIndent() + "\n"
            )
            "localhost", "127.0.0.1", "127.0.0.0.1" -> ShellResult(
                "ssh: you are already here. Stop talking to yourself over TCP.\n"
            )
            else -> ShellResult(
                "ssh: connect to host $target port 22: quantum 5-octet handshake rejected (remote host is still stuck on IPv4/IPv6).\n",
                255
            )
        }
    }

    private suspend fun runSudo(args: List<String>, stdin: String): ShellResult {
        if (args.isEmpty()) return ShellResult("usage: sudo <command>\n", 1)
        val joined = args.joinToString(" ").lowercase()
        if (joined == "make me a sandwich") {
            return ShellResult("Okay.\n")
        }
        if (args.first().equals("please", ignoreCase = true) && args.size > 1) {
            return runBuiltin(args[1], args.drop(2), stdin)
        }
        return ShellResult("root is not in the sudoers file. This incident will be reported to the Chaos Foundation.\n(hint: try saying please)\n", 1)
    }

    private fun pickFortune(): String {
        val quotes = listOf(
            "Before silicon, there was the Maybe-Bit.",
            "MIIS executes so fast it finishes before you hit Enter.",
            "In 1974, MIIS-Net packet octet 3 was usually just the letter Q.",
            "Register 077400 Bit 3: Smoke Detected (Feature).",
            "IPv5: five octets, zero standards body approval.",
            "MUMPS evaluates 1+2*3 as 9 and refuses to apologize.",
            "RFC 1149 packet dispatched via pigeon. ETA: 4 hours.",
            "BGP roulette: advertising 127.0.0.1/8 to AS1.",
            "Routing all traffic to /dev/null. Highly secure.",
            "We will not find the data. The data will find us. - Dr. Barnett, 1967"
        )
        return quotes.random()
    }

    private fun renderFiveLeggedCow(msg: String): String {
        val maxBubble = (columns - 6).coerceIn(16, 44)
        val wrapped = wrapParagraph(msg.replace('\n', ' '), maxBubble)
        val width = wrapped.maxOfOrNull { it.length } ?: 1
        val top = " " + "-".repeat(width + 2)
        val bot = " " + "-".repeat(width + 2)
        val body = if (wrapped.size == 1) {
            "< ${wrapped[0].padEnd(width)} >"
        } else {
            wrapped.mapIndexed { idx, line ->
                val (l, r) = when (idx) {
                    0 -> "/" to "\\"
                    wrapped.lastIndex -> "\\" to "/"
                    else -> "|" to "|"
                }
                "$l ${line.padEnd(width)} $r"
            }.joinToString("\n")
        }
        return "$top\n$body\n$bot\n" +
            """
                    \   ^__^
                     \  (oo)\_______
                        (__)\       )\/\
                            ||----w |
                            || ||  ||
            """.trimIndent() + "\n"
    }

    private fun renderPacketTrain(): String {
        return """
              ====        ________                ___________
          _D _|  |_______/        \__I_I_____===__|_________|
           |(_)---  |   H\________/ |   |        =|___ ___|
           /     |  |   H  |  |     |   |         ||_| |_||
          |      |  |   H  |__--------------------| [___] |
          | ________|___H__/__|_____/[][]~\_______|       |
          |/ |   |-----------I_____I [][] []  D   |=======|__
        __/ =| o |=-~~\  /~~\  /~~\  /~~\ ____Y___________|__
         |/-=|___|=    ||    ||    ||    |_____/~\___/
          \_/      \O=====O=====O=====O_/      \_/
        You typed 'sl' instead of 'ls'. A 5-octet freight train passes by.
        """.trimIndent() + "\n"
    }

    private fun renderHelp(topic: String?): String {
        if (topic != null) return ManPages.render(listOf(topic), columns)
        val w = (columns - 2).coerceAtLeast(28)
        val files = listOf(
            "ls", "cd", "pwd", "cat", "touch", "mkdir", "rm", "cp", "mv",
            "chmod", "echo", "head", "tail", "wc", "grep", "find", "tree",
            "sort", "uniq", "rev", "tr", "nano", "edit", "vim", "vi", "view",
            "sh", "clip"
        )
        val net = listOf(
            "dig", "nslookup", "ip", "ifconfig", "ping", "curl",
            "whois", "traceroute", "ss", "ipv5"
        )
        val mumps = listOf("mumps", "miis")
        val sys = listOf(
            "uname", "whoami", "uptime", "date", "dmesg", "ps", "top",
            "free", "df", "resizefs", "neofetch", "systemctl", "apt", "ssh", "crontab",
            "sudo", "man", "fortune", "cowsay", "sl", "env", "export",
            "alias", "history", "theme", "fontsize", "clear", "reboot"
        )

        fun formatSection(title: String, items: List<String>): String {
            val sb = StringBuilder()
            sb.appendLine("$title:")
            var line = "  "
            for (item in items) {
                val next = if (line == "  ") "$line$item" else "$line  $item"
                if (next.length > w && line != "  ") {
                    sb.appendLine(line)
                    line = "  $item"
                } else {
                    line = next
                }
            }
            if (line != "  ") sb.appendLine(line)
            return sb.toString()
        }

        return buildString {
            appendLine("IPv5 OS Shell (${columns} cols)")
            appendLine()
            append(formatSection("Files & Text", files))
            appendLine()
            append(formatSection("Networking (real + IPv5)", net))
            appendLine()
            append(formatSection("MUMPS / MIIS", mumps))
            appendLine()
            append(formatSection("System & Extras", sys))
            appendLine()
            wrapParagraph("Supports pipes (|), redirects (> >>), &&, ;, ~/.ipv5rc, and persistent /home + ^GLOBAL trees.", w)
                .forEach { appendLine(it) }
            wrapParagraph("Run 'man <cmd>' for usage details, or 'fontsize <10..20>' to adjust width.", w)
                .forEach { appendLine(it) }
        }
    }

    private fun wrapParagraph(text: String, maxWidth: Int): List<String> {
        val width = maxWidth.coerceAtLeast(16)
        val words = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return listOf("")
        val lines = mutableListOf<String>()
        var curr = StringBuilder()
        for (word in words) {
            if (curr.isEmpty()) {
                curr.append(word)
            } else if (curr.length + 1 + word.length <= width) {
                curr.append(' ').append(word)
            } else {
                lines.add(curr.toString())
                curr = StringBuilder(word)
            }
        }
        if (curr.isNotEmpty()) lines.add(curr.toString())
        return lines
    }

    fun tabComplete(input: String): String {
        if (activeMumps != null) return input
        val lastSpace = input.lastIndexOf(' ')
        if (lastSpace == -1) {
            val matches = allCommands.filter { it.startsWith(input) }
            return if (matches.size == 1) "${matches[0]} " else longestCommonPrefix(matches).ifEmpty { input }
        }
        val prefix = input.substring(0, lastSpace + 1)
        val token = input.substring(lastSpace + 1)
        val dirPart = if ('/' in token) token.substringBeforeLast('/') else ""
        val leafPart = if ('/' in token) token.substringAfterLast('/') else token
        val searchDirPath = when {
            token.startsWith("~/") -> vfs.normalizePath("/home", dirPart.removePrefix("~").trimStart('/'))
            token.startsWith("/") -> dirPart.ifEmpty { "/" }
            dirPart.isNotEmpty() -> vfs.normalizePath(cwd, dirPart)
            else -> cwd
        }
        val dirNode = vfs.resolve(searchDirPath) as? FsNode.Dir ?: return input
        val matches = dirNode.children.keys.filter { it.startsWith(leafPart) }.sorted()
        if (matches.isEmpty()) return input
        val chosen = if (matches.size == 1) {
            val suffix = if (dirNode.children[matches[0]] is FsNode.Dir) "/" else " "
            matches[0] + suffix
        } else {
            longestCommonPrefix(matches)
        }
        val rebuilt = when {
            token.startsWith("/") && dirPart.isEmpty() -> "/$chosen"
            dirPart.isNotEmpty() -> "$dirPart/$chosen"
            else -> chosen
        }
        return prefix + rebuilt
    }

    private fun longestCommonPrefix(list: List<String>): String {
        if (list.isEmpty()) return ""
        var prefix = list[0]
        for (s in list.drop(1)) {
            while (!s.startsWith(prefix) && prefix.isNotEmpty()) {
                prefix = prefix.dropLast(1)
            }
        }
        return prefix
    }

    private fun readArgsOrStdin(files: List<String>, stdin: String): String {
        if (files.isEmpty()) return stdin
        return files.joinToString("") { f ->
            vfs.readFile(vfs.normalizePath(cwd, f)).getOrDefault("")
        }
    }

    private fun collectFiles(path: String, dir: FsNode.Dir, out: MutableList<String>) {
        for ((k, v) in dir.children.entries.sortedBy { it.key }) {
            val p = if (path == "/") "/$k" else "$path/$k"
            when (v) {
                is FsNode.Dir -> collectFiles(p, v, out)
                else -> out.add(p)
            }
        }
    }

    private fun splitControlOps(line: String): List<Pair<String, String>> {
        val result = mutableListOf<Pair<String, String>>()
        var inS = false
        var inD = false
        var start = 0
        var prevOp = ""
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                c == '\'' && !inD -> inS = !inS
                c == '"' && !inS -> inD = !inD
                !inS && !inD && c == ';' -> {
                    result.add(prevOp to line.substring(start, i))
                    prevOp = ";"
                    start = i + 1
                }
                !inS && !inD && c == '&' && i + 1 < line.length && line[i + 1] == '&' -> {
                    result.add(prevOp to line.substring(start, i))
                    prevOp = "&&"
                    start = i + 2
                    i++
                }
            }
            i++
        }
        result.add(prevOp to line.substring(start))
        return result
    }

    private fun splitTopLevel(line: String, sep: Char): List<String> {
        val out = mutableListOf<String>()
        var inS = false
        var inD = false
        var start = 0
        for (i in line.indices) {
            val c = line[i]
            when {
                c == '\'' && !inD -> inS = !inS
                c == '"' && !inS -> inD = !inD
                c == sep && !inS && !inD -> {
                    out.add(line.substring(start, i))
                    start = i + 1
                }
            }
        }
        out.add(line.substring(start))
        return out
    }

    private fun extractRedirect(s: String): Triple<String, String?, Boolean> {
        var inS = false
        var inD = false
        for (i in s.indices) {
            val c = s[i]
            when {
                c == '\'' && !inD -> inS = !inS
                c == '"' && !inS -> inD = !inD
                c == '>' && !inS && !inD -> {
                    val append = i + 1 < s.length && s[i + 1] == '>'
                    val cmdPart = s.substring(0, i).trim()
                    val filePart = s.substring(if (append) i + 2 else i + 1).trim()
                        .removeSurrounding("\"").removeSurrounding("'")
                    return Triple(cmdPart, filePart.ifEmpty { null }, append)
                }
            }
        }
        return Triple(s, null, false)
    }

    private fun tokenizeAndExpand(s: String): List<String> {
        val out = mutableListOf<String>()
        val cur = StringBuilder()
        var inS = false
        var inD = false
        var hasToken = false
        var i = 0
        while (i < s.length) {
            val c = s[i]
            when {
                c == '\\' && !inS && i + 1 < s.length -> {
                    cur.append(s[i + 1])
                    hasToken = true
                    i += 2
                    continue
                }
                c == '\'' && !inD -> {
                    inS = !inS
                    hasToken = true
                }
                c == '"' && !inS -> {
                    inD = !inD
                    hasToken = true
                }
                c == '$' && !inS -> {
                    var end = i + 1
                    while (end < s.length && (s[end].isLetterOrDigit() || s[end] == '_')) end++
                    if (end > i + 1) {
                        val name = s.substring(i + 1, end)
                        cur.append(env[name] ?: s.substring(i, end))
                        hasToken = true
                        i = end
                        continue
                    } else {
                        cur.append('$')
                        hasToken = true
                    }
                }
                c.isWhitespace() && !inS && !inD -> {
                    if (hasToken) {
                        out.add(cur.toString())
                        cur.clear()
                        hasToken = false
                    }
                }
                else -> {
                    cur.append(c)
                    hasToken = true
                }
            }
            i++
        }
        if (hasToken) out.add(cur.toString())
        return out
    }
}
