package net.notipv6.ipv5.os

import net.notipv6.ipv5.IPv5Address
import net.notipv6.ipv5.currentTimeMillis
import kotlin.math.floor
import kotlin.random.Random

class MumpsSession(
    private val vfs: VirtualFs,
    val miisMode: Boolean = false
) {
    val locals: MutableMap<String, String> = linkedMapOf()
    var testFlag: Boolean = true
    var halted: Boolean = false

    fun runProgram(code: String): String {
        val out = StringBuilder()
        halted = false
        var globalsDirty = false
        val lines = code.lines()
        for (rawLine in lines) {
            if (halted) break
            val stripped = stripComment(rawLine).trim()
            if (stripped.isEmpty()) continue
            try {
                if (execLine(stripped, out, depth = 0)) {
                    globalsDirty = true
                }
            } catch (e: Exception) {
                out.appendLine("%MUMPS-E-ERR: ${e.message ?: "syntax error"}")
            }
        }
        if (globalsDirty) vfs.persistState()
        return out.toString()
    }

    private fun stripComment(line: String): String {
        var inQuote = false
        for (i in line.indices) {
            val ch = line[i]
            if (ch == '"') inQuote = !inQuote
            else if (ch == ';' && !inQuote) return line.substring(0, i)
        }
        return line
    }

    // Returns true if globals were modified
    private fun execLine(line: String, out: StringBuilder, depth: Int): Boolean {
        if (depth > 8) {
            out.appendLine("%MUMPS-E-STACK: recursion limit reached")
            return false
        }
        var dirty = false
        var pos = 0
        val n = line.length

        while (pos < n && !halted) {
            while (pos < n && line[pos].isWhitespace()) pos++
            if (pos >= n) break

            val cmdStart = pos
            while (pos < n && line[pos].isLetter()) pos++
            val cmd = line.substring(cmdStart, pos).uppercase()
            if (cmd.isEmpty()) break

            // Optional postconditional :expr
            var runCmd = true
            if (pos < n && line[pos] == ':') {
                pos++
                val condStart = pos
                pos = scanTokenEnd(line, pos)
                val condExpr = line.substring(condStart, pos)
                runCmd = isTruthy(evalExpr(condExpr))
            }

            // Skip single/multiple spaces after command
            val hadSpace = pos < n && line[pos].isWhitespace()
            while (pos < n && line[pos].isWhitespace()) pos++

            // Commands that consume the rest of the line
            when (cmd) {
                "F", "FOR" -> {
                    val specEnd = scanTokenEnd(line, pos)
                    val spec = line.substring(pos, specEnd)
                    val body = if (specEnd < n) line.substring(specEnd).trim() else ""
                    if (runCmd) {
                        if (execFor(spec, body, out, depth + 1)) dirty = true
                    }
                    return dirty
                }
                "I", "IF" -> {
                    val argEnd = scanTokenEnd(line, pos)
                    val arg = if (hadSpace && pos < argEnd) line.substring(pos, argEnd) else ""
                    val rest = if (argEnd < n) line.substring(argEnd).trim() else ""
                    if (runCmd) {
                        val cond = if (arg.isEmpty()) testFlag else isTruthy(evalExpr(arg))
                        testFlag = cond
                        if (cond) {
                            if (miisMode && Random.nextInt(3) == 0) {
                                out.appendLine("[MIIS-127] TRUE evaluated; resisting existential urge to self-delete.")
                            }
                            if (rest.isNotEmpty()) {
                                if (execLine(rest, out, depth + 1)) dirty = true
                            }
                        }
                    }
                    return dirty
                }
                "E", "ELSE" -> {
                    val rest = line.substring(pos).trim()
                    if (runCmd && !testFlag && rest.isNotEmpty()) {
                        if (execLine(rest, out, depth + 1)) dirty = true
                    }
                    return dirty
                }
                "H", "HALT", "Q", "QUIT" -> {
                    if (runCmd) halted = true
                    return dirty
                }
            }

            val arg = if (cmd == "VIB") {
                ""
            } else if (hadSpace && pos < n) {
                val end = scanTokenEnd(line, pos)
                val candidate = line.substring(pos, end)
                if (cmd in setOf("ZW", "ZWRITE", "K", "KILL") && isCommandKeyword(candidate) && !candidate.startsWith("^")) {
                    ""
                } else {
                    pos = end
                    candidate
                }
            } else {
                ""
            }

            if (!runCmd) continue

            when (cmd) {
                "S", "SET" -> {
                    for (assign in splitTopLevel(arg, ',')) {
                        val eqIdx = findTopLevelChar(assign, '=')
                        if (eqIdx <= 0) continue
                        val lhs = assign.substring(0, eqIdx).trim()
                        val rhs = assign.substring(eqIdx + 1).trim()
                        val value = evalExpr(rhs)
                        if (setVar(lhs, value)) dirty = true
                    }
                }
                "W", "WRITE" -> {
                    for (item in splitTopLevel(arg, ',')) {
                        val t = item.trim()
                        when (t) {
                            "!" -> out.append('\n')
                            "#" -> out.appendLine("--- PAGE FEED ---")
                            "" -> Unit
                            else -> out.append(evalExpr(t))
                        }
                    }
                }
                "K", "KILL" -> {
                    if (arg.isBlank()) {
                        locals.clear()
                    } else {
                        for (target in splitTopLevel(arg, ',')) {
                            if (killVar(target.trim())) dirty = true
                        }
                    }
                }
                "ZW", "ZWRITE" -> {
                    if (arg.isBlank()) {
                        if (locals.isEmpty()) {
                            out.appendLine("(no local variables)")
                        } else {
                            locals.entries.sortedBy { it.key }.forEach { (k, v) ->
                                out.appendLine("$k=\"$v\"")
                            }
                        }
                    } else {
                        val key = normalizeVarKey(arg.trim())
                        if (key.startsWith("^")) {
                            val matches = vfs.mumpsGlobals.entries
                                .filter { matchesPrefix(it.key, key) }
                                .sortedBy { it.key }
                            if (matches.isEmpty()) {
                                out.appendLine("(global $key is empty)")
                            } else {
                                matches.forEach { (k, v) -> out.appendLine("$k=\"$v\"") }
                            }
                        } else {
                            val matches = locals.entries
                                .filter { matchesPrefix(it.key, key) }
                                .sortedBy { it.key }
                            if (matches.isEmpty()) {
                                out.appendLine("($key is undefined)")
                            } else {
                                matches.forEach { (k, v) -> out.appendLine("$k=\"$v\"") }
                            }
                        }
                    }
                }
                "X", "XEC", "XECUTE" -> {
                    val codeStr = evalExpr(arg)
                    if (codeStr.isNotBlank()) {
                        if (execLine(codeStr, out, depth + 1)) dirty = true
                    }
                }
                "VIB" -> {
                    val vibe = vfs.readFile("/proc/vibe").getOrDefault("CPU_CLOCK_MODE: ambient jazz\n")
                    out.appendLine("[MIIS-VIB] CPU clock synchronized:")
                    vibe.trim().lines().forEach { out.appendLine("  $it") }
                }
                "GLO" -> {
                    val target = arg.trim().ifEmpty { "ENTANGLED" }
                    val addr = IPv5Address.generateQuantum().toString()
                    setVar(target, addr)
                    vfs.mumpsGlobals["^ENTANGLED(\"$target\")"] = addr
                    dirty = true
                    out.appendLine("[MIIS-GLO] $target entangled -> $addr")
                }
                "SMR" -> {
                    val txt = if (arg.isBlank()) "IPV5" else evalExpr(arg)
                    val smeared = txt.toList().joinToString("  .  ")
                    out.appendLine("[MIIS-SMR] CYL 00..04: $smeared")
                }
                else -> {
                    out.appendLine("%MUMPS-E-CMD: unknown command '$cmd'")
                }
            }
        }
        return dirty
    }

    private fun execFor(spec: String, body: String, out: StringBuilder, depth: Int): Boolean {
        var dirty = false
        val eqIdx = findTopLevelChar(spec, '=')
        if (eqIdx <= 0) return false
        val varName = spec.substring(0, eqIdx).trim()
        val rhs = spec.substring(eqIdx + 1).trim()
        val parts = splitTopLevel(rhs, ':')
        val start = toNum(evalExpr(parts.getOrElse(0) { "1" }))
        val step = toNum(evalExpr(parts.getOrElse(1) { "1" }))
        val end = if (parts.size >= 3) toNum(evalExpr(parts[2])) else start

        if (step == 0.0) return false
        var curr = start
        var iter = 0
        val maxIter = 500
        while (iter < maxIter && !halted && ((step > 0 && curr <= end + 1e-9) || (step < 0 && curr >= end - 1e-9))) {
            setVar(varName, formatNum(curr))
            if (body.isNotEmpty()) {
                if (execLine(body, out, depth)) dirty = true
            }
            curr += step
            iter++
        }
        return dirty
    }

    private fun setVar(rawName: String, value: String): Boolean {
        val key = normalizeVarKey(rawName)
        return if (key.startsWith("^")) {
            vfs.mumpsGlobals[key] = value
            true
        } else {
            locals[key] = value
            false
        }
    }

    private fun killVar(rawName: String): Boolean {
        val key = normalizeVarKey(rawName)
        return if (key.startsWith("^")) {
            val toRemove = vfs.mumpsGlobals.keys.filter { matchesPrefix(it, key) }
            toRemove.forEach { vfs.mumpsGlobals.remove(it) }
            toRemove.isNotEmpty()
        } else {
            val toRemove = locals.keys.filter { matchesPrefix(it, key) }
            toRemove.forEach { locals.remove(it) }
            false
        }
    }

    private fun getVar(rawName: String): String {
        val key = normalizeVarKey(rawName)
        return if (key.startsWith("^")) {
            vfs.mumpsGlobals[key] ?: ""
        } else {
            locals[key] ?: ""
        }
    }

    private fun matchesPrefix(fullKey: String, prefix: String): Boolean {
        if (fullKey == prefix) return true
        if (prefix.endsWith(")")) {
            val stem = prefix.dropLast(1)
            return fullKey.startsWith("$stem,")
        }
        return fullKey.startsWith("$prefix(")
    }

    private fun normalizeVarKey(raw: String): String {
        val trimmed = raw.trim()
        val parenIdx = trimmed.indexOf('(')
        if (parenIdx == -1 || !trimmed.endsWith(")")) {
            return trimmed.uppercase()
        }
        val base = trimmed.substring(0, parenIdx).uppercase()
        val inner = trimmed.substring(parenIdx + 1, trimmed.length - 1)
        val subs = splitTopLevel(inner, ',').map { subExpr ->
            val v = evalExpr(subExpr)
            val asNum = v.toDoubleOrNull()
            val isCanonicalNum = asNum != null && (v == "0" || !v.startsWith("0") || v.startsWith("0."))
            if (isCanonicalNum) {
                formatNum(asNum!!)
            } else {
                "\"$v\""
            }
        }
        return "$base(${subs.joinToString(",")})"
    }

    // Strict left-to-right MUMPS expression evaluator
    fun evalExpr(raw: String): String {
        val expr = raw.trim()
        if (expr.isEmpty()) return ""
        val tokens = tokenizeExpr(expr)
        if (tokens.isEmpty()) return ""

        var idx = 0
        fun parseAtom(): String {
            if (idx >= tokens.size) return ""
            val tok = tokens[idx++]
            return when (tok) {
                "'" -> if (isTruthy(parseAtom())) "0" else "1"
                "-" -> formatNum(-toNum(parseAtom()))
                "+" -> formatNum(toNum(parseAtom()))
                "(" -> {
                    var depth = 1
                    val sub = mutableListOf<String>()
                    while (idx < tokens.size && depth > 0) {
                        val t = tokens[idx++]
                        when (t) {
                            "(" -> { depth++; sub.add(t) }
                            ")" -> { depth--; if (depth > 0) sub.add(t) }
                            else -> sub.add(t)
                        }
                    }
                    evalExpr(sub.joinToString(""))
                }
                else -> evalAtom(tok)
            }
        }

        var acc = parseAtom()
        while (idx < tokens.size) {
            val op = tokens[idx++]
            val rhs = parseAtom()
            acc = when (op) {
                "+" -> formatNum(toNum(acc) + toNum(rhs))
                "-" -> formatNum(toNum(acc) - toNum(rhs))
                "*" -> formatNum(toNum(acc) * toNum(rhs))
                "/" -> {
                    val d = toNum(rhs)
                    if (d == 0.0) "INF" else formatNum(toNum(acc) / d)
                }
                "\\" -> {
                    val d = toNum(rhs)
                    if (d == 0.0) "0" else floor(toNum(acc) / d).toLong().toString()
                }
                "#" -> {
                    val d = toNum(rhs)
                    if (d == 0.0) "0" else formatNum(toNum(acc) % d)
                }
                "_" -> acc + rhs
                "=" -> if (acc == rhs) "1" else "0"
                "'=" -> if (acc != rhs) "1" else "0"
                "<" -> if (toNum(acc) < toNum(rhs)) "1" else "0"
                ">" -> if (toNum(acc) > toNum(rhs)) "1" else "0"
                "'<" -> if (toNum(acc) >= toNum(rhs)) "1" else "0"
                "'>" -> if (toNum(acc) <= toNum(rhs)) "1" else "0"
                "&" -> if (isTruthy(acc) && isTruthy(rhs)) "1" else "0"
                "!" -> if (isTruthy(acc) || isTruthy(rhs)) "1" else "0"
                else -> acc
            }
        }
        return acc
    }

    private fun evalAtom(tok: String): String {
        if (tok.startsWith("\"") && tok.endsWith("\"") && tok.length >= 2) {
            return tok.substring(1, tok.length - 1).replace("\"\"", "\"")
        }
        if (tok.first().isDigit() || (tok.startsWith(".") && tok.length > 1 && tok[1].isDigit())) {
            return tok
        }
        if (tok.startsWith("$")) {
            return evalIntrinsic(tok)
        }
        return getVar(tok)
    }

    private fun evalIntrinsic(tok: String): String {
        val paren = tok.indexOf('(')
        if (paren == -1) {
            return when (tok.uppercase()) {
                "\$H", "\$HOROLOG" -> {
                    val nowSec = currentTimeMillis() / 1000L
                    val mumpsEpochDays = 47117L + (nowSec / 86400L)
                    val secOfDay = nowSec % 86400L
                    "$mumpsEpochDays,$secOfDay"
                }
                "\$T", "\$TEST" -> if (testFlag) "1" else "0"
                "\$J", "\$JOB" -> "555"
                else -> ""
            }
        }
        val fn = tok.substring(0, paren).uppercase()
        val inner = tok.substring(paren + 1, tok.length - 1)
        val args = splitTopLevel(inner, ',')
        return when (fn) {
            "\$L", "\$LENGTH" -> {
                val s = evalExpr(args.getOrElse(0) { "" })
                if (args.size >= 2) {
                    val delim = evalExpr(args[1])
                    if (delim.isEmpty()) "0" else s.split(delim).size.toString()
                } else {
                    s.length.toString()
                }
            }
            "\$E", "\$EXTRACT" -> {
                val s = evalExpr(args.getOrElse(0) { "" })
                val from = (toNum(evalExpr(args.getOrElse(1) { "1" })).toInt() - 1).coerceAtLeast(0)
                val to = if (args.size >= 3) toNum(evalExpr(args[2])).toInt() else (from + 1)
                if (from >= s.length || to <= from) "" else s.substring(from, to.coerceAtMost(s.length))
            }
            "\$P", "\$PIECE" -> {
                val s = evalExpr(args.getOrElse(0) { "" })
                val delim = evalExpr(args.getOrElse(1) { " " })
                val piece = toNum(evalExpr(args.getOrElse(2) { "1" })).toInt()
                val parts = if (delim.isEmpty()) listOf(s) else s.split(delim)
                parts.getOrElse(piece - 1) { "" }
            }
            "\$R", "\$RANDOM" -> {
                val bound = toNum(evalExpr(args.getOrElse(0) { "10" })).toInt().coerceAtLeast(1)
                Random.nextInt(bound).toString()
            }
            "\$D", "\$DATA" -> {
                val key = normalizeVarKey(args.getOrElse(0) { "" })
                val map = if (key.startsWith("^")) vfs.mumpsGlobals else locals
                val exact = map.containsKey(key)
                val hasKids = map.keys.any { it != key && matchesPrefix(it, key) }
                when {
                    exact && hasKids -> "11"
                    exact -> "1"
                    hasKids -> "10"
                    else -> "0"
                }
            }
            "\$O", "\$ORDER" -> {
                val rawTarget = args.getOrElse(0) { "" }.trim()
                val pIdx = rawTarget.indexOf('(')
                if (pIdx == -1 || !rawTarget.endsWith(")")) return ""
                val base = rawTarget.substring(0, pIdx).uppercase()
                val subs = splitTopLevel(rawTarget.substring(pIdx + 1, rawTarget.length - 1), ',')
                    .map { evalExpr(it) }
                if (subs.isEmpty()) return ""
                val lastSub = subs.last()
                val prefixSubs = subs.dropLast(1)
                val map = if (base.startsWith("^")) vfs.mumpsGlobals else locals
                val candidates = map.keys.mapNotNull { k ->
                    if (!k.startsWith("$base(") || !k.endsWith(")")) return@mapNotNull null
                    val kSubs = splitTopLevel(k.substring(base.length + 1, k.length - 1), ',')
                        .map { it.trim().removeSurrounding("\"") }
                    if (kSubs.size < subs.size) return@mapNotNull null
                    if (kSubs.take(prefixSubs.size) != prefixSubs) return@mapNotNull null
                    kSubs[prefixSubs.size]
                }.distinct().sorted()
                if (lastSub.isEmpty()) candidates.firstOrNull() ?: ""
                else candidates.firstOrNull { it > lastSub } ?: ""
            }
            else -> ""
        }
    }

    private fun tokenizeExpr(expr: String): List<String> {
        val out = mutableListOf<String>()
        var i = 0
        val n = expr.length
        while (i < n) {
            val ch = expr[i]
            when {
                ch.isWhitespace() -> i++
                ch == '"' -> {
                    val start = i++
                    while (i < n) {
                        if (expr[i] == '"') {
                            if (i + 1 < n && expr[i + 1] == '"') i += 2
                            else { i++; break }
                        } else i++
                    }
                    out.add(expr.substring(start, i))
                }
                ch == '\'' && i + 1 < n && expr[i + 1] in setOf('=', '<', '>') -> {
                    out.add(expr.substring(i, i + 2))
                    i += 2
                }
                ch in setOf('+', '-', '*', '/', '\\', '#', '_', '=', '<', '>', '&', '!', '\'', '(', ')') -> {
                    out.add(ch.toString())
                    i++
                }
                else -> {
                    val start = i
                    var parenDepth = 0
                    var inQ = false
                    while (i < n) {
                        val c = expr[i]
                        if (c == '"') {
                            inQ = !inQ
                            i++
                            continue
                        }
                        if (!inQ) {
                            if (c == '(') {
                                parenDepth++
                                i++
                                continue
                            }
                            if (c == ')') {
                                if (parenDepth > 0) {
                                    parenDepth--
                                    i++
                                    if (parenDepth == 0) break
                                    continue
                                } else break
                            }
                            if (parenDepth == 0 && (c.isWhitespace() || c in setOf('+', '-', '*', '/', '\\', '#', '_', '=', '<', '>', '&', '!', '\''))) {
                                break
                            }
                        }
                        i++
                    }
                    out.add(expr.substring(start, i))
                }
            }
        }
        return out
    }

    private fun scanTokenEnd(line: String, start: Int): Int {
        var i = start
        var inQ = false
        var paren = 0
        while (i < line.length) {
            val c = line[i]
            if (c == '"') {
                inQ = !inQ
            } else if (!inQ) {
                if (c == '(') paren++
                else if (c == ')' && paren > 0) paren--
                else if (c.isWhitespace() && paren == 0) break
            }
            i++
        }
        return i
    }

    private fun splitTopLevel(s: String, sep: Char): List<String> {
        val result = mutableListOf<String>()
        var inQ = false
        var paren = 0
        var start = 0
        for (i in s.indices) {
            val c = s[i]
            if (c == '"') inQ = !inQ
            else if (!inQ) {
                if (c == '(') paren++
                else if (c == ')' && paren > 0) paren--
                else if (c == sep && paren == 0) {
                    result.add(s.substring(start, i))
                    start = i + 1
                }
            }
        }
        result.add(s.substring(start))
        return result
    }

    private fun findTopLevelChar(s: String, target: Char): Int {
        var inQ = false
        var paren = 0
        for (i in s.indices) {
            val c = s[i]
            if (c == '"') inQ = !inQ
            else if (!inQ) {
                if (c == '(') paren++
                else if (c == ')' && paren > 0) paren--
                else if (c == target && paren == 0) return i
            }
        }
        return -1
    }

    private fun isCommandKeyword(tok: String): Boolean {
        return tok.uppercase() in setOf(
            "S", "SET", "W", "WRITE", "K", "KILL", "ZW", "ZWRITE",
            "F", "FOR", "I", "IF", "E", "ELSE", "H", "HALT", "Q", "QUIT",
            "X", "XEC", "XECUTE", "VIB", "GLO", "SMR"
        )
    }

    private fun isTruthy(v: String): Boolean = toNum(v) != 0.0

    private fun toNum(v: String): Double {
        val s = v.trim()
        if (s.isEmpty()) return 0.0
        val match = Regex("^[+-]?\\d*(\\.\\d+)?").find(s)?.value ?: return 0.0
        return match.toDoubleOrNull() ?: 0.0
    }

    private fun formatNum(d: Double): String {
        val l = d.toLong()
        return if (d == l.toDouble()) l.toString() else d.toString()
    }
}
