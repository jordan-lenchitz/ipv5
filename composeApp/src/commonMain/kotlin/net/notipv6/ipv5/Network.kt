package net.notipv6.ipv5

import androidx.compose.runtime.Composable

expect suspend fun fetchIp(v6: Boolean): String
expect suspend fun pingHost(host: String): Long?
expect suspend fun resolveDns(domain: String): String?
expect fun currentTimeMillis(): Long
expect fun exitApp()
expect fun getBatteryLevel(): Int?

@Composable
expect fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit)
