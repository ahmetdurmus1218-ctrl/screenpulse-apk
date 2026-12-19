package com.example.cycle

import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import rikka.shizuku.Shizuku

private data class Probe(val android: String, val samsung: String, val local: String, val value: Int?)
private const val SKIP = "Denenmedi"
private const val PERMISSION_REQUEST = 404

class CycleTestActivity : ComponentActivity() {
    private var report by mutableStateOf<Probe?>(null)
    private var shizuku by mutableStateOf(SKIP)
    private var running by mutableStateOf(false)
    private var exact by mutableStateOf<Int?>(null)
    private var estimate by mutableStateOf<String?>(null)
    private var saved by mutableStateOf<SamsungEquivalent?>(null)
    private var permissionReply: Channel<Int>? = null
    private val permissionListener = Shizuku.OnRequestPermissionResultListener { request, result ->
        if (request == PERMISSION_REQUEST) permissionReply?.trySend(result)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Shizuku.addRequestPermissionResultListener(permissionListener)
        saved = SamsungEquivalentStore.read(this)
        setContent {
            MaterialTheme {
                Surface {
                    Column(
                        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)
                            .verticalScroll(rememberScrollState()).padding(22.dp),
                        verticalArrangement = Arrangement.spacedBy(13.dp),
                    ) {
                        Text("Pil döngüsü tanısı · Test 5", style = MaterialTheme.typography.headlineSmall)
                        Text("Önce izin istemeyen yöntemler denenir. Shizuku yalnızca siz seçerseniz ve ilk yöntemler sayı vermezse kullanılır. Veri cihazdan çıkmaz.")
                        Text("1. Android: ${report?.android ?: SKIP}")
                        Text("2. Samsung pil bildirimi: ${report?.samsung ?: SKIP}")
                        Text("3. İzin gerektirmeyen yerel sayaç: ${report?.local ?: SKIP}")
                        Text("4. Shizuku: $shizuku")
                        val count = report?.value ?: exact
                        Text("Cihazın bildirdiği döngü: ${count ?: "—"}")
                        estimate?.let { Text("Bu okumada: ≈$it eşdeğer döngü. Gerçek sayaç değildir.") }
                        saved?.let { Text("Ana ekranda kayıtlı son başarılı okuma: ≈${it.valueLabel()} · ${it.timeLabel()}") }
                        Button(enabled = !running, onClick = ::refresh) { Text("İzin istemeden yeniden kontrol et") }
                        if (report != null && report?.value == null) {
                            OutlinedButton(enabled = !running, onClick = ::optIn) { Text("Shizuku ile bir kez dene") }
                            Text("Shizuku zaten kurulu ve çalışıyor olmalı. Test yalnızca ADB yetkisiyle çalışır; root kullanılmaz. İsterseniz sonrasında Shizuku’dan ScreenPulse erişimini kaldırabilirsiniz.")
                        }
                        OutlinedButton(onClick = { finish() }) { Text("Geri") }
                    }
                }
            }
        }
        refresh()
    }

    override fun onDestroy() {
        Shizuku.removeRequestPermissionResultListener(permissionListener)
        super.onDestroy()
    }

    private fun refresh() {
        if (running) return
        running = true
        lifecycleScope.launch {
            try {
                report = withContext(Dispatchers.IO) { probe() }
                shizuku = SKIP
                exact = null
                estimate = null
            } finally { running = false }
        }
    }

    private fun probe(): Probe {
        val i = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val modern = Build.VERSION.SDK_INT >= 34
        val vendor = Build.MANUFACTURER.equals("samsung", true)
        fun field(key: String) = i?.getIntExtra(key, -1)?.takeIf { it in 1 until Int.MAX_VALUE }
        val a = if (modern) field(BatteryManager.EXTRA_CYCLE_COUNT) else null
        if (a != null) return Probe("Var ($a)", SKIP, SKIP, a)
        val android = if (modern) "Yok / geçerli sayaç gelmedi" else "Denenmedi (Android 14 gerekli)"
        val b = if (vendor) field("cycle_count") else null
        if (b != null) return Probe(android, "Var ($b)", SKIP, b)
        val local = LocalCycle.read()
        return Probe(android, if (vendor) "Yok / geçerli sayaç gelmedi" else "Denenmedi (Samsung değil)",
            if (local.value == null) local.state else "${local.state}, ${local.value}", local.value)
    }

    private fun optIn() {
        if (running || report == null || report?.value != null) return
        running = true
        lifecycleScope.launch {
            try {
                shizuku = "Kontrol ediliyor…"
                exact = null
                estimate = null
                report = withContext(Dispatchers.IO) { probe() }
                if (report?.value != null) { shizuku = SKIP; return@launch }
                if (!Shizuku.pingBinder() || Shizuku.isPreV11()) {
                    shizuku = "Denenmedi: Shizuku çalışmıyor veya sürümü eski."
                    return@launch
                }
                if (Shizuku.getUid() != 2000) {
                    shizuku = "Denenmedi: yalnızca ADB yetkisi kabul edilir."
                    return@launch
                }
                if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
                    if (Shizuku.shouldShowRequestPermissionRationale()) {
                        shizuku = "İzin reddedildi. Shizuku ayarında erişim verilmemiş."
                        return@launch
                    }
                    val reply = Channel<Int>(1)
                    permissionReply = reply
                    try {
                        Shizuku.requestPermission(PERMISSION_REQUEST)
                        if (withTimeout(45_000) { reply.receive() } != PackageManager.PERMISSION_GRANTED ||
                            Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
                            shizuku = "İzin reddedildi."
                            return@launch
                        }
                    } finally { permissionReply = null; reply.cancel() }
                }
                val status = readFromService()
                if (status.startsWith("DATA:")) {
                    val fields = status.split(':', limit = 3)
                    exact = positiveCount(fields.getOrNull(1))
                    val raw = positiveCount(fields.getOrNull(2))
                    val value = withContext(Dispatchers.IO) {
                        SamsungEquivalentStore.save(this@CycleTestActivity, raw, System.currentTimeMillis())
                    }
                    if (value != null) {
                        saved = value
                        estimate = value.valueLabel()
                    }
                    shizuku = if (exact != null) "Var (dumpsys battery: $exact)"
                        else if (estimate != null) "Gerçek sayaç yok; yalnızca tahmin kaynağı var."
                        else "Yok / geçerli sayaç gelmedi"
                } else shizuku = when (status) {
                    "DENIED" -> "Erişim reddedildi."
                    "UID" -> "Denenmedi: yalnızca ADB yetkisi kabul edilir."
                    "TIMEOUT" -> "Zaman aşımı."
                    else -> "Tanı çalıştırılamadı."
                }
            } catch (_: TimeoutCancellationException) { shizuku = "Zaman aşımı." }
            catch (e: CancellationException) { throw e }
            catch (_: SecurityException) { shizuku = "İzin / erişim reddedildi." }
            catch (_: Exception) { shizuku = "Shizuku bağlantısı kurulamadı." }
            finally { running = false }
        }
    }

    private suspend fun readFromService(): String = withTimeout(15_000) {
        val args = Shizuku.UserServiceArgs(ComponentName(this@CycleTestActivity, CycleUserService::class.java))
            .daemon(false).processNameSuffix("cycle_probe").version(205)
        val remote = CompletableDeferred<ICycleService>()
        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
                if (service == null) remote.completeExceptionally(IllegalStateException())
                else remote.complete(ICycleService.Stub.asInterface(service))
            }
            override fun onServiceDisconnected(name: ComponentName?) {
                remote.completeExceptionally(IllegalStateException())
            }
        }
        try {
            Shizuku.bindUserService(args, connection)
            val service = remote.await()
            withContext(Dispatchers.IO) { service.readBattery() }
        } finally { runCatching { Shizuku.unbindUserService(args, connection, true) } }
    }
}
