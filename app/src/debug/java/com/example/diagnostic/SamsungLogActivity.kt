package com.example.diagnostic

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.DocumentsContract
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.example.data.battery.BatteryCycles
import com.example.data.battery.SamsungLog
import com.example.data.repository.SAVED_CYCLES_FILE
import java.io.File
import java.text.DateFormat
import java.util.Date
import java.util.Locale

/**
 * Test build only. Reads the real cycle count from Samsung's own diagnostic report, with no
 * computer, Shizuku, root or Wireless debugging: the person makes the report with *#9900#,
 * picks the "log" folder once, and this screen reads the newest report in it. Nothing is sent
 * anywhere; only the count and the time are kept. The result text can be selected and copied.
 */
class SamsungLogActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var result: TextView
    private val prefs by lazy { getSharedPreferences("samsung_log", MODE_PRIVATE) }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val dp = resources.displayMetrics.density
        fun px(n: Int) = (n * dp).toInt()
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(20), px(12), px(20), px(24))
        }
        val scroll = ScrollView(this)
        scroll.setOnApplyWindowInsetsListener { v, insets ->
            val safe = insets.getInsets(android.view.WindowInsets.Type.systemBars() or android.view.WindowInsets.Type.displayCutout())
            v.setPadding(safe.left, safe.top, safe.right, safe.bottom)
            insets
        }
        scroll.addView(body)
        setContentView(scroll)
        fun label(text: String) = TextView(this).also { it.text = text; it.textSize = 16f; body.addView(it) }
        fun button(text: String, onClick: () -> Unit) =
            Button(this).also { it.text = text; it.setOnClickListener { onClick() }; body.addView(it) }

        label("Samsung döngü sayısı · rapordan okuma").apply {
            textSize = 22f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
        label(
            "\nSamsung gerçek sayıyı kendi tanı raporuna yazıyor. Bilgisayar, Shizuku ya da hata ayıklama gerekmez.\n\n" +
            "1. Aşağıdaki düğmeyle Telefon uygulamasını aç, sona # ekle. Samsung'un tanı menüsü açılır.\n" +
            "2. Menüde önce \"Delete dumpstate/logcat\", sonra \"Run dumpstate/logcat\"a dokun. Rapor 1-2 dakika sürebilir.\n" +
            "3. Bitince \"Copy to sdcard\"a dokun. Rapor telefonun \"log\" klasörüne kopyalanır.\n" +
            "4. Buraya dön. İlk seferde \"log klasörünü seç\" ile o klasörü seç, sonra \"Raporu oku\"ya dokun.\n\n" +
            "Menü açılmazsa Ayarlar › Güvenlik › Otomatik Engelleyici kapalı olmalı.\n"
        )
        button("1. Tanı menüsünü aç (*#9900)") {
            // Pre-filled without the last #: the person presses it, so nothing runs by itself.
            runCatching { startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode("*#9900")))) }
        }
        button("log klasörünü seç") {
            runCatching { startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), PICK_FOLDER) }
        }
        button("Raporu oku") { read() }
        button("Kapat") { finish() }
        result = label("").apply {
            setTextIsSelectable(true)
            setPadding(0, px(12), 0, 0)
            textSize = 17f
        }
        result.text = (if (folder() == null) "log klasörü henüz seçilmedi." else "log klasörü seçili.") + savedLine()
    }

    private fun folder(): Uri? = prefs.getString(KEY_FOLDER, null)?.let(Uri::parse)

    private fun savedLine(): String {
        val count = BatteryCycles.parseSaved(runCatching { File(filesDir, SAVED_CYCLES_FILE).readText() }.getOrNull())
        return if (count > 0) "\nKayıtlı son okuma: $count döngü." else ""
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data
        if (requestCode != PICK_FOLDER || resultCode != RESULT_OK || uri == null) return
        runCatching { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        prefs.edit().putString(KEY_FOLDER, uri.toString()).apply()
        result.text = "Klasör seçildi. Şimdi \"Raporu oku\"ya dokun."
    }

    private fun read() {
        val tree = folder()
        if (tree == null) {
            result.text = "Önce \"log klasörünü seç\" ile log klasörünü seç."
            return
        }
        result.text = "Rapor okunuyor… (büyük bir dosya, birkaç saniye sürebilir)"
        Thread({
            val text = try {
                readNewest(tree)
            } catch (e: SecurityException) {
                "Klasöre erişim izni gitmiş. \"log klasörünü seç\" ile yeniden seç."
            } catch (e: Exception) {
                "Okunamadı: ${e.javaClass.simpleName}."
            }
            handler.post { if (!isFinishing) result.text = text }
        }, "screenpulse-samsung-log").apply { isDaemon = true; start() }
    }

    private data class Doc(val id: String, val name: String, val modified: Long)

    private fun readNewest(tree: Uri): String {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val docs = mutableListOf<Doc>()
        contentResolver.query(
            children,
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_LAST_MODIFIED
            ),
            null, null, null
        )?.use { c ->
            while (c.moveToNext()) docs += Doc(c.getString(0), c.getString(1) ?: "", if (c.isNull(2)) 0L else c.getLong(2))
        }
        val reports = SamsungLog.newestReports(docs, { it.name }, { it.modified })
        if (reports.isEmpty()) {
            return "Bu klasörde Samsung raporu yok (dumpState… dosyası bulunamadı).\n" +
                "Klasördeki dosya sayısı: ${docs.size}. Menüde \"Copy to sdcard\"a dokunduğundan ve doğru klasörü seçtiğinden emin ol."
        }
        // The newest report first; an older one only if the newest has no battery section.
        for (doc in reports.take(3)) {
            val uri = DocumentsContract.buildDocumentUriUsingTree(tree, doc.id)
            val reading = contentResolver.openInputStream(uri)?.use { SamsungLog.parse(it, doc.name) } ?: continue
            File(filesDir, SAVED_CYCLES_FILE).writeText(BatteryCycles.formatSaved(reading.cycles, System.currentTimeMillis()))
            val tr = Locale.forLanguageTag("tr-TR")
            val whenMade = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, tr).format(Date(doc.modified))
            val exact = String.format(tr, "%.2f", reading.usageHundredths / 100.0)
            return "Döngü sayısı: ${reading.cycles} ($exact)\n" +
                (reading.healthPercent?.let { "Pil sağlığı: %$it\n" } ?: "") +
                "Rapor: ${doc.name} · $whenMade\n\n" +
                "Ana ekrandaki Donanım döngüsü kartı bu sayıyı gösterir. Ayarlar › Pil › Pil bilgileri'nde sayı varsa karşılaştır."
        }
        return "Rapor bulundu (${reports.first().name}) ama içinde pil sayacı satırı yok.\n" +
            "Bu telefon raporuna mSavedBatteryUsage yazmıyor olabilir."
    }

    companion object {
        private const val PICK_FOLDER = 41
        private const val KEY_FOLDER = "folder"
    }
}
