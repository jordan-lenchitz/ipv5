package net.notipv6.ipv5.os

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import net.notipv6.ipv5.IPv5Address
import net.notipv6.ipv5.currentTimeMillis
import net.notipv6.ipv5.fetchIp
import net.notipv6.ipv5.getLocalNetworkInterfaces
import net.notipv6.ipv5.httpRequest
import net.notipv6.ipv5.pingHost
import kotlin.math.absoluteValue
import kotlin.math.sin
import kotlin.random.Random

object NetCommands {

    data class DnsRecord(
        val name: String,
        val type: String,
        val ttl: Int,
        val data: String
    )

    data class DohResponse(
        val status: Int,
        val answers: List<DnsRecord>,
        val error: String? = null
    )

    private val TYPE_CODE_TO_NAME = mapOf(
        1 to "A",
        2 to "NS",
        5 to "CNAME",
        6 to "SOA",
        15 to "MX",
        16 to "TXT",
        28 to "AAAA",
        55 to "AAA"
    )

    fun deterministicIPv5(host: String): IPv5Address {
        val clean = host.trim().lowercase().trimEnd('.')
        var h = 2166136261u
        for (ch in clean) {
            h = (h xor ch.code.toUInt()) * 16777619u
        }
        val o1 = ((h shr 0) and 255u).toInt().let { if (it == 0) 5 else it }
        val o2 = ((h shr 8) and 255u).toInt()
        val o3 = ((h shr 16) and 255u).toInt()
        val o4 = ((h shr 24) and 255u).toInt()
        val o5 = ((o1 * 31 + o2 * 17 + o3 * 13 + o4 * 7 + clean.length) and 255)
        val flux = sin((o1 + o5).toDouble() * 0.17) * 1.21
        val qei = 1000 + ((h % 8999u).toInt())
        return IPv5Address(
            octets = intArrayOf(o1, o2, o3, o4, o5),
            fluxCapacitorState = flux,
            quantumEntanglementIndex = qei
        )
    }

    fun isFiveOctetIp(s: String): Boolean {
        val parts = s.trim().split('.')
        return parts.size == 5 && parts.all { p -> p.toIntOrNull()?.let { it in 0..255 } == true }
    }

    private fun readResolverServer(vfs: VirtualFs): Pair<String, String> {
        val text = vfs.readFile("/etc/resolv.conf").getOrDefault("")
        val ns = text.lines()
            .map { it.trim() }
            .firstOrNull { it.startsWith("nameserver ") }
            ?.removePrefix("nameserver")
            ?.trim()
            ?: "1.1.1.1.1"
        return when {
            ns.startsWith("8.8.") -> ns to "https://dns.google/resolve"
            else -> ns to "https://cloudflare-dns.com/dns-query"
        }
    }

    private fun lookupEtcHosts(vfs: VirtualFs, host: String): List<DnsRecord> {
        val target = host.trim().lowercase().trimEnd('.')
        val text = vfs.readFile("/etc/hosts").getOrDefault("")
        val found = mutableListOf<DnsRecord>()
        for (raw in text.lines()) {
            val line = raw.substringBefore('#').trim()
            if (line.isEmpty()) continue
            val cols = line.split(Regex("\\s+"))
            if (cols.size < 2) continue
            val ip = cols[0]
            val names = cols.drop(1).map { it.lowercase().trimEnd('.') }
            if (target in names) {
                val type = when {
                    isFiveOctetIp(ip) -> "AAA"
                    ip.contains(":") -> "AAAA"
                    else -> "A"
                }
                found.add(DnsRecord("$target.", type, 0, ip))
            }
        }
        return found
    }

    private suspend fun queryDoh(endpoint: String, domain: String, type: String): DohResponse {
        val encoded = urlEncode(domain)
        val url = "$endpoint?name=$encoded&type=$type"
        val res = httpRequest(
            url = url,
            method = "GET",
            headers = mapOf("Accept" to "application/dns-json"),
            timeoutMs = 4000
        )
        if (res.error != null) {
            return DohResponse(status = -1, answers = emptyList(), error = res.error)
        }
        if (res.statusCode !in 200..299) {
            return DohResponse(status = -1, answers = emptyList(), error = "HTTP ${res.statusCode}")
        }
        return parseDohJson(res.body)
    }

    suspend fun runDig(args: List<String>, vfs: VirtualFs, columns: Int = 80): String {
        var domain = ""
        var qType = ""
        var shortMode = false
        var quantumMode = false
        var serverOverride: String? = null

        for (arg in args) {
            when {
                arg == "+short" -> shortMode = true
                arg == "+quantum" -> quantumMode = true
                arg.startsWith("@") -> serverOverride = arg.removePrefix("@")
                arg.startsWith("+") -> Unit
                arg.uppercase() in setOf("A", "AAAA", "AAA", "A5", "MX", "TXT", "NS", "CNAME", "SOA", "ANY") -> {
                    qType = arg.uppercase()
                }
                domain.isEmpty() -> domain = arg.trim().trimEnd('.')
            }
        }
        if (domain.isEmpty()) {
            return "usage: dig [@server] <domain> [A|AAAA|AAA|MX|TXT|NS|CNAME|SOA|ANY] [+short] [+quantum]\n"
        }
        val startMs = currentTimeMillis()
        val (cfgServer, cfgEndpoint) = readResolverServer(vfs)
        val serverLabel = serverOverride ?: cfgServer
        val endpoint = when {
            serverOverride?.startsWith("8.8.") == true -> "https://dns.google/resolve"
            serverOverride?.startsWith("1.1.") == true -> "https://cloudflare-dns.com/dns-query"
            else -> cfgEndpoint
        }

        val hostRecords = lookupEtcHosts(vfs, domain)
        val v5Addr = if (quantumMode) IPv5Address.generateQuantum() else deterministicIPv5(domain)
        val v5Octets = v5Addr.octets.joinToString(".")
        val v5Record = hostRecords.firstOrNull { it.type == "AAA" }
            ?: DnsRecord("$domain.", "AAA", if (quantumMode) 1 else 5555, v5Octets)

        val realAnswers = mutableListOf<DnsRecord>()
        var dnsStatus = 0
        var netError: String? = null

        if (hostRecords.isNotEmpty()) {
            realAnswers.addAll(hostRecords.filter { it.type != "AAA" })
        } else if (qType != "AAA" && qType != "A5") {
            val typesToFetch = when (qType) {
                "" -> listOf("A", "AAAA")
                "ANY" -> listOf("A", "AAAA", "MX", "NS", "TXT")
                else -> listOf(qType)
            }
            val responses = coroutineScope {
                typesToFetch.map { t -> async { queryDoh(endpoint, domain, t) } }.map { it.await() }
            }
            val seen = mutableSetOf<Triple<String, String, String>>()
            responses.forEach { resp ->
                if (resp.error != null) {
                    netError = resp.error
                } else {
                    if (resp.status != 0 && realAnswers.isEmpty()) dnsStatus = resp.status
                    for (ans in resp.answers) {
                        val key = Triple(ans.name.trimEnd('.').lowercase(), ans.type, ans.data.trimEnd('.').lowercase())
                        if (seen.add(key)) {
                            realAnswers.add(ans)
                        }
                    }
                }
            }
            if (realAnswers.isNotEmpty()) dnsStatus = 0
        }

        val includeV5 = qType in setOf("", "AAA", "A5", "ANY")
        val elapsedMs = (currentTimeMillis() - startMs).coerceAtLeast(1L)

        if (shortMode) {
            return buildString {
                realAnswers.forEach { appendLine(it.data) }
                if (includeV5) appendLine(v5Record.data)
            }
        }

        val statusLabel = when {
            netError != null && realAnswers.isEmpty() -> "OFFLINE-V5-FALLBACK"
            dnsStatus == 3 -> "V5-ONLY (legacy NXDOMAIN)"
            dnsStatus == 0 -> "NOERROR"
            else -> "RCODE($dnsStatus)"
        }

        return buildString {
            appendLine("; <<>> DiG 9.18.5-IPv5OS <<>> $domain ${qType.ifEmpty { "A+AAAA+AAA" }}")
            appendLine(";; ->>HEADER<<- opcode: QUERY, status: $statusLabel")
            if (hostRecords.isNotEmpty()) {
                appendLine(";; SOURCE: /etc/hosts override")
            }
            if (netError != null && realAnswers.isEmpty()) {
                appendLine(";; NOTE: legacy IPv4/IPv6 resolver unreachable ($netError)")
            }
            appendLine()
            appendLine(";; QUESTION SECTION:")
            appendLine(";$domain.\t\tIN\t${qType.ifEmpty { "ALL" }}")
            appendLine()
            appendLine(";; ANSWER SECTION:")
            val narrow = columns < 62
            for (r in realAnswers) {
                if (narrow) {
                    appendLine("${r.name} ${r.ttl} IN ${r.type}")
                    appendLine("  ${r.data}")
                } else {
                    appendLine("${r.name.padEnd(24)} ${r.ttl.toString().padStart(5)}  IN  ${r.type.padEnd(5)} ${r.data}")
                }
            }
            if (includeV5) {
                val flux = v5Addr.fluxCapacitorState.toString().take(5)
                if (narrow) {
                    appendLine("${v5Record.name} ${v5Record.ttl} IN AAA")
                    appendLine("  ${v5Record.data}")
                    appendLine("  ; flux=${flux}v qei=${v5Addr.quantumEntanglementIndex}")
                } else {
                    appendLine(
                        "${v5Record.name.padEnd(24)} ${v5Record.ttl.toString().padStart(5)}  IN  AAA   ${v5Record.data}" +
                            "   ; flux=${flux}v qei=${v5Addr.quantumEntanglementIndex}"
                    )
                }
            }
            appendLine()
            appendLine(";; Query time: $elapsedMs msec")
            appendLine(";; SERVER: $serverLabel#53($serverLabel) (DoH-5)")
        }
    }

    suspend fun runNslookup(args: List<String>, vfs: VirtualFs): String {
        val domain = args.firstOrNull { !it.startsWith("-") }?.trim()?.trimEnd('.')
        if (domain.isNullOrEmpty()) {
            return "usage: nslookup <domain>\n"
        }
        val (cfgServer, endpoint) = readResolverServer(vfs)
        val hostRecords = lookupEtcHosts(vfs, domain)
        val v5Addr = deterministicIPv5(domain)
        val v5Str = hostRecords.firstOrNull { it.type == "AAA" }?.data ?: v5Addr.octets.joinToString(".")

        val cnameChain = mutableListOf<DnsRecord>()
        val v4List = mutableListOf<String>()
        val v6List = mutableListOf<String>()
        var err: String? = null

        if (hostRecords.isNotEmpty()) {
            v4List.addAll(hostRecords.filter { it.type == "A" }.map { it.data })
            v6List.addAll(hostRecords.filter { it.type == "AAAA" }.map { it.data })
        } else {
            val (r4, r6) = coroutineScope {
                val a = async { queryDoh(endpoint, domain, "A") }
                val aaaa = async { queryDoh(endpoint, domain, "AAAA") }
                a.await() to aaaa.await()
            }
            if (r4.error != null && r6.error != null) err = r4.error
            val seenCnames = mutableSetOf<Pair<String, String>>()
            for (rec in r4.answers + r6.answers) {
                if (rec.type == "CNAME") {
                    val key = rec.name.trimEnd('.').lowercase() to rec.data.trimEnd('.').lowercase()
                    if (seenCnames.add(key)) cnameChain.add(rec)
                }
            }
            v4List.addAll(r4.answers.filter { it.type == "A" }.map { it.data }.distinct())
            v6List.addAll(r6.answers.filter { it.type == "AAAA" }.map { it.data }.distinct())
        }

        val canonicalName = cnameChain.lastOrNull()?.data?.trimEnd('.') ?: domain

        return buildString {
            appendLine("Server:\t\t$cfgServer")
            appendLine("Address:\t$cfgServer#53")
            appendLine()
            if (hostRecords.isNotEmpty()) {
                appendLine("Local /etc/hosts answer:")
            } else {
                appendLine("Non-authoritative answer:")
            }
            for (c in cnameChain) {
                appendLine("${c.name.trimEnd('.')}\tcanonical name = ${c.data}")
            }
            appendLine("Name:\t$canonicalName")
            if (err != null) {
                appendLine("IPv4/6:\t(unreachable: $err)")
            } else if (v4List.isEmpty() && v6List.isEmpty() && cnameChain.isEmpty()) {
                appendLine("IPv4/6:\t(NXDOMAIN on legacy internet)")
            } else {
                v4List.forEach { appendLine("Address (v4): $it") }
                v6List.forEach { appendLine("Address (v6): $it") }
            }
            appendLine("Address (v5): $v5Str  [qei:${v5Addr.quantumEntanglementIndex}]")
        }
    }

    suspend fun runIp(args: List<String>, ipv5: IPv5Address): String {
        val sub = args.firstOrNull()?.lowercase() ?: "a"
        return when (sub) {
            "a", "addr", "address", "link", "l" -> {
                val (pub4, pub6) = coroutineScope {
                    val a = async { fetchIp(false) }
                    val b = async { fetchIp(true) }
                    a.await() to b.await()
                }
                val ifaces = getLocalNetworkInterfaces()
                val v5Oct = ipv5.octets.joinToString(".")
                buildString {
                    var idx = 1
                    val loop = ifaces.firstOrNull { it.isLoopback }
                    appendLine("$idx: ${loop?.name ?: "lo"}: <LOOPBACK,UP,LOWER_UP> mtu ${loop?.mtu ?: 65536} state UNKNOWN")
                    appendLine("    inet 127.0.0.1/8 scope host lo")
                    appendLine("    inet6 ::1/128 scope host")
                    appendLine("    inet5 127.0.0.0.1/10 scope host quantum-lo")
                    idx++

                    val realNonLoop = ifaces.filter { !it.isLoopback }
                    if (realNonLoop.isNotEmpty()) {
                        realNonLoop.take(4).forEachIndexed { i, nif ->
                            val flags = if (nif.isUp) "BROADCAST,MULTICAST,UP,LOWER_UP" else "BROADCAST,DOWN"
                            appendLine("$idx: ${nif.name}: <$flags> mtu ${nif.mtu}")
                            nif.ipv4Addresses.forEach { appendLine("    inet $it scope global ${nif.name}") }
                            nif.ipv6Addresses.forEach { appendLine("    inet6 $it scope link") }
                            if (i == 0) {
                                appendLine("    inet (emitted v4) $pub4")
                                appendLine("    inet6 (emitted v6) $pub6")
                                appendLine("    inet5 $v5Oct/40 scope global flux")
                            }
                            idx++
                        }
                    } else {
                        appendLine("$idx: wlan0: <BROADCAST,MULTICAST,UP> mtu 1500")
                        appendLine("    inet (emitted v4) $pub4")
                        appendLine("    inet6 (emitted v6) $pub6")
                        appendLine("    inet5 $v5Oct/40 scope global flux")
                        idx++
                    }

                    val eth5Addr = deterministicIPv5("eth5.ipv5-os").octets.joinToString(".")
                    appendLine("$idx: eth5: <QUANTUM,UP,LOWER_UP> mtu 5555 state QUANTUM_UP")
                    appendLine("    link/miis 00:55:55:42:19:69 brd ff:ff:ff:ff:ff:ff")
                    appendLine("    inet5 $eth5Addr/40 scope global eth5 (qei:${ipv5.quantumEntanglementIndex})")
                    idx++
                    appendLine("$idx: pigeon0: <POINTOPOINT,NOARP,UP> mtu 256 state FLAPPING")
                    appendLine("    inet5 10.11.49.0.5/40 scope global avian")
                }
            }
            "r", "route" -> buildString {
                appendLine("default via 192.168.1.1 dev wlan0 proto dhcp metric 600")
                appendLine("default via 5.5.5.5.1 dev eth5 proto miis metric 42")
                appendLine("10.5.0.0.0/16 dev eth5 proto kernel scope link")
                appendLine("127.0.0.0.0/10 dev lo scope host")
                appendLine("10.11.49.0.0/24 dev pigeon0 proto rfc1149 metric 9000")
            }
            "n", "neigh", "neighbor" -> buildString {
                appendLine("192.168.1.1 dev wlan0 lladdr 00:1a:2b:3c:4d:5e REACHABLE")
                appendLine("5.5.5.5.1 dev eth5 lladdr 00:55:55:00:00:01 REACHABLE")
                appendLine("10.5.0.0.11 dev eth5 lladdr 11:70:07:74:00:00 PERMANENT (pdp11)")
                appendLine("10.11.49.0.1 dev pigeon0 lladdr fe:at:he:rs:00:01 STALE (waiting for bird)")
            }
            else -> "usage: ip [a|addr|r|route|neigh|link]\n"
        }
    }

    suspend fun runPing(args: List<String>, vfs: VirtualFs): String {
        var count = 3
        var target = ""
        var i = 0
        while (i < args.size) {
            when (args[i]) {
                "-c" -> {
                    count = args.getOrNull(i + 1)?.toIntOrNull()?.coerceIn(1, 5) ?: 3
                    i += 2
                }
                else -> {
                    if (!args[i].startsWith("-") && target.isEmpty()) target = args[i]
                    i++
                }
            }
        }
        if (target.isEmpty()) return "usage: ping [-c count] <host>\n"

        // Special 5-octet loopback Easter egg
        if (target == "127.0.0.0.1" || target.equals("localhost.ipv5", ignoreCase = true)) {
            return buildString {
                appendLine("PING $target (127.0.0.0.1) 55(85) bytes of MIIS data.")
                for (seq in 1..count) {
                    delay(120)
                    val neg = "-0.0${38 + seq * 3}"
                    appendLine("64 bytes from 127.0.0.0.1: icmp5_seq=$seq ttl=127 time=$neg ms (arrived before Enter)")
                }
                appendLine("--- $target ping statistics ---")
                appendLine("$count packets transmitted, $count received, 0% packet loss (predictive MIIS mode)")
            }
        }

        // 5-octet IPv5 target (or /etc/hosts 5-octet match)
        val hostsEntry = lookupEtcHosts(vfs, target)
        val fiveOctet = if (isFiveOctetIp(target)) target else hostsEntry.firstOrNull { it.type == "AAA" }?.data
        if (fiveOctet != null) {
            return buildString {
                appendLine("PING $target ($fiveOctet) 55(85) bytes of quantum data.")
                var ok = 0
                for (seq in 1..count) {
                    delay(160)
                    if (Random.nextInt(10) == 0) {
                        appendLine("icmp5_seq=$seq packet entered superposition (simultaneously lost and received)")
                    } else {
                        ok++
                        val ms = (4 + Random.nextInt(45)) + Random.nextInt(99) / 100.0
                        appendLine("64 bytes from $fiveOctet: icmp5_seq=$seq ttl=55 time=${ms.toString().take(5)} ms")
                    }
                }
                appendLine("--- $target ping statistics ---")
                appendLine("$count packets transmitted, $ok received, flux stable")
            }
        }

        // Real host ping
        val resolvedHost = hostsEntry.firstOrNull()?.data ?: target
        val v5Mirror = deterministicIPv5(target).octets.joinToString(".")
        return buildString {
            appendLine("PING $target ($resolvedHost | v5:$v5Mirror) 56(84) bytes of data.")
            var received = 0
            var totalMs = 0L
            for (seq in 1..count) {
                val rtt = pingHost(resolvedHost)
                if (rtt != null) {
                    received++
                    totalMs += rtt
                    appendLine("64 bytes from $resolvedHost: icmp_seq=$seq ttl=56 time=$rtt ms")
                } else {
                    // Fallback HTTPS timing check (for iOS or blocked ICMP)
                    val t0 = currentTimeMillis()
                    val probe = httpRequest("https://$resolvedHost", method = "HEAD", timeoutMs = 2500)
                    val dt = (currentTimeMillis() - t0).coerceAtLeast(1L)
                    if (probe.error == null) {
                        received++
                        totalMs += dt
                        appendLine("64 bytes from $resolvedHost: tcp_seq=$seq status=${probe.statusCode} time=$dt ms (https probe)")
                    } else {
                        appendLine("Request timeout for icmp_seq $seq")
                    }
                }
                if (seq < count) delay(150)
            }
            val loss = ((count - received) * 100) / count
            appendLine("--- $target ping statistics ---")
            appendLine("$count packets transmitted, $received received, $loss% packet loss")
            if (received > 0) {
                appendLine("avg rtt = ${totalMs / received} ms")
            }
        }
    }

    suspend fun runCurl(args: List<String>): String {
        var headOnly = false
        var urlArg = ""
        for (a in args) {
            when {
                a == "-I" || a == "--head" -> headOnly = true
                a.startsWith("-") -> Unit
                urlArg.isEmpty() -> urlArg = a
            }
        }
        if (urlArg.isEmpty()) return "usage: curl [-I] <url>\n"
        val url = if (urlArg.startsWith("http://") || urlArg.startsWith("https://")) urlArg else "https://$urlArg"
        val res = httpRequest(url = url, method = if (headOnly) "HEAD" else "GET", timeoutMs = 4500, maxBytes = 8192)
        if (res.error != null) {
            return "curl: (6) could not reach $url: ${res.error}\n"
        }
        return buildString {
            if (headOnly) {
                appendLine("HTTP/1.1 ${res.statusCode} ${res.statusMessage}")
                res.headers.forEach { (k, v) -> appendLine("$k: $v") }
                appendLine("x-ipv5-route: ${deterministicIPv5(url).octets.joinToString(".")}")
            } else {
                val preview = res.body.take(3000)
                append(preview)
                if (!preview.endsWith("\n")) appendLine()
                if (res.body.length > 3000) {
                    appendLine("... [truncated ${res.body.length - 3000} bytes for tty0]")
                }
            }
        }
    }

    suspend fun runWhois(args: List<String>): String {
        val domain = args.firstOrNull { !it.startsWith("-") }?.trim()?.lowercase()?.trimEnd('.')
            ?: return "usage: whois <domain>\n"
        val v5 = deterministicIPv5(domain)
        val res = httpRequest("https://rdap.org/domain/${urlEncode(domain)}", timeoutMs = 4500, maxBytes = 32768)
        if (res.error != null || res.statusCode !in 200..299) {
            return buildString {
                appendLine("Domain Name: ${domain.uppercase()}")
                appendLine("RDAP Lookup: unavailable (${res.error ?: "HTTP ${res.statusCode}"})")
                appendLine("IPv5 Allocation: ${v5.octets.joinToString(".")}/40")
                appendLine("IPv5 Registry: Chaos Foundation (MGH Basement)")
            }
        }
        val body = res.body
        val ldhName = extractJsonString(body, "ldhName") ?: domain.uppercase()
        val handle = extractJsonString(body, "handle") ?: "n/a"
        val statuses = extractJsonStringArray(body, "status")
        val nameservers = Regex("\"ldhName\"\\s*:\\s*\"([^\"]+)\"")
            .findAll(body)
            .map { it.groupValues[1] }
            .filter { !it.equals(ldhName, ignoreCase = true) }
            .distinct()
            .take(6)
            .toList()
        val regDate = Regex("\"eventAction\"\\s*:\\s*\"registration\"[^}]*\"eventDate\"\\s*:\\s*\"([^\"]+)\"")
            .find(body)?.groupValues?.get(1)
        val expDate = Regex("\"eventAction\"\\s*:\\s*\"expiration\"[^}]*\"eventDate\"\\s*:\\s*\"([^\"]+)\"")
            .find(body)?.groupValues?.get(1)

        return buildString {
            appendLine("Domain Name: $ldhName")
            appendLine("Registry Domain ID: $handle")
            if (regDate != null) appendLine("Creation Date: $regDate")
            if (expDate != null) appendLine("Expiry Date: $expDate")
            if (statuses.isNotEmpty()) appendLine("Status: ${statuses.take(4).joinToString(", ")}")
            nameservers.forEach { appendLine("Name Server: $it") }
            appendLine("IPv5 Allocation: ${v5.octets.joinToString(".")}/40 (qei:${v5.quantumEntanglementIndex})")
            appendLine("IPv5 Registry: Chaos Foundation")
        }
    }

    suspend fun runTraceroute(args: List<String>, vfs: VirtualFs): String {
        val target = args.firstOrNull { !it.startsWith("-") }?.trim()?.trimEnd('.')
            ?: return "usage: traceroute <host>\n"
        val (_, endpoint) = readResolverServer(vfs)
        val r4 = queryDoh(endpoint, target, "A")
        val realIp = r4.answers.firstOrNull { it.type == "A" }?.data ?: "unreachable"
        val v5Dest = deterministicIPv5(target).octets.joinToString(".")
        return buildString {
            appendLine("traceroute to $target ($realIp | v5:$v5Dest), 30 hops max, 55 byte packets")
            appendLine(" 1  gateway.local (192.168.1.1)  1.4 ms  1.2 ms  1.5 ms")
            appendLine(" 2  eth5-gw.ipv5 (5.5.5.5.1)  4.2 ms  3.9 ms  4.1 ms")
            appendLine(" 3  pdp11-basement.mgh.ipv5 (10.5.0.0.11)  19.69 ms  19.74 ms  19.75 ms")
            appendLine(" 4  radioshack-dumpster.ipv5 (172.16.5.42.99)  42.0 ms  *  41.8 ms")
            appendLine(" 5  miis-relay-077400.ipv5 (198.51.5.127.1)  -0.2 ms  0.1 ms  0.0 ms")
            appendLine(" 6  $target ($realIp | $v5Dest)  24.5 ms  23.9 ms  24.1 ms")
        }
    }

    fun runSs(columns: Int = 80): String {
        if (columns < 64) {
            return """
                NETID  STATE   LOCAL -> PEER (PROC)
                tcp    LISTEN  0.0.0.0:22 -> *:* (sshd-fake)
                udp5   ESTAB   10.5.42.199.13:55551 -> 1.1.1.1.1:53 (ipv5d)
                udp5   LISTEN  0.0.0.0.0:5555 -> *:* (ipv5d)
                miis   ESTAB   10.5.0.0.11:7740 -> radioshack.ipv5:23 (mumps)
                avian  LISTEN  10.11.49.0.5:1149 -> *:* (pigeon-carrierd)
            """.trimIndent() + "\n"
        }
        return """
            Netid   State      Local Address:Port           Peer Address:Port        Process
            tcp     LISTEN     0.0.0.0:22                   0.0.0.0:*                sshd-fake
            udp5    ESTAB      10.5.42.199.13:55551         1.1.1.1.1:53             ipv5d
            udp5    LISTEN     0.0.0.0.0:5555               0.0.0.0.0:*              ipv5d
            miis    ESTAB      10.5.0.0.11:7740             radioshack.ipv5:23       mumps-tree
            avian   LISTEN     10.11.49.0.5:1149            *:*                      pigeon-carrierd
        """.trimIndent() + "\n"
    }

    // Minimal zero-dependency DoH JSON parser
    private fun parseDohJson(json: String): DohResponse {
        val status = Regex("\"Status\"\\s*:\\s*(\\d+)").find(json)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        val answers = mutableListOf<DnsRecord>()
        val answerBlockStart = json.indexOf("\"Answer\"")
        if (answerBlockStart != -1) {
            val arrStart = json.indexOf('[', answerBlockStart)
            if (arrStart != -1) {
                var depth = 0
                var inQ = false
                var objStart = -1
                var i = arrStart
                while (i < json.length) {
                    val c = json[i]
                    if (c == '"' && (i == 0 || json[i - 1] != '\\')) {
                        inQ = !inQ
                    } else if (!inQ) {
                        when (c) {
                            '[' -> depth++
                            ']' -> {
                                depth--
                                if (depth == 0) break
                            }
                            '{' -> if (depth == 1) objStart = i
                            '}' -> if (depth == 1 && objStart != -1) {
                                val obj = json.substring(objStart, i + 1)
                                val name = extractJsonString(obj, "name") ?: ""
                                val typeCode = Regex("\"type\"\\s*:\\s*(\\d+)").find(obj)?.groupValues?.get(1)?.toIntOrNull() ?: 0
                                val ttl = Regex("\"TTL\"\\s*:\\s*(\\d+)").find(obj)?.groupValues?.get(1)?.toIntOrNull() ?: 0
                                val data = extractJsonString(obj, "data") ?: ""
                                if (data.isNotEmpty()) {
                                    answers.add(
                                        DnsRecord(
                                            name = name,
                                            type = TYPE_CODE_TO_NAME[typeCode] ?: "TYPE$typeCode",
                                            ttl = ttl,
                                            data = data
                                        )
                                    )
                                }
                                objStart = -1
                            }
                        }
                    }
                    i++
                }
            }
        }
        return DohResponse(status = status, answers = answers)
    }

    private fun extractJsonString(json: String, key: String): String? {
        val pattern = "\"$key\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\""
        val raw = Regex(pattern).find(json)?.groupValues?.get(1) ?: return null
        return raw.replace("\\\"", "\"").replace("\\\\", "\\")
    }

    private fun extractJsonStringArray(json: String, key: String): List<String> {
        val m = Regex("\"$key\"\\s*:\\s*\\[([^\\]]*)\\]").find(json)?.groupValues?.get(1) ?: return emptyList()
        return Regex("\"([^\"]+)\"").findAll(m).map { it.groupValues[1] }.toList()
    }

    private fun urlEncode(s: String): String {
        val sb = StringBuilder()
        for (b in s.encodeToByteArray()) {
            val c = b.toInt() and 0xFF
            if (c in 'a'.code..'z'.code || c in 'A'.code..'Z'.code || c in '0'.code..'9'.code || c in listOf('-'.code, '_'.code, '.'.code, '~'.code)) {
                sb.append(c.toChar())
            } else {
                sb.append('%')
                sb.append(c.toString(16).uppercase().padStart(2, '0'))
            }
        }
        return sb.toString()
    }
}
