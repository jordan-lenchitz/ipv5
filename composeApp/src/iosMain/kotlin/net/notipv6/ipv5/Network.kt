package net.notipv6.ipv5

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import platform.Foundation.*
import platform.UIKit.UIDevice
import platform.UIKit.UIDeviceBatteryState
import platform.UIKit.UIScreen
import platform.posix.*
import kotlinx.cinterop.*

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
actual suspend fun fetchIp(v6: Boolean): String = withContext(Dispatchers.Default) {
    try {
        val urlString = if (v6) "https://api64.ipify.org" else "https://api.ipify.org"
        val url = NSURL.URLWithString(urlString)
        val data = NSData.dataWithContentsOfURL(url!!)
        val ip = NSString.create(data = data!!, encoding = NSUTF8StringEncoding) as String
        
        if (v6 && !ip.contains(":")) {
            val parts = ip.split(".")
            if (parts.size == 4) {
                val hexParts = parts.map { it.toIntOrNull()?.toString(16)?.padStart(2, '0') ?: "00" }
                "2001:db8:85a3:8d3:1319:8a2e:${hexParts[0]}${hexParts[1]}:${hexParts[2]}${hexParts[3]} (Realn't)"
            } else {
                "Not Found (Your ISP is weak)"
            }
        } else {
            ip
        }
    } catch (e: Exception) {
        "Unavailable"
    }
}

actual suspend fun pingHost(host: String): Long? {
    // Ping is complex on iOS without raw sockets or external libs.
    // Returning null for now.
    return null
}

@OptIn(ExperimentalForeignApi::class, UnsafeNumber::class, BetaInteropApi::class)
actual suspend fun resolveDns(domain: String): String? = withContext(Dispatchers.Default) {
    memScoped {
        val hints = alloc<addrinfo>()
        hints.ai_family = AF_UNSPEC
        hints.ai_socktype = SOCK_STREAM
        
        val result = allocPointerTo<addrinfo>()
        if (getaddrinfo(domain, null, hints.ptr, result.ptr) == 0) {
            val res = result.value!!
            val host = allocArray<ByteVar>(NI_MAXHOST)
            
            val resultIp = if (getnameinfo(res.pointed.ai_addr, res.pointed.ai_addrlen, host, NI_MAXHOST.toUInt(), null, 0u, NI_NUMERICHOST) == 0) {
                host.toKString()
            } else {
                null
            }
            
            freeaddrinfo(res)
            resultIp
        } else {
            null
        }
    }
}

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
actual suspend fun httpRequest(
    url: String,
    method: String,
    headers: Map<String, String>,
    timeoutMs: Int,
    maxBytes: Int
): HttpResult = suspendCancellableCoroutine { cont ->
    val nsUrl = NSURL.URLWithString(url)
    if (nsUrl == null) {
        cont.resume(HttpResult(0, "", emptyMap(), "", error = "invalid url"))
        return@suspendCancellableCoroutine
    }
    val req = NSMutableURLRequest(uRL = nsUrl).apply {
        setHTTPMethod(method)
        setTimeoutInterval(timeoutMs.toDouble() / 1000.0)
        setValue("ipv5-os/5.0", forHTTPHeaderField = "User-Agent")
        headers.forEach { (k, v) -> setValue(v, forHTTPHeaderField = k) }
    }
    val task = NSURLSession.sharedSession.dataTaskWithRequest(req) { data, response, error ->
        if (!cont.isActive) return@dataTaskWithRequest
        if (error != null) {
            cont.resume(HttpResult(0, "", emptyMap(), "", error = error.localizedDescription))
            return@dataTaskWithRequest
        }
        val httpResp = response as? NSHTTPURLResponse
        val code = httpResp?.statusCode?.toInt() ?: 0
        val respHeaders = linkedMapOf<String, String>()
        httpResp?.allHeaderFields?.forEach { (k, v) ->
            if (k != null && v != null) respHeaders[k.toString()] = v.toString()
        }
        val bodyStr = if (data != null && !method.equals("HEAD", ignoreCase = true)) {
            val truncated = if (data.length.toInt() > maxBytes) {
                data.subdataWithRange(NSMakeRange(0u, maxBytes.toULong()))
            } else {
                data
            }
            (NSString.create(data = truncated, encoding = NSUTF8StringEncoding) as? String) ?: ""
        } else {
            ""
        }
        cont.resume(HttpResult(code, "", respHeaders, bodyStr))
    }
    cont.invokeOnCancellation { task.cancel() }
    task.resume()
}

actual fun getLocalNetworkInterfaces(): List<LocalNetInterface> {
    return listOf(
        LocalNetInterface(
            name = "lo0",
            isUp = true,
            isLoopback = true,
            mtu = 16384,
            ipv4Addresses = listOf("127.0.0.1/8"),
            ipv6Addresses = listOf("::1/128")
        )
    )
}

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
private fun iosStoragePath(key: String): String? {
    val dirs = NSSearchPathForDirectoriesInDomains(NSDocumentDirectory, NSUserDomainMask, true)
    val base = dirs.firstOrNull() as? String ?: return null
    val safe = key.replace(Regex("[^a-zA-Z0-9._-]"), "_")
    return "$base/ipv5os_$safe.dat"
}

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
actual fun loadOsStorage(key: String): String? {
    val path = iosStoragePath(key) ?: return null
    return try {
        NSString.stringWithContentsOfFile(path, encoding = NSUTF8StringEncoding, error = null)
    } catch (_: Exception) {
        null
    }
}

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
actual fun saveOsStorage(key: String, value: String) {
    val path = iosStoragePath(key) ?: return
    try {
        NSString.create(string = value).writeToFile(path, atomically = true, encoding = NSUTF8StringEncoding, error = null)
    } catch (_: Exception) {
    }
}

@OptIn(ExperimentalForeignApi::class)
private fun iosHomeDiskRoot(): String? {
    val dirs = NSSearchPathForDirectoriesInDomains(NSDocumentDirectory, NSUserDomainMask, true)
    val base = dirs.firstOrNull() as? String ?: return null
    return "$base/home"
}

private fun sanitizeRelPath(relPath: String): String? {
    val clean = relPath.trimStart('/')
    if (clean.isEmpty() || clean.split('/').any { it == ".." || it == "." || it.isEmpty() }) return null
    return clean
}

@OptIn(ExperimentalForeignApi::class)
actual fun getHomeDiskRootPath(): String {
    return iosHomeDiskRoot() ?: "(unavailable)"
}

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
actual fun loadHomeDiskEntries(): List<DiskHomeEntry>? {
    val root = iosHomeDiskRoot() ?: return null
    val fm = NSFileManager.defaultManager
    memScoped {
        val isDir = alloc<BooleanVar>()
        val exists = fm.fileExistsAtPath(root, isDirectory = isDir.ptr)
        if (!exists || !isDir.value) return null
    }
    val out = mutableListOf<DiskHomeEntry>()
    fun walk(dirPath: String, prefix: String) {
        val names = (fm.contentsOfDirectoryAtPath(dirPath, error = null) as? List<*>)
            ?.mapNotNull { it as? String }
            ?.sorted() ?: return
        for (name in names) {
            val full = "$dirPath/$name"
            val rel = if (prefix.isEmpty()) name else "$prefix/$name"
            val childIsDir = memScoped {
                val flag = alloc<BooleanVar>()
                fm.fileExistsAtPath(full, isDirectory = flag.ptr)
                flag.value
            }
            if (childIsDir) {
                out.add(DiskHomeEntry(relPath = rel, isDir = true))
                walk(full, rel)
            } else {
                val text = try {
                    NSString.stringWithContentsOfFile(full, encoding = NSUTF8StringEncoding, error = null) ?: ""
                } catch (_: Exception) {
                    ""
                }
                out.add(DiskHomeEntry(relPath = rel, isDir = false, content = text))
            }
        }
    }
    walk(root, "")
    return out
}

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
actual fun writeHomeDiskFile(relPath: String, content: String): Boolean {
    val root = iosHomeDiskRoot() ?: return false
    val clean = sanitizeRelPath(relPath) ?: return false
    val full = "$root/$clean"
    val parent = full.substringBeforeLast('/')
    val fm = NSFileManager.defaultManager
    return try {
        fm.createDirectoryAtPath(parent, withIntermediateDirectories = true, attributes = null, error = null)
        NSString.create(string = content).writeToFile(full, atomically = true, encoding = NSUTF8StringEncoding, error = null)
    } catch (_: Exception) {
        false
    }
}

@OptIn(ExperimentalForeignApi::class)
actual fun mkdirHomeDisk(relPath: String): Boolean {
    val root = iosHomeDiskRoot() ?: return false
    val clean = sanitizeRelPath(relPath) ?: return false
    val fm = NSFileManager.defaultManager
    return try {
        fm.createDirectoryAtPath("$root/$clean", withIntermediateDirectories = true, attributes = null, error = null)
    } catch (_: Exception) {
        false
    }
}

@OptIn(ExperimentalForeignApi::class)
actual fun deleteHomeDiskPath(relPath: String): Boolean {
    val root = iosHomeDiskRoot() ?: return false
    val clean = sanitizeRelPath(relPath) ?: return false
    val fm = NSFileManager.defaultManager
    val full = "$root/$clean"
    return try {
        if (!fm.fileExistsAtPath(full)) true else fm.removeItemAtPath(full, error = null)
    } catch (_: Exception) {
        false
    }
}

@OptIn(ExperimentalForeignApi::class)
actual fun clearHomeDisk(): Boolean {
    val root = iosHomeDiskRoot() ?: return false
    val fm = NSFileManager.defaultManager
    return try {
        if (fm.fileExistsAtPath(root)) {
            fm.removeItemAtPath(root, error = null)
        }
        fm.createDirectoryAtPath(root, withIntermediateDirectories = true, attributes = null, error = null)
    } catch (_: Exception) {
        false
    }
}

actual fun currentTimeMillis(): Long = (NSDate().timeIntervalSince1970 * 1000).toLong()

actual fun exitApp() {
    platform.posix.exit(0)
}

actual fun getBatteryLevel(): Int? {
    val device = UIDevice.currentDevice
    device.batteryMonitoringEnabled = true
    val level = device.batteryLevel
    return if (level < 0f) null else (level * 100f).toInt().coerceIn(0, 100)
}

@OptIn(ExperimentalForeignApi::class)
actual fun getDeviceTelemetry(): DeviceTelemetry {
    val device = UIDevice.currentDevice
    device.batteryMonitoringEnabled = true
    val proc = NSProcessInfo.processInfo
    val uptimeSec = proc.systemUptime.toLong()
    val days = uptimeSec / 86400L
    val hours = (uptimeSec % 86400L) / 3600L
    val mins = (uptimeSec % 3600L) / 60L
    val uptimeStr = if (days > 0) "${days}d ${hours}h ${mins}m" else "${hours}h ${mins}m"

    val screen = UIScreen.mainScreen
    val scale = screen.scale
    val maxFps = screen.maximumFramesPerSecond.toInt().coerceAtLeast(60)
    val charging = when (device.batteryState) {
        UIDeviceBatteryState.UIDeviceBatteryStateCharging -> "charging"
        UIDeviceBatteryState.UIDeviceBatteryStateFull -> "full (tethered)"
        UIDeviceBatteryState.UIDeviceBatteryStateUnplugged -> "unplugged (battery)"
        else -> "unknown"
    }

    val totalMemMb = (proc.physicalMemory / (1024uL * 1024uL)).toLong()

    return DeviceTelemetry(
        model = device.model,
        osVersion = "${device.systemName} ${device.systemVersion}",
        cpuCores = proc.processorCount.toInt(),
        abi = "arm64",
        uptimeFormatted = uptimeStr,
        heapUsedMb = 0L,
        heapMaxMb = totalMemMb.coerceAtLeast(1L),
        screenResolution = "${scale.toInt()}x retina",
        densityDpi = (scale * 160.0).toInt(),
        refreshRateHz = maxFps,
        batteryTempC = null,
        batteryVoltageMv = null,
        chargingSource = charging
    )
}

@Composable
actual fun rememberLiveSensorReadings(enabled: Boolean): State<LiveSensorReadings> {
    return remember { mutableStateOf(LiveSensorReadings()) }
}

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    // No hardware back button on iOS
}
