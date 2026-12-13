package net.notipv6.ipv5

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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
