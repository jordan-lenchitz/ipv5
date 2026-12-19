package net.notipv6.ipv5

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State

data class DeviceTelemetry(
    val model: String,
    val osVersion: String,
    val cpuCores: Int,
    val abi: String,
    val uptimeFormatted: String,
    val heapUsedMb: Long,
    val heapMaxMb: Long,
    val screenResolution: String,
    val densityDpi: Int,
    val refreshRateHz: Int,
    val batteryTempC: Float?,
    val batteryVoltageMv: Int?,
    val chargingSource: String
)

data class LiveSensorReadings(
    val magneticFluxUt: Float? = null,
    val ambientLightLux: Float? = null,
    val pressureHpa: Float? = null,
    val accelMagnitude: Float? = null
)

data class HttpResult(
    val statusCode: Int,
    val statusMessage: String,
    val headers: Map<String, String>,
    val body: String,
    val error: String? = null
)

data class LocalNetInterface(
    val name: String,
    val isUp: Boolean,
    val isLoopback: Boolean,
    val mtu: Int,
    val ipv4Addresses: List<String>,
    val ipv6Addresses: List<String>
)

expect suspend fun fetchIp(v6: Boolean): String
expect suspend fun pingHost(host: String): Long?
expect suspend fun resolveDns(domain: String): String?
expect suspend fun httpRequest(
    url: String,
    method: String = "GET",
    headers: Map<String, String> = emptyMap(),
    timeoutMs: Int = 4500,
    maxBytes: Int = 65536
): HttpResult
expect fun getLocalNetworkInterfaces(): List<LocalNetInterface>
data class DiskHomeEntry(
    val relPath: String,
    val isDir: Boolean,
    val content: String = ""
)

expect fun loadOsStorage(key: String): String?
expect fun saveOsStorage(key: String, value: String)
expect fun getHomeDiskRootPath(): String
expect fun loadHomeDiskEntries(): List<DiskHomeEntry>?
expect fun writeHomeDiskFile(relPath: String, content: String): Boolean
expect fun mkdirHomeDisk(relPath: String): Boolean
expect fun deleteHomeDiskPath(relPath: String): Boolean
expect fun clearHomeDisk(): Boolean
expect fun currentTimeMillis(): Long
expect fun exitApp()
expect fun getBatteryLevel(): Int?
expect fun getDeviceTelemetry(): DeviceTelemetry

@Composable
expect fun rememberLiveSensorReadings(enabled: Boolean = true): State<LiveSensorReadings>

@Composable
expect fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit)
