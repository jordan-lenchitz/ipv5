package net.notipv6.ipv5.os

import net.notipv6.ipv5.IPv5Address
import net.notipv6.ipv5.IPv5Lore
import net.notipv6.ipv5.LiveSensorReadings
import net.notipv6.ipv5.clearHomeDisk
import net.notipv6.ipv5.currentTimeMillis
import net.notipv6.ipv5.deleteHomeDiskPath
import net.notipv6.ipv5.getBatteryLevel
import net.notipv6.ipv5.getDeviceTelemetry
import net.notipv6.ipv5.loadHomeDiskEntries
import net.notipv6.ipv5.loadOsStorage
import net.notipv6.ipv5.mkdirHomeDisk
import net.notipv6.ipv5.saveOsStorage
import net.notipv6.ipv5.writeHomeDiskFile
import kotlin.math.roundToInt

sealed class FsNode {
    abstract var perms: String
    abstract var mtimeMs: Long

    class Dir(
        val children: MutableMap<String, FsNode> = linkedMapOf(),
        override var perms: String = "drwxr-xr-x",
        override var mtimeMs: Long = currentTimeMillis()
    ) : FsNode()

    class File(
        var content: String = "",
        override var perms: String = "-rw-r--r--",
        override var mtimeMs: Long = currentTimeMillis()
    ) : FsNode()

    class DynamicFile(
        val reader: () -> String,
        val writer: ((String) -> Unit)? = null,
        override var perms: String = "-r--r--r--",
        override var mtimeMs: Long = currentTimeMillis()
    ) : FsNode()
}

class VirtualFs(
    private val sensorProvider: () -> LiveSensorReadings,
    private val ipv5AddressProvider: () -> IPv5Address
) {
    companion object {
        const val DEFAULT_HOME_LIMIT_BYTES = 512 * 1024
        const val MIN_HOME_LIMIT_BYTES = 256 * 1024
        const val MAX_HOME_LIMIT_BYTES = 64 * 1024 * 1024
        private const val STORAGE_KEY = "state_v1"
    }

    val root: FsNode.Dir = FsNode.Dir()
    val mumpsGlobals: MutableMap<String, String> = linkedMapOf()
    var savedTheme: String = "green"
    var savedFontSize: Int = 13
    var homeLimitBytes: Int = DEFAULT_HOME_LIMIT_BYTES

    init {
        buildBaseTree()
        loadPersistentState()
    }

    private fun buildBaseTree() {
        root.children.clear()
        val now = currentTimeMillis()

        // Standard top-level directories
        listOf(
            "/bin", "/sbin", "/etc", "/etc/ipv5", "/home",
            "/proc", "/dev", "/tmp", "/var", "/var/log",
            "/var/spool", "/var/spool/miis",
            "/usr", "/usr/bin", "/usr/share", "/usr/share/doc"
        ).forEach { ensureDir(it) }

        // /etc files
        putFile(
            "/etc/hosts",
            """
            127.0.0.1       localhost
            ::1             localhost ip6-localhost
            127.0.0.0.1     localhost.ipv5 ipv5-os
            10.5.0.0.11     pdp11 pdp11.mgh.ipv5
            """.trimIndent() + "\n"
        )
        putFile(
            "/etc/resolv.conf",
            """
            # ipv5 os resolver config
            # 1.1.1.1.1 routes to cloudflare doh, 8.8.8.8.8 routes to google doh
            nameserver 1.1.1.1.1
            options edns0 quantum-aaa
            """.trimIndent() + "\n"
        )
        putFile(
            "/etc/hostname",
            "ipv5-os\n"
        )
        putFile(
            "/etc/os-release",
            """
            NAME="IPv5 OS"
            VERSION="5.0.0 (MIIS-Chaos)"
            ID=ipv5os
            PRETTY_NAME="IPv5 OS 5.0.0 PDP-11/ARM64 Hybrid"
            HOME_URL="https://notipv6.net"
            """.trimIndent() + "\n"
        )
        putFile(
            "/etc/motd",
            """
            IPv5 OS 5.0.0-miis tty0
            type help for commands. /home and ^GLOBAL trees persist across restarts.
            """.trimIndent() + "\n"
        )

        // Hidden errata file in /etc/ipv5
        putFile(
            "/etc/ipv5/.errata",
            """
            ERRATA SHEET 04-B (FILED 1974, AMENDED 2026)

            1. Five-octet loopback 127.0.0.0.1 occasionally answers ping requests
               before the operator hits return. This is expected MIIS timing.

            2. Register 077400 bit 3 (smoke detected) stays high on warm phones.
               Ignore unless smell is physical.

            3. If you are looking for the real operator notes, check where MIIS
               spools its mail queue under /var/spool/miis. Use ls -la.

            4. Do not run rm -rf / on a Tuesday. Any other day is fine, it still
               refuses anyway.
            """.trimIndent() + "\n"
        )

        // Hidden field notes in /var/spool/miis/.field_notes
        putFile(
            "/var/spool/miis/.field_notes",
            """
            MGH BASEMENT FIELD NOTES - IPv5 OS OPERATOR COPY
            (tucked in spool so the auditors stop reading it)

            STUFF THAT ACTUALLY WORKS AROUND HERE

            dig and nslookup talk to real DNS over HTTPS using /etc/resolv.conf.
            Switch nameserver to 8.8.8.8.8 if you prefer Google over Cloudflare.
            Entries you add to /etc/hosts override network lookups for dig,
            nslookup, and ping. Try adding your own five-octet host in there.

            Passing +quantum to dig rolls a fresh unstable AAA record every time
            instead of hashing the hostname. Passing +short works nicely with
            pipes, like dig example.com +short | cowsay or dig example.com | clip.

            You can edit files with nano <path> or edit <path>. Anything saved
            under /home survives closing the app. Drop aliases or exports into
            /home/.ipv5rc and they run automatically on every boot. You can run
            plain command lists with sh <file>.

            MUMPS / MIIS INTERPRETER

            Run mumps with a quoted one-liner, a .m file, or no arguments for an
            interactive prompt. Variables starting with ^ live in a persistent
            sparse tree that survives restarts right alongside /home.
            Example:
              mumps 'S ^NODE(1,"STATUS")="VIBRATING" ZW ^NODE'

            Arithmetic evaluates strictly left to right (1+2*3 equals 9).
            String join is underscore (_). Commands: S, W, K, ZW, F, I, E, H,
            plus the local basement extensions XEC, VIB, GLO, and SMR.
            Invoke as miis instead of mumps for 1969 ASCII-127 truthy warnings.

            ODDS AND ENDS

            - /dev/ipv5 generates a fresh five-octet address every time you read it
            - /proc/sensors, /proc/cpuinfo, /proc/battery, /proc/coffee, /proc/vibe
              pull live hardware readings off your phone
            - ssh pdp11 reaches the old machine downstairs
            - theme green | amber | ice | chaos changes phosphor color
            - fontsize <10..20> adjusts terminal text size
            - sudo checks your manners
            - sl, fortune, cowsay, neofetch, top, ip a, ip r, ip neigh, ss, whois,
              curl -I, systemctl, apt, crontab -l all work in their own ways

            Signed,
            Night Shift (tty0)
            """.trimIndent() + "\n"
        )

        // /var/log
        putFile(
            "/var/log/dmesg",
            buildDmesgText()
        )
        putFile(
            "/var/log/ipv5.log",
            """
            [boot] ipv5d started on eth5 (mtu 5555)
            [boot] mumps-tree-gardener mounted ^GLOBAL store
            [boot] pigeon-carrierd awaiting RFC 1149 clearance
            [boot] operator spool checked: /var/spool/miis (1 hidden item)
            """.trimIndent() + "\n"
        )

        // /usr/share/doc/lore.txt
        putFile("/usr/share/doc/lore.txt", IPv5Lore.HUGE_HISTORY.trimIndent() + "\n")

        // /bin placeholders so ls /bin looks authentic
        listOf(
            "ls", "cd", "pwd", "cat", "touch", "mkdir", "rm", "cp", "mv",
            "echo", "head", "tail", "wc", "grep", "find", "tree", "sort",
            "uniq", "rev", "tr", "nano", "edit", "vim", "vi", "view", "sh", "clip", "dig",
            "nslookup", "ping", "curl", "whois", "ip", "ifconfig", "traceroute",
            "ss", "netstat", "ps", "top", "free", "df", "resizefs", "uname", "uptime",
            "dmesg", "neofetch", "mumps", "miis", "man", "fortune", "cowsay",
            "sl", "sudo", "ssh", "systemctl", "apt", "crontab", "chmod",
            "theme", "fontsize"
        ).forEach { cmd ->
            putFile("/bin/$cmd", "#!/bin/ipv5sh\n# builtin: $cmd\n", perms = "-rwxr-xr-x")
        }

        // Dynamic /proc files
        val proc = resolve("/proc") as FsNode.Dir
        proc.children["cpuinfo"] = FsNode.DynamicFile(reader = {
            val t = getDeviceTelemetry()
            buildString {
                appendLine("processor       : 0..${(t.cpuCores - 1).coerceAtLeast(0)}")
                appendLine("model name      : ${t.model} (${t.abi})")
                appendLine("cpu cores       : ${t.cpuCores}")
                appendLine("os host         : ${t.osVersion}")
                appendLine("display         : ${t.screenResolution} @ ${t.refreshRateHz}Hz (${t.densityDpi}dpi)")
                appendLine("pdp11 compat    : register 077400 emulated (smoke bit armed)")
            }
        })
        proc.children["meminfo"] = FsNode.DynamicFile(reader = {
            val t = getDeviceTelemetry()
            val freeMb = (t.heapMaxMb - t.heapUsedMb).coerceAtLeast(1L)
            buildString {
                appendLine("MemTotal:       ${t.heapMaxMb * 1024} kB")
                appendLine("MemUsed:        ${t.heapUsedMb * 1024} kB")
                appendLine("MemAvailable:   ${freeMb * 1024} kB")
                appendLine("SwapTotal:      55550 kB  (PDP-11 magnetic core)")
                appendLine("SwapFree:       55549 kB")
            }
        })
        proc.children["uptime"] = FsNode.DynamicFile(reader = {
            val t = getDeviceTelemetry()
            "host uptime: ${t.uptimeFormatted} | load average: 0.55, 0.42, 0.05\n"
        })
        proc.children["battery"] = FsNode.DynamicFile(reader = {
            val t = getDeviceTelemetry()
            val pct = getBatteryLevel()?.let { "$it%" } ?: "unknown"
            buildString {
                appendLine("capacity        : $pct")
                appendLine("source          : ${t.chargingSource}")
                appendLine("temperature_c   : ${t.batteryTempC?.toString() ?: "n/a"}")
                appendLine("voltage_mv      : ${t.batteryVoltageMv?.toString() ?: "n/a"}")
            }
        })
        proc.children["sensors"] = FsNode.DynamicFile(reader = {
            val s = sensorProvider()
            buildString {
                appendLine("magnetic_flux_uT : ${s.magneticFluxUt?.let { format1(it) } ?: "unavailable"}")
                appendLine("ambient_light_lx : ${s.ambientLightLux?.let { format1(it) } ?: "unavailable"}")
                appendLine("pressure_hPa     : ${s.pressureHpa?.let { format1(it) } ?: "unavailable"}")
                appendLine("accel_mag_ms2    : ${s.accelMagnitude?.let { format1(it) } ?: "unavailable"}")
            }
        })
        proc.children["coffee"] = FsNode.DynamicFile(reader = {
            val pct = getBatteryLevel() ?: 42
            val temp = getDeviceTelemetry().batteryTempC ?: 28.0f
            val level = when {
                pct < 25 -> "CRITICALLY LOW (REG 077400 BIT 5 SET)"
                pct < 60 -> "LUKEWARM HALF-POT"
                else -> "FRESHLY BREWED"
            }
            "POT_STATUS      : $level\n" +
                "CARAFE_TEMP_C   : ${format1(temp + 40f)}\n" +
                "CAFFEINE_PCT    : $pct%\n"
        })
        proc.children["vibe"] = FsNode.DynamicFile(reader = {
            val s = sensorProvider()
            val lux = s.ambientLightLux ?: 120f
            val accel = s.accelMagnitude ?: 9.8f
            val bpm = (92 + ((lux.toInt() % 35) + ((accel * 3f).toInt() % 17))).coerceIn(85, 148)
            val mood = when {
                lux < 20f -> "basement crt glow"
                lux > 500f -> "sunlit packet chaos"
                else -> "ambient jazz"
            }
            "CPU_CLOCK_MODE  : $mood\n" +
                "AMBIENT_JAZZ_BPM: $bpm\n" +
                "QUANTUM_FLUX    : ${ipv5AddressProvider().fluxCapacitorState.toString().take(6)}v\n"
        })
        proc.children["ipv5"] = FsNode.DynamicFile(reader = {
            val addr = ipv5AddressProvider()
            "address         : ${addr.octets.joinToString(".")}\n" +
                "flux_volts      : ${addr.fluxCapacitorState.toString().take(6)}\n" +
                "qei             : ${addr.quantumEntanglementIndex}\n" +
                "globals_stored  : ${mumpsGlobals.size}\n"
        })

        // Dynamic /dev files
        val dev = resolve("/dev") as FsNode.Dir
        dev.children["null"] = FsNode.DynamicFile(
            reader = { "" },
            writer = { /* discard */ },
            perms = "crw-rw-rw-"
        )
        dev.children["zero"] = FsNode.DynamicFile(
            reader = { "00000000000000000000000000000000\n" },
            perms = "cr--r--r--"
        )
        dev.children["ipv5"] = FsNode.DynamicFile(
            reader = { "${IPv5Address.generateQuantum()}\n" },
            perms = "cr--r--r--"
        )
        dev.children["random"] = FsNode.DynamicFile(
            reader = {
                val hex = (1..16).map { "0123456789abcdef".random() }.joinToString("")
                "0x$hex (entropy: vibes)\n"
            },
            perms = "cr--r--r--"
        )

        // Seed default /home files (may be overwritten by persisted state)
        seedDefaultHome(now)
    }

    fun seedDefaultHome(now: Long = currentTimeMillis()) {
        val home = resolve("/home") as FsNode.Dir
        home.children.clear()
        home.children["README.txt"] = FsNode.File(
            content = """
                Welcome to IPv5 OS.

                Files you save in /home stay around after you close the app.
                Try:
                  dig example.com
                  ip a
                  mumps ~/hello.m
                  cat /proc/sensors
                  fortune | cowsay

                If you ever want the deeper notes, poke around /etc/ipv5 with ls -la.
                - Dr. Barnett (1969)
            """.trimIndent() + "\n",
            mtimeMs = now
        )
        home.children["hello.m"] = FsNode.File(
            content = """
                ; Sample MUMPS routine for IPv5 OS
                S ^PATIENT(123,"NAME")="OCTO BARNETT"
                S ^PATIENT(123,"BLOOD_TYPE")="O-POSITIVE-BUT-VIBRATING"
                W "MUMPS READY. 1+2*3 = ",1+2*3,!
                W "GLOBAL STORED: ",^PATIENT(123,"BLOOD_TYPE"),!
                F I=1:1:3 W "  OCTET CHECK ",I," OK",!
                ZW ^PATIENT
            """.trimIndent() + "\n",
            mtimeMs = now
        )
        home.children[".ipv5rc"] = FsNode.File(
            content = """
                # Runs automatically when IPv5 OS boots
                alias ll='ls -la'
                alias la='ls -a'
            """.trimIndent() + "\n",
            mtimeMs = now
        )
    }

    fun buildDmesgText(): String {
        val t = getDeviceTelemetry()
        return """
            [    0.000001] IPv5 OS 5.0.0-miis-chaos (root@pdp11-mgh) #5 SMP
            [    0.000420] Host hardware: ${t.model} (${t.cpuCores} cores, ${t.abi})
            [    0.001210] Memory: ${t.heapMaxMb}MB JVM heap + 55MB virtual PDP-11 core
            [    0.004096] MIIS: Register 077400 Bit 3 (Smoke Detected) armed
            [    0.009999] net: eth5 registered (5-octet quantum framing, mtu 5555)
            [    0.012345] net: pigeon0 carrier interface standing by
            [    0.015555] mumps: ^GLOBAL sparse tree mounted rw
            [    0.019999] spool: /var/spool/miis contains operator notes (hidden)
            [    0.025000] VFS: /home persistent store ready
        """.trimIndent() + "\n"
    }

    fun normalizePath(cwd: String, raw: String): String {
        val expanded = when {
            raw == "~" -> "/home"
            raw.startsWith("~/") -> "/home/" + raw.removePrefix("~/")
            else -> raw
        }
        val combined = if (expanded.startsWith("/")) expanded else "$cwd/$expanded"
        val parts = ArrayDeque<String>()
        for (segment in combined.split('/')) {
            when (segment) {
                "", "." -> Unit
                ".." -> if (parts.isNotEmpty()) parts.removeLast()
                else -> parts.addLast(segment)
            }
        }
        return if (parts.isEmpty()) "/" else "/" + parts.joinToString("/")
    }

    fun resolve(absPath: String): FsNode? {
        if (absPath == "/") return root
        var curr: FsNode = root
        for (seg in absPath.trim('/').split('/')) {
            if (seg.isEmpty()) continue
            val dir = curr as? FsNode.Dir ?: return null
            curr = dir.children[seg] ?: return null
        }
        return curr
    }

    fun resolveParent(absPath: String): Pair<FsNode.Dir, String>? {
        if (absPath == "/") return null
        val trimmed = absPath.trimEnd('/')
        val idx = trimmed.lastIndexOf('/')
        val parentPath = if (idx <= 0) "/" else trimmed.substring(0, idx)
        val name = trimmed.substring(idx + 1)
        if (name.isEmpty()) return null
        val parent = resolve(parentPath) as? FsNode.Dir ?: return null
        return parent to name
    }

    private fun ensureDir(absPath: String): FsNode.Dir {
        var curr = root
        for (seg in absPath.trim('/').split('/')) {
            if (seg.isEmpty()) continue
            val next = curr.children[seg]
            curr = if (next is FsNode.Dir) {
                next
            } else {
                FsNode.Dir().also { curr.children[seg] = it }
            }
        }
        return curr
    }

    private fun putFile(absPath: String, content: String, perms: String = "-rw-r--r--") {
        val parentPath = absPath.substringBeforeLast('/', "").ifEmpty { "/" }
        val name = absPath.substringAfterLast('/')
        val dir = ensureDir(parentPath)
        dir.children[name] = FsNode.File(content = content, perms = perms)
    }

    fun readFile(absPath: String): Result<String> {
        val node = resolve(absPath) ?: return Result.failure(IllegalArgumentException("$absPath: No such file or directory"))
        return when (node) {
            is FsNode.Dir -> Result.failure(IllegalArgumentException("$absPath: Is a directory"))
            is FsNode.File -> Result.success(node.content)
            is FsNode.DynamicFile -> Result.success(node.reader())
        }
    }

    fun writeFile(absPath: String, content: String, append: Boolean = false): Result<Unit> {
        val existing = resolve(absPath)
        if (existing is FsNode.DynamicFile) {
            val w = existing.writer ?: return Result.failure(IllegalStateException("$absPath: Read-only virtual file"))
            w(content)
            return Result.success(Unit)
        }
        if (existing is FsNode.Dir) {
            return Result.failure(IllegalArgumentException("$absPath: Is a directory"))
        }
        if (absPath.startsWith("/proc/")) {
            return Result.failure(IllegalStateException("$absPath: Permission denied (kernel procfs)"))
        }
        val (parent, name) = resolveParent(absPath)
            ?: return Result.failure(IllegalArgumentException("$absPath: No such file or directory"))
        val newText = if (append && existing is FsNode.File) existing.content + content else content

        if (absPath.startsWith("/home/") || absPath == "/home") {
            val oldSize = (existing as? FsNode.File)?.content?.length ?: 0
            val projected = homeUsedBytes() - oldSize + newText.length
            if (projected > homeLimitBytes) {
                return Result.failure(IllegalStateException("No space left on /home (limit ${formatSize(homeLimitBytes)}; use 'resizefs' to expand)"))
            }
        }

        if (existing is FsNode.File) {
            existing.content = newText
            existing.mtimeMs = currentTimeMillis()
        } else {
            parent.children[name] = FsNode.File(content = newText)
        }
        if (absPath.startsWith("/home/")) {
            writeHomeDiskFile(absPath.removePrefix("/home/"), newText)
        }
        return Result.success(Unit)
    }

    fun touch(absPath: String): Result<Unit> {
        val existing = resolve(absPath)
        if (existing != null) {
            existing.mtimeMs = currentTimeMillis()
            return Result.success(Unit)
        }
        return writeFile(absPath, "", append = false)
    }

    fun mkdir(absPath: String, parents: Boolean = false): Result<Unit> {
        if (resolve(absPath) != null) {
            return if (parents) Result.success(Unit)
            else Result.failure(IllegalArgumentException("$absPath: File exists"))
        }
        if (parents) {
            ensureDir(absPath)
            if (absPath.startsWith("/home/")) mkdirHomeDisk(absPath.removePrefix("/home/"))
            return Result.success(Unit)
        }
        val (parent, name) = resolveParent(absPath)
            ?: return Result.failure(IllegalArgumentException("$absPath: No such file or directory"))
        parent.children[name] = FsNode.Dir()
        if (absPath.startsWith("/home/")) mkdirHomeDisk(absPath.removePrefix("/home/"))
        return Result.success(Unit)
    }

    fun remove(absPath: String, recursive: Boolean = false): Result<Unit> {
        if (absPath == "/" || absPath == "/home") {
            return Result.failure(IllegalStateException("rm: refusing to remove '$absPath'"))
        }
        val (parent, name) = resolveParent(absPath)
            ?: return Result.failure(IllegalArgumentException("$absPath: No such file or directory"))
        val target = parent.children[name]
            ?: return Result.failure(IllegalArgumentException("$absPath: No such file or directory"))
        if (target is FsNode.DynamicFile) {
            return Result.failure(IllegalStateException("$absPath: Operation not permitted"))
        }
        if (target is FsNode.Dir && target.children.isNotEmpty() && !recursive) {
            return Result.failure(IllegalArgumentException("$absPath: Is a directory (use -r)"))
        }
        parent.children.remove(name)
        if (absPath.startsWith("/home/")) deleteHomeDiskPath(absPath.removePrefix("/home/"))
        return Result.success(Unit)
    }

    fun copy(srcPath: String, dstPath: String, recursive: Boolean = false): Result<Unit> {
        val srcNode = resolve(srcPath)
            ?: return Result.failure(IllegalArgumentException("$srcPath: No such file or directory"))
        val dstResolved = resolve(dstPath)
        val finalDst = if (dstResolved is FsNode.Dir) {
            normalizePath(dstPath, srcPath.substringAfterLast('/'))
        } else {
            dstPath
        }
        return when (srcNode) {
            is FsNode.File -> writeFile(finalDst, srcNode.content, append = false)
            is FsNode.DynamicFile -> writeFile(finalDst, srcNode.reader(), append = false)
            is FsNode.Dir -> {
                if (!recursive) {
                    return Result.failure(IllegalArgumentException("cp: -r not specified; omitting directory '$srcPath'"))
                }
                if (finalDst == srcPath || finalDst.startsWith("$srcPath/")) {
                    return Result.failure(IllegalArgumentException("cp: cannot copy directory '$srcPath' into itself"))
                }
                mkdir(finalDst, parents = true).getOrElse { return Result.failure(it) }
                for ((childName, _) in srcNode.children) {
                    val childSrc = normalizePath(srcPath, childName)
                    val childDst = normalizePath(finalDst, childName)
                    copy(childSrc, childDst, recursive = true).getOrElse { return Result.failure(it) }
                }
                Result.success(Unit)
            }
        }
    }

    fun move(srcPath: String, dstPath: String): Result<Unit> {
        if (srcPath == "/" || srcPath == "/home") {
            return Result.failure(IllegalStateException("mv: cannot move '$srcPath'"))
        }
        val (srcParent, srcName) = resolveParent(srcPath)
            ?: return Result.failure(IllegalArgumentException("$srcPath: No such file or directory"))
        val srcNode = srcParent.children[srcName]
            ?: return Result.failure(IllegalArgumentException("$srcPath: No such file or directory"))
        if (srcNode is FsNode.DynamicFile) {
            return Result.failure(IllegalStateException("mv: cannot move virtual device '$srcPath'"))
        }
        val dstResolved = resolve(dstPath)
        val finalDst = if (dstResolved is FsNode.Dir) {
            normalizePath(dstPath, srcName)
        } else {
            dstPath
        }
        if (srcNode is FsNode.Dir && (finalDst == srcPath || finalDst.startsWith("$srcPath/"))) {
            return Result.failure(IllegalArgumentException("mv: cannot move '$srcPath' into a subdirectory of itself"))
        }
        val (dstParent, dstName) = resolveParent(finalDst)
            ?: return Result.failure(IllegalArgumentException("$dstPath: No such file or directory"))
        srcParent.children.remove(srcName)
        dstParent.children[dstName] = srcNode
        srcNode.mtimeMs = currentTimeMillis()
        if (srcPath.startsWith("/home/")) {
            deleteHomeDiskPath(srcPath.removePrefix("/home/"))
        }
        if (finalDst.startsWith("/home/")) {
            syncHomeNodeToDisk(finalDst, srcNode)
        }
        return Result.success(Unit)
    }

    fun chmod(absPath: String, mode: String): Result<String> {
        val node = resolve(absPath)
            ?: return Result.failure(IllegalArgumentException("$absPath: No such file or directory"))
        val prefix = when (node) {
            is FsNode.Dir -> "d"
            is FsNode.DynamicFile -> node.perms.take(1)
            is FsNode.File -> "-"
        }
        val octal = mode.trim().takeLast(3)
        if (octal.length == 3 && octal.all { it in '0'..'7' }) {
            val rwx = octal.map { ch ->
                val v = ch - '0'
                "${if (v and 4 != 0) 'r' else '-'}${if (v and 2 != 0) 'w' else '-'}${if (v and 1 != 0) 'x' else '-'}"
            }.joinToString("")
            node.perms = prefix + rwx
            val note = when (octal) {
                "777" -> "bold choice."
                "555" -> "blessed IPv5 permissions applied."
                "000" -> "locked into the void."
                else -> ""
            }
            return Result.success(note)
        }
        return Result.failure(IllegalArgumentException("chmod: invalid mode '$mode' (try octal like 755 or 555)"))
    }

    fun homeUsedBytes(): Int {
        val home = resolve("/home") as? FsNode.Dir ?: return 0
        fun count(dir: FsNode.Dir): Int {
            var total = 0
            for (child in dir.children.values) {
                total += when (child) {
                    is FsNode.File -> child.content.length
                    is FsNode.Dir -> count(child)
                    is FsNode.DynamicFile -> 0
                }
            }
            return total
        }
        return count(home)
    }

    fun resetHome() {
        clearHomeDisk()
        seedDefaultHome()
        syncEntireHomeToDisk()
        mumpsGlobals.clear()
        savedTheme = "green"
        savedFontSize = 13
        homeLimitBytes = DEFAULT_HOME_LIMIT_BYTES
        persistState()
    }

    fun formatSize(bytes: Int): String {
        return when {
            bytes >= 1024 * 1024 && bytes % (1024 * 1024) == 0 -> "${bytes / (1024 * 1024)}M"
            bytes >= 1024 * 1024 -> {
                val tenths = ((bytes.toLong() * 10L) / (1024L * 1024L)).toInt()
                "${tenths / 10}.${tenths % 10}M"
            }
            else -> "${(bytes + 1023) / 1024}K"
        }
    }

    private fun syncHomeNodeToDisk(absPath: String, node: FsNode) {
        if (!absPath.startsWith("/home/")) return
        val rel = absPath.removePrefix("/home/")
        when (node) {
            is FsNode.File -> writeHomeDiskFile(rel, node.content)
            is FsNode.Dir -> {
                mkdirHomeDisk(rel)
                for ((childName, child) in node.children) {
                    syncHomeNodeToDisk("$absPath/$childName", child)
                }
            }
            is FsNode.DynamicFile -> Unit
        }
    }

    private fun syncEntireHomeToDisk() {
        val home = resolve("/home") as? FsNode.Dir ?: return
        for ((name, node) in home.children) {
            syncHomeNodeToDisk("/home/$name", node)
        }
    }

    fun persistState() {
        val sb = StringBuilder()
        sb.appendLine("HOME_DISK_V2")
        sb.appendLine("META\ttheme\t${escape(savedTheme)}")
        sb.appendLine("META\tfontsize\t$savedFontSize")
        sb.appendLine("META\thome_limit_kb\t${homeLimitBytes / 1024}")

        for ((k, v) in mumpsGlobals) {
            sb.appendLine("GLOBAL\t${escape(k)}\t${escape(v)}")
        }

        saveOsStorage(STORAGE_KEY, sb.toString())
    }

    private fun loadPersistentState() {
        val raw = loadOsStorage(STORAGE_KEY)
        val legacyDirs = mutableListOf<String>()
        val legacyFiles = mutableListOf<Triple<String, String, String>>()
        var hasLegacyHome = false

        if (!raw.isNullOrBlank()) {
            val lines = raw.lines()
            hasLegacyHome = lines.any { it == "HOME_SAVED" || it.startsWith("FILE\t") || it.startsWith("DIR\t") }
            for (line in lines) {
                if (line.isBlank()) continue
                val parts = line.split('\t')
                when (parts.firstOrNull()) {
                    "META" -> if (parts.size >= 3) {
                        when (parts[1]) {
                            "theme" -> savedTheme = unescape(parts[2])
                            "fontsize" -> savedFontSize = parts[2].toIntOrNull()?.coerceIn(10, 20) ?: 13
                            "home_limit_kb" -> {
                                val kb = parts[2].toIntOrNull()
                                if (kb != null) {
                                    homeLimitBytes = (kb * 1024).coerceIn(MIN_HOME_LIMIT_BYTES, MAX_HOME_LIMIT_BYTES)
                                }
                            }
                        }
                    }
                    "DIR" -> if (parts.size >= 2) {
                        val path = unescape(parts[1])
                        if (path.startsWith("/home/")) legacyDirs.add(path)
                    }
                    "FILE" -> if (parts.size >= 4) {
                        val path = unescape(parts[1])
                        val perms = unescape(parts[2])
                        val content = unescape(parts[3])
                        if (path.startsWith("/home/")) {
                            legacyFiles.add(Triple(path, perms, content))
                        }
                    }
                    "GLOBAL" -> if (parts.size >= 3) {
                        mumpsGlobals[unescape(parts[1])] = unescape(parts[2])
                    }
                }
            }
        }

        val diskEntries = loadHomeDiskEntries()
        if (diskEntries != null) {
            (resolve("/home") as? FsNode.Dir)?.children?.clear()
            for (entry in diskEntries) {
                val abs = "/home/${entry.relPath}"
                if (entry.isDir) {
                    ensureDir(abs)
                } else {
                    putFile(abs, entry.content)
                }
            }
        } else {
            // First launch with real-file /home backing: migrate legacy snapshot or flush defaults to disk
            if (hasLegacyHome) {
                (resolve("/home") as? FsNode.Dir)?.children?.clear()
                for (d in legacyDirs) ensureDir(d)
                for ((p, perms, content) in legacyFiles) putFile(p, content, perms = perms)
            }
            clearHomeDisk()
            syncEntireHomeToDisk()
            if (hasLegacyHome) {
                persistState()
            }
        }
    }

    private fun escape(s: String): String {
        val sb = StringBuilder(s.length + 8)
        for (ch in s) {
            when (ch) {
                '\\' -> sb.append("\\\\")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun unescape(s: String): String {
        val sb = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            if (s[i] == '\\' && i + 1 < s.length) {
                when (s[i + 1]) {
                    '\\' -> sb.append('\\')
                    'n' -> sb.append('\n')
                    'r' -> sb.append('\r')
                    't' -> sb.append('\t')
                    else -> sb.append(s[i + 1])
                }
                i += 2
            } else {
                sb.append(s[i])
                i++
            }
        }
        return sb.toString()
    }

    private fun format1(v: Float): String {
        val tenths = (v * 10f).roundToInt()
        val whole = tenths / 10
        val frac = kotlin.math.abs(tenths % 10)
        return "$whole.$frac"
    }
}
