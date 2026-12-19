package net.notipv6.ipv5

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Resources
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.os.BatteryManager
import android.os.Build
import android.os.SystemClock
import android.view.Display
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.URL
import kotlin.math.sqrt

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

actual suspend fun httpRequest(
    url: String,
    method: String,
    headers: Map<String, String>,
    timeoutMs: Int,
    maxBytes: Int
): HttpResult = withContext(Dispatchers.IO) {
    var connection: HttpURLConnection? = null
    try {
        val parsed = URL(url)
        connection = (parsed.openConnection() as HttpURLConnection).apply {
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            requestMethod = method
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "ipv5-os/5.0")
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        val code = connection.responseCode
        val msg = connection.responseMessage ?: ""
        val respHeaders = linkedMapOf<String, String>()
        connection.headerFields.forEach { (k, v) ->
            if (k != null && v != null) {
                respHeaders[k] = v.joinToString(", ")
            }
        }
        val bodyText = if (method.equals("HEAD", ignoreCase = true)) {
            ""
        } else {
            val stream = try {
                if (code in 200..399) connection.inputStream else connection.errorStream
            } catch (_: Exception) {
                connection.errorStream
            }
            if (stream != null) {
                stream.use { input ->
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(4096)
                    var total = 0
                    while (total < maxBytes) {
                        val toRead = minOf(buf.size, maxBytes - total)
                        val n = input.read(buf, 0, toRead)
                        if (n <= 0) break
                        out.write(buf, 0, n)
                        total += n
                    }
                    out.toString("UTF-8")
                }
            } else {
                ""
            }
        }
        HttpResult(
            statusCode = code,
            statusMessage = msg,
            headers = respHeaders,
            body = bodyText
        )
    } catch (ce: CancellationException) {
        throw ce
    } catch (e: Exception) {
        HttpResult(
            statusCode = 0,
            statusMessage = "",
            headers = emptyMap(),
            body = "",
            error = e.message ?: e::class.simpleName ?: "network error"
        )
    } finally {
        connection?.disconnect()
    }
}

actual fun getLocalNetworkInterfaces(): List<LocalNetInterface> {
    val results = mutableListOf<LocalNetInterface>()
    try {
        val ifaces = NetworkInterface.getNetworkInterfaces() ?: return results
        while (ifaces.hasMoreElements()) {
            val nif = ifaces.nextElement()
            val v4 = mutableListOf<String>()
            val v6 = mutableListOf<String>()
            try {
                for (ia in nif.interfaceAddresses) {
                    val addr = ia.address ?: continue
                    val host = addr.hostAddress ?: continue
                    val clean = host.substringBefore('%')
                    val prefix = ia.networkPrefixLength.toInt()
                    when (addr) {
                        is Inet4Address -> v4.add(if (prefix in 0..32) "$clean/$prefix" else clean)
                        is Inet6Address -> v6.add(if (prefix in 0..128) "$clean/$prefix" else clean)
                    }
                }
            } catch (_: Exception) {
                val addrs = nif.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    val clean = (addr.hostAddress ?: continue).substringBefore('%')
                    when (addr) {
                        is Inet4Address -> v4.add(clean)
                        is Inet6Address -> v6.add(clean)
                    }
                }
            }
            if (v4.isEmpty() && v6.isEmpty()) continue
            val mtuVal = try { nif.mtu.takeIf { it > 0 } ?: 1500 } catch (_: Exception) { 1500 }
            val up = try { nif.isUp } catch (_: Exception) { true }
            val loop = try { nif.isLoopback } catch (_: Exception) { false }
            results.add(
                LocalNetInterface(
                    name = nif.name ?: "eth0",
                    isUp = up,
                    isLoopback = loop,
                    mtu = mtuVal,
                    ipv4Addresses = v4,
                    ipv6Addresses = v6
                )
            )
        }
    } catch (_: Exception) {
    }
    return results
}

private fun osStorageFile(key: String): File? {
    val ctx = androidAppContext ?: return null
    val safe = key.replace(Regex("[^a-zA-Z0-9._-]"), "_")
    return File(ctx.filesDir, "ipv5os_$safe.dat")
}

actual fun loadOsStorage(key: String): String? {
    return try {
        val f = osStorageFile(key) ?: return null
        if (f.exists()) f.readText(Charsets.UTF_8) else null
    } catch (_: Exception) {
        null
    }
}

actual fun saveOsStorage(key: String, value: String) {
    try {
        val f = osStorageFile(key) ?: return
        val tmp = File(f.parentFile, "${f.name}.tmp")
        tmp.writeText(value, Charsets.UTF_8)
        if (!tmp.renameTo(f)) {
            f.writeText(value, Charsets.UTF_8)
            tmp.delete()
        }
    } catch (_: Exception) {
    }
}

private fun androidHomeDiskRoot(): File? {
    val ctx = androidAppContext ?: return null
    val ext = try {
        ctx.getExternalFilesDir("home")
    } catch (_: Exception) {
        null
    }
    return ext ?: File(ctx.filesDir, "ipv5_home")
}

private fun resolveAndroidHomeFile(relPath: String): File? {
    val root = androidHomeDiskRoot() ?: return null
    val clean = relPath.trimStart('/')
    if (clean.isEmpty() || clean.split('/').any { it == ".." || it == "." }) return null
    val target = File(root, clean)
    return try {
        val rootCanon = root.canonicalPath
        val targetCanon = target.canonicalPath
        if (targetCanon == rootCanon || targetCanon.startsWith(rootCanon + File.separator)) {
            target
        } else {
            null
        }
    } catch (_: Exception) {
        null
    }
}

actual fun getHomeDiskRootPath(): String {
    return androidHomeDiskRoot()?.absolutePath ?: "(unavailable)"
}

actual fun loadHomeDiskEntries(): List<DiskHomeEntry>? {
    val root = androidHomeDiskRoot() ?: return null
    if (!root.exists() || !root.isDirectory) return null
    val out = mutableListOf<DiskHomeEntry>()
    fun walk(dir: File, prefix: String) {
        val children = dir.listFiles()?.sortedBy { it.name } ?: return
        for (child in children) {
            if (child.name.endsWith(".ipv5tmp")) continue
            val rel = if (prefix.isEmpty()) child.name else "$prefix/${child.name}"
            if (child.isDirectory) {
                out.add(DiskHomeEntry(relPath = rel, isDir = true))
                walk(child, rel)
            } else if (child.isFile) {
                val text = try {
                    child.readText(Charsets.UTF_8)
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

actual fun writeHomeDiskFile(relPath: String, content: String): Boolean {
    return try {
        val root = androidHomeDiskRoot() ?: return false
        if (!root.exists()) root.mkdirs()
        val f = resolveAndroidHomeFile(relPath) ?: return false
        f.parentFile?.mkdirs()
        val tmp = File(f.parentFile, "${f.name}.ipv5tmp")
        tmp.writeText(content, Charsets.UTF_8)
        if (!tmp.renameTo(f)) {
            f.writeText(content, Charsets.UTF_8)
            tmp.delete()
        }
        true
    } catch (_: Exception) {
        false
    }
}

actual fun mkdirHomeDisk(relPath: String): Boolean {
    return try {
        val root = androidHomeDiskRoot() ?: return false
        if (!root.exists()) root.mkdirs()
        val dir = resolveAndroidHomeFile(relPath) ?: return false
        dir.mkdirs() || dir.isDirectory
    } catch (_: Exception) {
        false
    }
}

actual fun deleteHomeDiskPath(relPath: String): Boolean {
    return try {
        val target = resolveAndroidHomeFile(relPath) ?: return false
        if (!target.exists()) true else target.deleteRecursively()
    } catch (_: Exception) {
        false
    }
}

actual fun clearHomeDisk(): Boolean {
    return try {
        val root = androidHomeDiskRoot() ?: return false
        if (root.exists()) {
            root.listFiles()?.forEach { it.deleteRecursively() }
        } else {
            root.mkdirs()
        }
        true
    } catch (_: Exception) {
        false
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

actual fun getDeviceTelemetry(): DeviceTelemetry {
    val ctx = androidAppContext
    val runtime = Runtime.getRuntime()
    val maxMb = runtime.maxMemory() / (1024L * 1024L)
    val usedMb = (runtime.totalMemory() - runtime.freeMemory()) / (1024L * 1024L)
    val uptimeSec = SystemClock.elapsedRealtime() / 1000L
    val days = uptimeSec / 86400L
    val hours = (uptimeSec % 86400L) / 3600L
    val mins = (uptimeSec % 3600L) / 60L
    val uptimeStr = if (days > 0) "${days}d ${hours}h ${mins}m" else "${hours}h ${mins}m"

    val dm = Resources.getSystem().displayMetrics
    val resStr = "${dm.widthPixels}x${dm.heightPixels}"
    val dpi = dm.densityDpi

    var refreshHz = 60
    var tempC: Float? = null
    var voltageMv: Int? = null
    var charging = "unknown"

    if (ctx != null) {
        try {
            val displayMgr = ctx.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
            val rate = displayMgr?.getDisplay(Display.DEFAULT_DISPLAY)?.refreshRate
            if (rate != null && rate > 0f) refreshHz = rate.toInt()
        } catch (_: Exception) {
        }

        try {
            val intent = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val tempTenths = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1) ?: -1
            if (tempTenths > 0) tempC = tempTenths / 10f
            val volt = intent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1) ?: -1
            if (volt > 0) voltageMv = volt
            val plugged = intent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
            charging = when (plugged) {
                BatteryManager.BATTERY_PLUGGED_USB -> "usb tethered"
                BatteryManager.BATTERY_PLUGGED_AC -> "wall ac power"
                BatteryManager.BATTERY_PLUGGED_WIRELESS -> "wireless induction"
                else -> "unplugged (battery)"
            }
        } catch (_: Exception) {
        }
    }

    val mfg = Build.MANUFACTURER.orEmpty().trim()
    val mdl = Build.MODEL.orEmpty().trim()
    val modelDisplay = if (mdl.startsWith(mfg, ignoreCase = true)) mdl else "$mfg $mdl".trim()

    return DeviceTelemetry(
        model = modelDisplay.ifEmpty { "android device" },
        osVersion = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
        cpuCores = runtime.availableProcessors(),
        abi = Build.SUPPORTED_ABIS.firstOrNull() ?: "unknown",
        uptimeFormatted = uptimeStr,
        heapUsedMb = usedMb.coerceAtLeast(1L),
        heapMaxMb = maxMb.coerceAtLeast(1L),
        screenResolution = resStr,
        densityDpi = dpi,
        refreshRateHz = refreshHz,
        batteryTempC = tempC,
        batteryVoltageMv = voltageMv,
        chargingSource = charging
    )
}

@Composable
actual fun rememberLiveSensorReadings(enabled: Boolean): State<LiveSensorReadings> {
    val readings = remember { mutableStateOf(LiveSensorReadings()) }

    DisposableEffect(enabled) {
        val ctx = androidAppContext
        if (!enabled || ctx == null) {
            onDispose { }
        } else {
            val sensorManager = ctx.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
            if (sensorManager == null) {
                onDispose { }
            } else {
                var lastMag: Float? = null
                var lastLight: Float? = null
                var lastPressure: Float? = null
                var lastAccel: Float? = null
                var lastEmitMs = 0L

                val listener = object : SensorEventListener {
                    override fun onSensorChanged(event: SensorEvent) {
                        when (event.sensor.type) {
                            Sensor.TYPE_MAGNETIC_FIELD -> {
                                val x = event.values[0]
                                val y = event.values[1]
                                val z = event.values[2]
                                lastMag = sqrt(x * x + y * y + z * z)
                            }
                            Sensor.TYPE_LIGHT -> {
                                lastLight = event.values[0]
                            }
                            Sensor.TYPE_PRESSURE -> {
                                lastPressure = event.values[0]
                            }
                            Sensor.TYPE_ACCELEROMETER -> {
                                val x = event.values[0]
                                val y = event.values[1]
                                val z = event.values[2]
                                lastAccel = sqrt(x * x + y * y + z * z)
                            }
                        }
                        val now = SystemClock.elapsedRealtime()
                        if (now - lastEmitMs >= 150L) {
                            lastEmitMs = now
                            readings.value = LiveSensorReadings(
                                magneticFluxUt = lastMag,
                                ambientLightLux = lastLight,
                                pressureHpa = lastPressure,
                                accelMagnitude = lastAccel
                            )
                        }
                    }

                    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
                }

                listOf(
                    Sensor.TYPE_MAGNETIC_FIELD,
                    Sensor.TYPE_LIGHT,
                    Sensor.TYPE_PRESSURE,
                    Sensor.TYPE_ACCELEROMETER
                ).forEach { type ->
                    sensorManager.getDefaultSensor(type)?.let { sensor ->
                        sensorManager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
                    }
                }

                onDispose {
                    sensorManager.unregisterListener(listener)
                }
            }
        }
    }

    return readings
}

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    BackHandler(enabled = enabled, onBack = onBack)
}
