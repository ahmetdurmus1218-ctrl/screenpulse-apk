package com.example.diagnostic

import android.app.Activity
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.text.InputFilter
import android.text.InputType
import android.view.WindowManager
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.example.data.battery.BatteryCycles
import com.example.data.repository.SAVED_CYCLES_FILE
import io.github.muntashirakon.adb.AbsAdbConnectionManager
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.cert.Certificate
import java.util.Date
import java.util.concurrent.TimeUnit

/**
 * Test build only. One-time setup with the phone's own Wireless debugging (Android 11+), no
 * computer and no Shizuku: pair with the code Android shows, then run only fixed commands:
 * `pm grant <this app> android.permission.DUMP`, `dumpsys battery`, and if that has no count,
 * `dumpsys android.hardware.health.IHealth/default`. After that
 * ScreenPulse reads Samsung's counter itself; the reading made here is saved too. Own process,
 * no stored pairing key (a new key each time), no other commands, nothing sent anywhere.
 */
class CycleGrantActivity : Activity() {
    private enum class Step(val label: String) {
        PAIR("Eşleştirme"), CONNECT("Bağlantı"), GRANT("İzin"), READ("Döngü sayısını okuma")
    }

    private val handler = Handler(Looper.getMainLooper())
    @Volatile private var step = Step.PAIR
    private var busy = false
    private lateinit var result: TextView
    private val deadline = Runnable { if (busy) abort("${step.label}: zaman aşımı.") }

    override fun onCreate(state: Bundle?) {
        super.onCreate(null)
        if (Build.VERSION.SDK_INT < 30) { finish(); return }
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        val dp = resources.displayMetrics.density
        fun px(n: Int) = (n * dp).toInt()
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(20), px(12), px(20), px(24))
        }
        val scroll = ScrollView(this)
        scroll.setOnApplyWindowInsetsListener { v, insets ->
            val safe = insets.getInsets(android.view.WindowInsets.Type.systemBars() or
                android.view.WindowInsets.Type.displayCutout() or android.view.WindowInsets.Type.ime())
            v.setPadding(safe.left, safe.top, safe.right, safe.bottom)
            insets
        }
        scroll.addView(body)
        setContentView(scroll)
        fun label(text: String) = TextView(this).also { it.text = text; body.addView(it) }
        label("Gerçek döngü sayısı · bir kerelik kurulum").apply {
            setTypeface(typeface, android.graphics.Typeface.BOLD); textSize = 22f
        }
        label(statusReport()).apply { setPadding(0, px(8), 0, 0) }
        label(
            "\nBilgisayar ve Shizuku gerekmez. ScreenPulse telefonun kendi Kablosuz hata ayıklamasıyla " +
            "kendine pil raporunu okuma izni verir ve döngü sayısını okur. Bu bir kez yapılır.\n\n" +
            "1. Wi-Fi açık olsun. Geliştirici seçenekleri › Kablosuz hata ayıklama'yı aç. Bu ekranı " +
            "Ayarlar ile bölünmüş ekranda aç.\n" +
            "2. \"IP adresi ve bağlantı noktası\" satırının sonundaki portu Bağlantı portu'na yaz.\n" +
            "3. \"Eşleştirme koduyla cihaz eşleştir\"e dokun. Açılan penceredeki portu ve 6 haneli kodu " +
            "buraya yaz. Pencereyi kapatma, kodu kimseyle paylaşma.\n"
        )
        fun digits(hint: String, max: Int, secret: Boolean = false) = EditText(this).also {
            it.hint = hint
            it.isSingleLine = true
            it.isSaveEnabled = false
            it.importantForAutofill = android.view.View.IMPORTANT_FOR_AUTOFILL_NO
            it.inputType = InputType.TYPE_CLASS_NUMBER or (if (secret) InputType.TYPE_NUMBER_VARIATION_PASSWORD else 0)
            it.filters = arrayOf(InputFilter.LengthFilter(max))
            body.addView(it)
        }
        val connectPort = digits("Bağlantı portu", 5)
        val pairPort = digits("Eşleştirme portu", 5)
        val pin = digits("6 haneli eşleştirme kodu", 6, secret = true)
        val consent = CheckBox(this).also {
            it.text = "ScreenPulse'ın kendine pil raporu okuma izni vermesine izin veriyorum."
            it.isSaveEnabled = false
            body.addView(it)
        }
        val run = Button(this).also { it.text = "Eşleştir ve döngüyü oku"; body.addView(it) }
        val close = Button(this).also { it.text = "Kapat"; body.addView(it) }
        result = label("").apply { textSize = 17f; setPadding(0, px(12), 0, px(8)) }
        result.accessibilityLiveRegion = android.view.View.ACCESSIBILITY_LIVE_REGION_POLITE
        close.setOnClickListener { if (busy) abort("İptal edildi.") else finish() }
        run.setOnClickListener {
            val a = pairPort.text.toString().toIntOrNull()
            val b = connectPort.text.toString().toIntOrNull()
            val code = pin.text.toString()
            if (busy || !consent.isChecked || a == null || b == null || a !in 1024..65535 ||
                b !in 1024..65535 || a == b || !code.matches(Regex("[0-9]{6}"))) {
                result.text = "İki farklı portu, 6 haneli kodu ve onay kutusunu kontrol et."
                return@setOnClickListener
            }
            busy = true
            listOf(connectPort, pairPort, pin, consent, run).forEach { it.isEnabled = false }
            render(null)
            handler.postDelayed(deadline, 30_000)
            Thread({
                val outcome = try { setUp(a, b, code) } catch (e: Exception) { Outcome(failedAt = step) }
                handler.post {
                    if (isFinishing || !busy) return@post
                    handler.removeCallbacks(deadline)
                    busy = false
                    close.text = "Ana ekrana dön"
                    render(outcome)
                }
            }, "screenpulse-cycle-grant").apply { isDaemon = true; start() }
        }
    }

    private data class Outcome(val granted: Boolean = false, val cycles: Int = -1, val failedAt: Step? = null, val from: String = "")

    /** What this phone gives without any setup, so a report from any phone says where it stands. */
    private fun statusReport(): String {
        val battery = registerReceiver(null, android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED))
        val raw = if (Build.VERSION.SDK_INT >= 34) battery?.getIntExtra(BatteryCycles.EXTRA_CYCLE_COUNT, -1) ?: -1 else null
        val dump = checkSelfPermission(android.Manifest.permission.DUMP) == android.content.pm.PackageManager.PERMISSION_GRANTED
        val saved = BatteryCycles.parseSaved(runCatching { File(filesDir, SAVED_CYCLES_FILE).readText() }.getOrNull())
        return listOf(
            "Telefon · ${Build.MANUFACTURER} ${Build.MODEL}",
            "Android · ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            "Sistem sayacı · " + when (raw) { null -> "Android 14 öncesi, yok"; -1 -> "gönderilmedi"; 0 -> "0 gönderildi (geçersiz)"; else -> "$raw" },
            "Pil raporu izni · " + if (dump) "var" else "yok",
            "Kayıtlı okuma · " + if (saved > 0) "$saved" else "yok"
        ).joinToString("\n")
    }

    private fun render(o: Outcome?) {
        val lines = Step.entries.joinToString("\n") { s ->
            val state = when {
                o == null -> if (s < step) "tamam" else if (s == step) "sürüyor…" else "bekliyor"
                o.failedAt != null -> if (s < o.failedAt) "tamam" else if (s == o.failedAt) "olmadı" else "denenmedi"
                s == Step.GRANT -> if (o.granted) "verildi" else "verilmedi"
                s == Step.READ -> if (o.cycles > 0) "${o.cycles}" else "sayı gelmedi"
                else -> "tamam"
            }
            "${s.label} · $state"
        }
        val info = when {
            o == null -> "Bu ekranı açık tut."
            o.failedAt == Step.PAIR -> "Eşleştirme olmadı. Eşleştirme penceresi açık kalmalı, kod ve port o penceredeki olmalı."
            o.failedAt != null -> "${o.failedAt.label} adımında durdu."
            o.cycles > 0 -> "Döngü sayısı: ${o.cycles} (${o.from}). Samsung'da Ayarlar › Pil › Pil bilgileri'nde sayı varsa karşılaştır."
            else -> "Telefon ne pil raporunda ne pil sağlık servisinde döngü sayısı verdi."
        }
        val tail = if (o == null) "" else
            "\n\nKablosuz hata ayıklamayı şimdi kapatabilirsin. Eşleşmiş cihazlarda ScreenPulse'ı unut."
        result.text = "$lines\n\n$info$tail"
        result.post { (result.parent?.parent as? ScrollView)?.fullScroll(ScrollView.FOCUS_DOWN) }
    }

    private fun advance(next: Step) { step = next; handler.post { if (busy && !isFinishing) render(null) } }

    private fun setUp(pairPort: Int, connectPort: Int, code: String): Outcome {
        LocalAdb().use { adb ->
            check(adb.pair(pairPort, code))
            advance(Step.CONNECT)
            check(adb.connect(connectPort))
            advance(Step.GRANT)
            // pm prints nothing on success and an error line otherwise.
            val grantOut = adb.openStream("shell:pm grant $packageName android.permission.DUMP")
                .use { readAll(it.openInputStream()) }
            val granted = grantOut.isBlank()
            advance(Step.READ)
            val dump = adb.openStream("shell:dumpsys battery").use { readAll(it.openInputStream()) }
            var cycles = BatteryCycles.fromDump(dump)
            var from = "pil raporu"
            if (cycles <= 0) {
                // Phones that don't put it in the battery report may print it in the battery
                // health service's own report ("cycle count: N").
                val hal = runCatching {
                    adb.openStream("shell:dumpsys android.hardware.health.IHealth/default")
                        .use { readAll(it.openInputStream()) }
                }.getOrNull()
                cycles = BatteryCycles.fromDump(hal)
                from = "pil sağlık servisi"
            }
            if (cycles > 0) {
                File(filesDir, SAVED_CYCLES_FILE).writeText(BatteryCycles.formatSaved(cycles, System.currentTimeMillis()))
            }
            return Outcome(granted = granted, cycles = cycles, from = from)
        }
    }

    private fun readAll(input: InputStream): String {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(4096)
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            if (out.size() + n > 256 * 1024) break
            out.write(buf, 0, n)
        }
        return out.toString("UTF-8")
    }

    override fun onStop() {
        super.onStop()
        if (busy) abort("Durduruldu.")
    }

    private fun abort(message: String) {
        handler.removeCallbacks(deadline)
        android.widget.Toast.makeText(applicationContext, "$message Kablosuz hata ayıklamayı kapatabilirsin.", android.widget.Toast.LENGTH_LONG).show()
        finish()
        // Own process: this also ends a stuck pairing socket.
        Process.killProcess(Process.myPid())
    }

    override fun onDestroy() {
        handler.removeCallbacks(deadline)
        if (busy) Process.killProcess(Process.myPid())
        super.onDestroy()
    }
}

/** A fresh key for each setup; nothing is stored, so the pairing can't be reused later. */
private class LocalAdb : AbsAdbConnectionManager() {
    private val keys = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
    private val cert: Certificate

    init {
        setApi(Build.VERSION.SDK_INT)
        setHostAddress("127.0.0.1")
        setTimeout(10, TimeUnit.SECONDS)
        setThrowOnUnauthorised(true)
        val name = X500Name("CN=ScreenPulse Cycle Test")
        val now = System.currentTimeMillis()
        val builder = JcaX509v3CertificateBuilder(
            name, BigInteger(96, SecureRandom()).setBit(95), Date(now - 60_000), Date(now + 86_400_000), name, keys.public
        )
        cert = JcaX509CertificateConverter().getCertificate(builder.build(JcaContentSignerBuilder("SHA256withRSA").build(keys.private)))
    }

    override fun getPrivateKey(): PrivateKey = keys.private
    override fun getCertificate(): Certificate = cert
    override fun getDeviceName(): String = "ScreenPulse Cycle Test"
}
