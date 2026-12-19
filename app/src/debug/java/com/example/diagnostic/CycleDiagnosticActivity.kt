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
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.cert.Certificate
import java.util.Date
import java.util.concurrent.TimeUnit

/**
 * Non-exported debug Activity in its own process. No background service,
 * remote target, arbitrary commands, or persistent pairing credentials.
 */
class CycleDiagnosticActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private var busy = false
    private var discovery: LocalNsd? = null
    @Volatile private var stage = Stage.PAIR
    private lateinit var result: TextView
    private lateinit var cancel: Button
    private val deadline = Runnable {
        if (busy) {
            // Release a blocking request immediately by stopping only the isolated test process.
            abort("${stage.label} · Zaman aşımı.")
        }
    }

    private fun render(outcome: Diagnostic? = null) {
        val lines = Stage.entries.joinToString("\n") { statusLine(it, outcome, stage) }
        val info = when (outcome) {
            is Diagnostic.Success -> {
                val value = BatteryResult(outcome.reading.count, outcome.reading.samsungEstimate, outcome.source, System.currentTimeMillis())
                setResult(RESULT_OK, value.asIntent())
                cancel.text = "Ana ekrana dön"
                value.summary() + "\nEşdeğer döngü, Samsung’un birikmiş pil kullanımından hesaplanır."
            }
            is Diagnostic.Failed -> if (outcome.denied) "Android erişime izin vermedi." else when (outcome.at) {
                Stage.PAIR -> "Android’in eşleştirme penceresi açık kalmalı. Geçici kodu oradan al."
                Stage.CONNECT -> "Eşleştirme tamamlandı. Telefonun yerel bağlantısı doğrulanamadı veya artık erişilebilir değil."
                Stage.READ -> "Okuma tamamlanamadı. Eksik bir yanıt sayaç olarak gösterilmez."
            }
            Diagnostic.NoData -> "Android geçerli bir donanım sayacı veya Samsung kullanım değeri bildirmedi."
            null -> "Tanı sürerken bu ekranı açık tut."
        }
        result.text = "$lines\n\n$info" + if (outcome == null) "" else
            "\n\nKablosuz hata ayıklamada ScreenPulse Battery Test eşleşmesini unut ve hata ayıklamayı kapat."
        result.post { (result.parent?.parent as? ScrollView)?.fullScroll(ScrollView.FOCUS_DOWN) }
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(null)
        if (Build.VERSION.SDK_INT < 30 || !Build.MANUFACTURER.equals("samsung", ignoreCase = true)) {
            finish()
            return
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        val unit = resources.displayMetrics.density
        fun dp(n: Int) = (n * unit).toInt()
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(12), dp(20), dp(24))
        }
        val scroll = ScrollView(this)
        scroll.setOnApplyWindowInsetsListener { view, insets ->
            val safe = insets.getInsets(android.view.WindowInsets.Type.systemBars() or
                android.view.WindowInsets.Type.displayCutout() or android.view.WindowInsets.Type.ime())
            view.setPadding(safe.left, safe.top, safe.right, safe.bottom)
            insets
        }
        scroll.addView(body)
        setContentView(scroll)
        fun label(text: String) = TextView(this).also { it.text = text; body.addView(it) }
        val heading = label("Samsung pil tanısı · Tek Okuma Testi")
        heading.setTypeface(heading.typeface, android.graphics.Typeface.BOLD)
        heading.textSize = 23f
        label(
            "\nBu seçenek pil bilgisini yalnız bu telefondan bir kez okur. " +
            "Kullanmak için telefon sahibi Kablosuz hata ayıklamayı açıp açıkça onaylamalıdır. " +
            "Eşleştirme Android hata ayıklama yetkisi verir. ScreenPulse yalnızca pil tanısını okur. Kod ve ham yanıt saklanmaz; yalnız son başarılı sayı, kaynağı ve saati bu telefonda kalır. Uygulamaya kalıcı sistem izni verilmez.\n\n" +
            "1. Wi-Fi açıkken bu ekranı Android Ayarları ile bölünmüş ekranda aç. Kablosuz hata ayıklamayı aç.\n" +
            "2. Aşağıdaki onayı işaretleyip Telefonda ara’ya dokun. Ardından Ayarlar’da Eşleştirme koduyla cihaz eşleştir’i aç.\n" +
            "3. Yalnızca 6 haneli kodu yaz; kod penceresini açık tut. Kodu kimseyle paylaşma.\n"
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
        val pin = digits("6 haneli eşleştirme kodu", 6, true)
        val consent = CheckBox(this).also {
            it.text = "Bu telefonda bir kez salt okunur pil tanısına izin veriyorum."
            it.isSaveEnabled = false
            body.addView(it)
        }
        val search = Button(this).also { it.text = "Telefonda ara"; body.addView(it) }
        val run = Button(this).also { it.text = "Eşleştir ve pili oku"; body.addView(it) }
        cancel = Button(this).also { it.text = "Kapat"; body.addView(it) }
        result = label("")
        result.textSize = 17f
        result.setPadding(0, dp(12), 0, dp(8))
        result.accessibilityLiveRegion = android.view.View.ACCESSIBILITY_LIVE_REGION_POLITE
        cancel.setOnClickListener {
            if (busy) abort("Pil tanısı iptal edildi.") else finish()
        }
        search.setOnClickListener {
            if (!consent.isChecked || busy) {
                result.text = "Önce izin kutusunu işaretle."
                return@setOnClickListener
            }
            discovery?.stop()
            pin.text.clear()
            val session = LocalNsd(this, handler) {
                if (!busy && !isFinishing) result.text = "Telefonun yerel duyuruları doğrulanamadı. Kablosuz hata ayıklamayı kontrol edip yeniden ara."
            }
            discovery = session
            result.text = if (session.start()) "Şimdi Android’de kod penceresini aç. 90 saniye içinde kodu gir; pencereyi açık tut."
                else "Wi-Fi veya yerel keşif hazır değil. Bu adımda bağlantı kurulmadı."
        }
        run.setOnClickListener {
            val code = pin.text.toString()
            if (!consent.isChecked || !code.matches(Regex("[0-9]{6}")) || busy) {
                result.text = "6 haneli kodu ve izin kutusunu kontrol et."
                result.post { scroll.fullScroll(ScrollView.FOCUS_DOWN) }
                return@setOnClickListener
            }
            val session = discovery
            val ports = session?.select()
            if (session == null || ports == null) {
                result.text = "Telefonun iki yerel duyurusu henüz tekil ve güncel değil. Birkaç saniye sonra tekrar dene; gerekirse aramayı yenile. Bağlantı kurulmadı."
                return@setOnClickListener
            }
            busy = true
            run.isEnabled = false
            pin.text.clear()
            listOf(search, pin, consent).forEach { it.isEnabled = false }
            window.decorView.clearFocus()
            window.insetsController?.hide(android.view.WindowInsets.Type.ime())
            render()
            handler.postDelayed(deadline, 30_000)
            Thread({
                val outcome = try {
                    check(session.select() == ports)
                    readBattery(ports.pair, ports.connect, code) { session.connectStillValid(ports.connect) }
                } catch (_: java.net.SocketTimeoutException) {
                    Diagnostic.Failed(stage, timeout = true)
                } catch (_: SecurityException) {
                    Diagnostic.Failed(stage, denied = true)
                } catch (_: Exception) {
                    Diagnostic.Failed(stage)
                }
                handler.post {
                    if (isFinishing || !busy) return@post
                    handler.removeCallbacks(deadline)
                    busy = false
                    discovery?.stop()
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    render(outcome)
                }
            }, "screenpulse-cycle-once").apply { isDaemon = true; start() }
        }
    }

    private fun advance(next: Stage) {
        stage = next
        handler.post { if (busy && !isFinishing) render() }
    }

    override fun onStop() {
        super.onStop()
        if (busy) abort("Pil tanısı durduruldu.")
        discovery?.stop()
    }

    private fun abort(message: String) {
        handler.removeCallbacks(deadline)
        discovery?.stop()
        Toast.makeText(applicationContext,
            "$message Kablosuz hata ayıklamayı kapatıp eşleşmeyi unut.", Toast.LENGTH_LONG).show()
        finish()
        // Dedicated debug process; this also stops a stuck library socket handshake.
        Process.killProcess(Process.myPid())
    }

    override fun onDestroy() {
        handler.removeCallbacks(deadline)
        discovery?.stop()
        if (busy) Process.killProcess(Process.myPid())
        super.onDestroy()
    }

    private fun readBattery(pairPort: Int, connectPort: Int, code: String, connectAllowed: () -> Boolean): Diagnostic {
        LocalBatteryConnection().use { adb ->
            check(adb.pair(pairPort, code))
            advance(Stage.CONNECT)
            check(connectAllowed())
            check(adb.connect(connectPort))
            advance(Stage.READ)
            return readOneShot(
                primary = {
                    adb.openStream("shell:dumpsys battery").use { stream ->
                        readReport(stream.openInputStream())
                    }
                },
                health = {
                    adb.openStream("shell:dumpsys android.hardware.health.IHealth/default").use { stream ->
                        readReport(stream.openInputStream(), BatterySource.HEALTH)
                    }
                }
            )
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
