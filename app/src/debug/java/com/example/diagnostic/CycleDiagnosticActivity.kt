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
import android.widget.Toast
import io.github.muntashirakon.adb.AbsAdbConnectionManager
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.io.ByteArrayOutputStream
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.cert.Certificate
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Non-exported debug Activity in its own process. No background service, discovery,
 * remote target, arbitrary commands, or persistent pairing credentials.
 */
class CycleDiagnosticActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private var busy = false
    private val deadline = Runnable { abort("Pil tanısı zaman aşımına uğradı.") }

    override fun onCreate(state: Bundle?) {
        super.onCreate(null)
        if (Build.VERSION.SDK_INT < 30 || !Build.MANUFACTURER.equals("samsung", ignoreCase = true)) {
            finish()
            return
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(36, 24, 36, 24)
        }
        val scroll = ScrollView(this)
        scroll.addView(body)
        setContentView(scroll)
        fun label(text: String) = TextView(this).also { it.text = text; body.addView(it) }
        val heading = label("Samsung pil tanısı • test")
        heading.textSize = 23f
        label(
            "\nBu seçenek pil bilgisini yalnız bu telefondan bir kez okur. " +
            "Kullanmak için telefon sahibi Kablosuz hata ayıklamayı açıp açıkça onaylamalıdır. " +
            "Ayrı uygulama veya bilgisayar gerekmez. İstersen Ayarlar ile bu ekranı bölünmüş ekranda aç.\n\n" +
            "1. Geliştirici seçenekleri › Kablosuz hata ayıklama ekranındaki IP ve bağlantı noktası " +
            "satırının sonundaki bağlantı portunu not et. IP adresini bu uygulamaya girme.\n" +
            "2. Aynı ekranda Eşleştirme koduyla cihaz eşleştir’i seç. Açılan penceredeki " +
            "eşleştirme portu ve 6 haneli kodu buraya gir. Kodu kimseyle paylaşma.\n"
        )
        fun digits(hintText: String, max: Int, secret: Boolean = false) =
            EditText(this).also {
                it.hint = hintText
                it.isSingleLine = true
                it.isSaveEnabled = false
                it.importantForAutofill = android.view.View.IMPORTANT_FOR_AUTOFILL_NO
                it.inputType = InputType.TYPE_CLASS_NUMBER or
                    (if (secret) InputType.TYPE_NUMBER_VARIATION_PASSWORD else 0)
                it.filters = arrayOf(InputFilter.LengthFilter(max))
                body.addView(it)
            }
        val connectPort = digits("Bağlantı portu", 5)
        val pairPort = digits("Eşleştirme portu", 5)
        val pin = digits("6 haneli eşleştirme kodu", 6, true)
        val consent = CheckBox(this).also {
            it.text = "Bu telefonda bir kez salt okunur pil tanısına izin veriyorum."
            it.isSaveEnabled = false
            body.addView(it)
        }
        val run = Button(this).also { it.text = "Eşleştir ve pili oku"; body.addView(it) }
        val cancel = Button(this).also { it.text = "Kapat"; body.addView(it) }
        val result = label("")
        result.textSize = 17f
        cancel.setOnClickListener {
            if (busy) abort("Pil tanısı iptal edildi.") else finish()
        }
        run.setOnClickListener {
            val a = pairPort.text.toString().toIntOrNull()
            val b = connectPort.text.toString().toIntOrNull()
            val code = pin.text.toString()
            if (!consent.isChecked || a == null || b == null ||
                a !in 1024..65535 || b !in 1024..65535 || a == b ||
                !code.matches(Regex("[0-9]{6}")) || busy) {
                result.text = "İki farklı portu, 6 haneli kodu ve onay kutusunu kontrol et."
                return@setOnClickListener
            }
            busy = true
            run.isEnabled = false
            pin.text.clear()
            result.text = "Yalnız bu telefondaki pil verisi okunuyor…"
            handler.postDelayed(deadline, 30_000)
            Thread({
                // Do not log the code, raw diagnostics, or transport exceptions.
                val reading = try { readBattery(a, b, code) } catch (_: Exception) { null }
                handler.post {
                    if (isFinishing || !busy) return@post
                    handler.removeCallbacks(deadline)
                    busy = false
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    pairPort.isEnabled = false
                    connectPort.isEnabled = false
                    pin.isEnabled = false
                    consent.isEnabled = false
                    result.text = if (reading == null) {
                        "Pil tanısı tamamlanamadı. Kodun süresini ve iki portu kontrol et."
                    } else {
                        val exact = reading.count?.toString() ?: "Bildirilmedi"
                        val approx = reading.samsungEstimate?.let {
                            String.format(Locale.getDefault(), "%.2f", it)
                        } ?: "Bildirilmedi"
                        "Donanım sayacı (Android sistem tanısı): $exact\n" +
                            "Samsung tüketiminden hesaplanan eşdeğer döngü: $approx"
                    }.plus("\n\nİşin bitince Kablosuz hata ayıklamayı kapat ve ScreenPulse Battery Test eşleşmesini unut.")
                }
            }, "screenpulse-cycle-once").apply { isDaemon = true; start() }
        }
    }

    private fun abort(message: String) {
        handler.removeCallbacks(deadline)
        Toast.makeText(applicationContext,
            "$message Kablosuz hata ayıklamayı kapatıp eşleşmeyi unut.", Toast.LENGTH_LONG).show()
        finish()
        // Dedicated debug process; this also stops a stuck library socket handshake.
        Process.killProcess(Process.myPid())
    }

    override fun onDestroy() {
        handler.removeCallbacks(deadline)
        if (busy) Process.killProcess(Process.myPid())
        super.onDestroy()
    }

    private fun readBattery(pairPort: Int, connectPort: Int, code: String): CycleReading {
        LocalBatteryConnection().use { adb ->
            check(adb.pair(pairPort, code))
            check(adb.connect(connectPort))
            adb.openStream("shell:dumpsys battery").use { stream ->
                val input = stream.openInputStream()
                val buffer = ByteArray(4096)
                val out = ByteArrayOutputStream()
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    check(out.size() + n <= 65_536)
                    out.write(buffer, 0, n)
                }
                return CycleDump.parse(out.toString("UTF-8"))
            }
        }
    }
}

/** Uses the established library's Android pairing and stock JCA credentials. */
private class LocalBatteryConnection : AbsAdbConnectionManager() {
    private val keys = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
    private val adbCertificate: Certificate

    init {
        setApi(Build.VERSION.SDK_INT)
        setHostAddress("127.0.0.1")
        setTimeout(10, TimeUnit.SECONDS)
        setThrowOnUnauthorised(true)
        val name = X500Name("CN=ScreenPulse Battery Test")
        val now = System.currentTimeMillis()
        val serial = BigInteger(96, SecureRandom()).setBit(95)
        val builder = JcaX509v3CertificateBuilder(
            name, serial, Date(now - 60_000), Date(now + 86_400_000), name, keys.public
        )
        adbCertificate = JcaX509CertificateConverter().getCertificate(
            builder.build(JcaContentSignerBuilder("SHA256withRSA").build(keys.private))
        )
    }

    override fun getPrivateKey(): PrivateKey = keys.private
    override fun getCertificate(): Certificate = adbCertificate
    override fun getDeviceName(): String = "ScreenPulse Battery Test"
}
