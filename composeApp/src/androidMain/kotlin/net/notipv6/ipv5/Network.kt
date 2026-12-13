package net.notipv6.ipv5

import android.content.Context
import android.os.BatteryManager
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL

private var androidAppContext: Context? = null

internal fun initAndroidPlatform(context: Context) {
    androidAppContext = context.applicationContext
}

actual suspend fun fetchIp(v6: Boolean): String = withContext(Dispatchers.IO) {
    var connection: HttpURLConnection? = null
    try {
        val url = if (v6) "https://api64.ipify.org" else "https://api.ipify.org"
        connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 4000
            readTimeout = 4000
            requestMethod = "GET"
        }
        val ip = connection.inputStream.bufferedReader().use { it.readText().trim() }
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
    } finally {
        connection?.disconnect()
    }
}

actual suspend fun pingHost(host: String): Long? = withContext(Dispatchers.IO) {
    val sanitized = host.trim()
    if (sanitized.isEmpty() || !sanitized.matches(Regex("^[a-zA-Z0-9.:\\-]+$"))) {
        return@withContext null
    }
    var process: Process? = null
    try {
        process = ProcessBuilder("ping", "-c", "1", "-W", "2", sanitized)
            .redirectErrorStream(true)
            .start()
        val output = process.inputStream.bufferedReader().use { it.readText() }
        val match = "time=([\\d.]+)".toRegex().find(output)
        match?.groupValues?.get(1)?.toDoubleOrNull()?.toLong()
    } catch (e: Exception) {
        null
    } finally {
        process?.destroy()
    }
}

actual suspend fun resolveDns(domain: String): String? = withContext(Dispatchers.IO) {
    val sanitized = domain.trim()
    if (sanitized.isEmpty()) return@withContext null
    try {
        InetAddress.getByName(sanitized).hostAddress
    } catch (e: Exception) {
        null
    }
}

actual fun currentTimeMillis(): Long = System.currentTimeMillis()

actual fun exitApp() {
    kotlin.system.exitProcess(0)
}

actual fun getBatteryLevel(): Int? {
    val ctx = androidAppContext ?: return null
    return try {
        val bm = ctx.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager ?: return null
        val pct = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        if (pct in 0..100) pct else null
    } catch (e: Exception) {
        null
    }
}

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    BackHandler(enabled = enabled, onBack = onBack)
}
