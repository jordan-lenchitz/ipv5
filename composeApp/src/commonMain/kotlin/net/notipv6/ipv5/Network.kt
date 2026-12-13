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

expect suspend fun fetchIp(v6: Boolean): String
expect suspend fun pingHost(host: String): Long?
expect suspend fun resolveDns(domain: String): String?
expect fun currentTimeMillis(): Long
expect fun exitApp()
expect fun getBatteryLevel(): Int?
expect fun getDeviceTelemetry(): DeviceTelemetry

@Composable
expect fun rememberLiveSensorReadings(enabled: Boolean = true): State<LiveSensorReadings>

@Composable
expect fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit)
