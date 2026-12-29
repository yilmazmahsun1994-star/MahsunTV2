package com.mahsuntv04

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.app.DownloadManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.os.SystemClock
import android.text.InputType
import android.text.format.DateUtils
import android.view.InputDevice
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.JsResult
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.ServiceWorkerClient
import android.webkit.ServiceWorkerController
import android.webkit.URLUtil
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import java.io.ByteArrayInputStream
import java.util.concurrent.Executors

class MainActivity : Activity(), ImlecDenetleyici.Dinleyici {
    private lateinit var icerik: FrameLayout
    private lateinit var webKutusu: FrameLayout
    private lateinit var anaSayfa: View
    private lateinit var tamEkran: FrameLayout
    private lateinit var panel: View
    private lateinit var menu: LinearLayout
    private lateinit var ilerleme: ProgressBar
    private lateinit var kayanYazi: KayanYaziView
    private lateinit var menuVideo: TextView
    private lateinit var menuKalkan: TextView
    private lateinit var imlec: ImlecDenetleyici
    private var web: WebView? = null

    private val anaIs = Handler(Looper.getMainLooper())
    private val arkaIs = Executors.newSingleThreadExecutor()
    private val engelleyici = ReklamEngelleyici()
    private val yakalayici = VideoYakalayici { anaIs.post { menuSayaclari() } }
    private lateinit var gecmis: GecmisDeposu
    private val ayarlar by lazy { getSharedPreferences("ayarlar", MODE_PRIVATE) }
    private val panelAdaptoru = SatirAdaptoru()
    private val siteAdaptoru = SiteAdaptoru { sayfaAc(it) }
    private val korumaJs by lazy { assets.open("koruma.js").bufferedReader().use { it.readText() } }

    // Ağ iş parçacığından da okunur
    @Volatile private var engelAcik = true
    @Volatile private var izinliSiteler: Set<String> = emptySet()
    @Volatile private var sayfaAlani: String? = null
    @Volatile private var sayfaBasligi = ""

    private var tamEkranGeri: WebChromeClient.CustomViewCallback? = null
    private var sonEngellenen: String? = null
    private var menuAcik = false
    private var kapaniyor = false
    private var sonGeri = 0L
    private var acikPanel: (() -> Unit)? = null
    private var bekleyenIndirme: Video? = null
    private var baslangicJsVar = false

    // ---------------------------------------------------------------- yaşam döngüsü

    override fun onCreate(durum: Bundle?) {
        super.onCreate(durum)
        setContentView(R.layout.ekran_ana)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        tamEkranYap(window)
        altmisHertzIste()

        icerik = findViewById(R.id.icerik)
        webKutusu = findViewById(R.id.webKutusu)
        anaSayfa = findViewById(R.id.anaSayfa)
        tamEkran = findViewById(R.id.tamEkran)
        panel = findViewById(R.id.panel)
        menu = findViewById(R.id.menu)
        ilerleme = findViewById(R.id.ilerleme)
        kayanYazi = findViewById(R.id.kayanYazi)
        gecmis = GecmisDeposu(applicationContext)
        engelAcik = ayarlar.getBoolean(AYAR_ENGEL, true)
        izinliSiteler = ayarlar.getStringSet(AYAR_IZINLI, emptySet()).orEmpty().toSet()

        arkaIs.execute { engelleyici.yukle(assets.open("reklam_alanlari.txt").bufferedReader()) }

        imlec = ImlecDenetleyici(findViewById(R.id.imlec), icerik, this)
        menuyuKur()
        paneliKur()
        anaSayfayiKur()

        val adres = intent.dataString.takeIf { Adresler.webMi(it) }
        if (durum == null) {
            kayanYazi.visibility = View.VISIBLE
            // WebView'in ilk yüklenmesi ana iş parçacığını meşgul eder; yazı ondan sonra kaymaya başlar
            kayanYazi.post {
                if (isDestroyed) return@post
                webOlustur()
                kayanYazi.oynat(getString(R.string.acilis_yazisi), ACILIS_SURESI) { acilisBitti(adres) }
            }
        } else {
            webOlustur()
            durum.getBundle("web")?.let { web?.restoreState(it) }
            acilisBitti(adres ?: durum.getString("url"))
        }
    }

    private fun acilisBitti(adres: String?) {
        kayanYazi.animate().alpha(0f).setDuration(300).withEndAction { kayanYazi.visibility = View.GONE }.start()
        if (adres != null) sayfaAc(adres) else anaSayfayiGoster()
        imlec.goster()
    }

    /** Kapanış yazısı kaydıktan sonra uygulamayı kapatır */
    private fun kapat() {
        if (kapaniyor) return
        kapaniyor = true
        menuGoster(false)
        imlec.sakla()
        tamEkrandanCik()
        web?.run { stopLoading(); loadUrl("about:blank") }
        CookieManager.getInstance().flush()
        kayanYazi.animate().cancel()
        kayanYazi.oynat(getString(R.string.kapanis_yazisi), KAPANIS_SURESI) { finishAndRemoveTask() }
    }

    override fun onNewIntent(niyet: Intent) {
        super.onNewIntent(niyet)
        niyet.dataString.takeIf { Adresler.webMi(it) && !kapaniyor }?.let { sayfaAc(it) }
    }

    override fun onSaveInstanceState(durum: Bundle) {
        super.onSaveInstanceState(durum)
        if (anaSayfa.visibility != View.VISIBLE) durum.putString("url", web?.url)
        web?.let { w -> durum.putBundle("web", Bundle().also { w.saveState(it) }) }
    }

    override fun onPause() {
        super.onPause()
        imlec.birak()
        web?.evaluateJavascript("document.querySelectorAll('video,audio').forEach(function(v){v.pause()})", null)
        web?.onPause()
        CookieManager.getInstance().flush()
    }

    override fun onResume() {
        super.onResume()
        web?.onResume()
    }

    override fun onDestroy() {
        anaIs.removeCallbacksAndMessages(null)
        imlec.sakla()
        webiYokEt()
        arkaIs.execute { gecmis.close() }
        arkaIs.shutdown()
        super.onDestroy()
    }

    override fun onWindowFocusChanged(odak: Boolean) {
        super.onWindowFocusChanged(odak)
        if (odak) tamEkranYap(window) else imlec.birak()
    }

    /** Televizyon 24/25/30/50 Hz çıkıştaysa aynı çözünürlüğün 60 Hz kipini ister */
    private fun altmisHertzIste() {
        @Suppress("DEPRECATION") val ekran = windowManager.defaultDisplay
        val simdiki = ekran.mode
        if (simdiki.refreshRate >= 59f) return
        val hedef = ekran.supportedModes
            .filter { it.physicalWidth == simdiki.physicalWidth && it.physicalHeight == simdiki.physicalHeight }
            .filter { it.refreshRate in 59f..61f }
            .maxByOrNull { it.refreshRate } ?: return
        window.attributes = window.attributes.apply { preferredDisplayModeId = hedef.modeId }
    }

    // ---------------------------------------------------------------- kumanda ve imleç

    override fun dispatchKeyEvent(olay: KeyEvent): Boolean {
        val asagi = olay.action == KeyEvent.ACTION_DOWN
        if (kayanYazi.oynuyor) {
            // Tamam veya Geri tuşu yazıyı atlar
            if (olay.action == KeyEvent.ACTION_UP && olay.keyCode in ATLAMA_TUSLARI) kayanYazi.atla()
            return olay.keyCode in ATLAMA_TUSLARI || super.dispatchKeyEvent(olay)
        }
        // Ekran klavyesinin gönderdiği tuşlar yazı alanına aittir
        if (olay.flags and KeyEvent.FLAG_SOFT_KEYBOARD != 0) return super.dispatchKeyEvent(olay)
        when (olay.keyCode) {
            KeyEvent.KEYCODE_BACK -> {
                if (olay.action == KeyEvent.ACTION_UP && !olay.isCanceled) geri()
                return true
            }
            KeyEvent.KEYCODE_MENU -> {
                if (asagi && olay.repeatCount == 0) if (menuAcik) menuyuBirak() else menuyeGit()
                return true
            }
        }
        return imlec.tus(olay) || super.dispatchKeyEvent(olay)
    }

    private fun geri() {
        when {
            menuAcik -> menuyuBirak()
            panel.visibility == View.VISIBLE -> panelKapat()
            tamEkranGeri != null -> tamEkrandanCik()
            anaSayfa.visibility == View.VISIBLE -> {
                val simdi = SystemClock.uptimeMillis()
                if (simdi - sonGeri < 2500) kapat() else mesaj("Kapatmak için Geri tuşuna bir daha basın")
                sonGeri = simdi
            }
            web?.canGoBack() == true -> web?.goBack()
            else -> anaSayfayiGoster()
        }
    }

    /** Fare ve "air mouse" için: gerçek işaretçi sol kenara gelince de tuşlar belirir */
    override fun dispatchGenericMotionEvent(olay: MotionEvent): Boolean {
        if (olay.isFromSource(InputDevice.SOURCE_MOUSE) && !kayanYazi.oynuyor) {
            if (olay.actionMasked == MotionEvent.ACTION_HOVER_MOVE) {
                imlec.sakla()
                imlecTasindi(olay.x, olay.y)
            }
        }
        return super.dispatchGenericMotionEvent(olay)
    }

    override fun imlecTasindi(x: Float, y: Float) {
        if (kapaniyor) return
        if (!menuAcik && x <= SOL_KENAR_DP * resources.displayMetrics.density) menuGoster(true)
        else if (menuAcik && x > menu.width) menuGoster(false)
    }

    /** Tamam tuşuna uzun basmak imleci doğrudan tuşlara götürür */
    override fun uzunBasildi() = menuyeGit()

    override fun gizlenebilirMi() = !menuAcik && panel.visibility != View.VISIBLE && anaSayfa.visibility != View.VISIBLE

    private fun menuyeGit() {
        menuGoster(true)
        imlec.git(32 * resources.displayMetrics.density, icerik.height / 2f)
    }

    private fun menuyuBirak() {
        menuGoster(false)
        imlec.git(menu.width + 24 * resources.displayMetrics.density, imlec.y)
    }

    // ---------------------------------------------------------------- sol tuşlar

    private fun menuyuKur() {
        fun tus(yazi: String, simge: Int, tiklaninca: () -> Unit): TextView {
            val v = LayoutInflater.from(this).inflate(R.layout.satir_menu, menu, false) as TextView
            v.text = yazi
            v.setCompoundDrawablesRelativeWithIntrinsicBounds(simge, 0, 0, 0)
            v.setOnClickListener { tiklaninca() }
            menu.addView(v)
            return v
        }
        tus("Ana sayfa", R.drawable.ic_home) { anaSayfayiGoster() }
        tus("Adres / Ara", R.drawable.ic_search) { adresSor() }
        tus("Geri", R.drawable.ic_arrow_back) { menudenGeri() }
        tus("İleri", R.drawable.ic_arrow_forward) { web?.takeIf { it.canGoForward() }?.let { webiGoster(); it.goForward() } }
        tus("Yenile", R.drawable.ic_refresh) { if (anaSayfa.visibility != View.VISIBLE) web?.reload() }
        tus(getString(R.string.son_kullanilanlar), R.drawable.ic_schedule) { sonlariAc() }
        tus(getString(R.string.gecmis), R.drawable.ic_history) { gecmisiAc() }
        menuVideo = tus("Videolar", R.drawable.ic_video_library) { videolariAc() }
        menuKalkan = tus("Engelleyici", R.drawable.ic_shield) { kalkanAc() }
        tus("Kapat", R.drawable.ic_power_settings_new) { kapat() }
        menuSayaclari()
    }

    private fun menudenGeri() {
        when {
            panel.visibility == View.VISIBLE -> panelKapat()
            anaSayfa.visibility == View.VISIBLE -> if (Adresler.webMi(web?.url)) webiGoster()
            web?.canGoBack() == true -> web?.goBack()
            else -> anaSayfayiGoster()
        }
    }

    private fun menuGoster(goster: Boolean) {
        if (menuAcik == goster) return
        menuAcik = goster
        val disari = -(menu.width.takeIf { it > 0 } ?: 400).toFloat()
        menu.animate().cancel()
        if (goster) {
            menuSayaclari()
            if (menu.visibility != View.VISIBLE) menu.translationX = disari
            menu.visibility = View.VISIBLE
            menu.animate().translationX(0f).setDuration(160).withEndAction(null).start()
        } else {
            menu.animate().translationX(disari).setDuration(160)
                .withEndAction { if (!menuAcik) menu.visibility = View.INVISIBLE }.start()
        }
    }

    private fun menuSayaclari() {
        val v = yakalayici.adet
        menuVideo.text = if (v > 0) "Videolar ($v)" else "Videolar"
        menuVideo.setTextColor(if (v > 0) getColor(R.color.camgobegi) else 0xFFFFFFFF.toInt())
        menuKalkan.text = when {
            !engelAcik -> "Engelleyici kapalı"
            siteIzinli() -> "Bu sitede kapalı"
            else -> engelleyici.sayac.get().let { if (it > 0) "Engellenen: $it" else "Engelleyici" }
        }
    }

    // ---------------------------------------------------------------- ana sayfa ve paneller

    private fun anaSayfayiKur() {
        findViewById<View>(R.id.anaAdres).setOnClickListener { adresSor() }
        findViewById<RecyclerView>(R.id.anaSonlar).apply {
            layoutManager = GridLayoutManager(context, 5)
            itemAnimator = null
            isFocusable = false
            adapter = siteAdaptoru
        }
    }

    private fun anaSayfayiGoster() {
        panelKapat()
        tamEkrandanCik()
        webKutusu.visibility = View.INVISIBLE
        web?.evaluateJavascript("document.querySelectorAll('video,audio').forEach(function(v){v.pause()})", null)
        anaSayfa.visibility = View.VISIBLE
        ilerleme.visibility = View.GONE
        arkadan({ gecmis.sonKullanilanlar(15) }) {
            siteAdaptoru.goster(it)
            findViewById<View>(R.id.anaBos).visibility = if (it.isEmpty()) View.VISIBLE else View.GONE
        }
        imlec.goster()
    }

    private fun webiGoster() {
        panelKapat()
        anaSayfa.visibility = View.GONE
        webKutusu.visibility = View.VISIBLE
        web?.requestFocus()
    }

    private fun sayfaAc(url: String) {
        if (web == null) webOlustur()
        webiGoster()
        web?.loadUrl(url)
    }

    private fun paneliKur() {
        findViewById<RecyclerView>(R.id.panelListe).apply {
            layoutManager = LinearLayoutManager(context)
            itemAnimator = null
            isFocusable = false
            adapter = panelAdaptoru
        }
        panel.setOnClickListener { panelKapat() }
        // Panel açıkken kaydırma ve üzerine gelme olayları arkadaki sayfaya geçmesin
        panel.setOnGenericMotionListener { _, _ -> true }
        menu.setOnGenericMotionListener { _, _ -> true }
        findViewById<View>(R.id.panelKapat).setOnClickListener { panelKapat() }
    }

    private fun panelAc(baslik: String, bos: String, satirlar: List<Satir>, temizle: () -> Unit) {
        findViewById<TextView>(R.id.panelBaslik).text = baslik
        findViewById<TextView>(R.id.panelBos).apply {
            text = bos
            visibility = if (satirlar.isEmpty()) View.VISIBLE else View.GONE
        }
        findViewById<View>(R.id.panelTemizle).apply {
            visibility = if (satirlar.isEmpty()) View.GONE else View.VISIBLE
            setOnClickListener { temizle() }
        }
        panelAdaptoru.goster(satirlar)
        panel.visibility = View.VISIBLE
        imlec.goster()
    }

    private fun panelKapat() {
        panel.visibility = View.GONE
        acikPanel = null
    }

    private fun kayitSatiri(k: GecmisDeposu.Kayit, sil: () -> Unit) = Satir(
        k.baslik, k.url,
        DateUtils.getRelativeDateTimeString(this, k.zaman, DateUtils.MINUTE_IN_MILLIS, DateUtils.WEEK_IN_MILLIS, 0).toString(),
        { sayfaAc(k.url) },
        { arkadan(sil) { acikPanel?.invoke() } },
    )

    private fun gecmisiAc() {
        acikPanel = ::gecmisiAc
        arkadan({ gecmis.gecmis() }) { kayitlar ->
            panelAc(getString(R.string.gecmis), "Geçmiş boş.", kayitlar.map { k -> kayitSatiri(k) { gecmis.sil(k.id) } }) {
                sor("Tüm geçmiş ve son kullanılanlar silinsin mi?", "Sil") { arkadan({ gecmis.hepsiniSil() }) { gecmisiAc() } }
            }
        }
    }

    private fun sonlariAc() {
        acikPanel = ::sonlariAc
        arkadan({ gecmis.sonKullanilanlar(40) }) { kayitlar ->
            panelAc(
                getString(R.string.son_kullanilanlar), "Henüz bir site açılmadı.",
                kayitlar.map { k -> kayitSatiri(k) { gecmis.siteyiSil(k.alan) } },
            ) {
                sor("Tüm geçmiş ve son kullanılanlar silinsin mi?", "Sil") { arkadan({ gecmis.hepsiniSil() }) { sonlariAc() } }
            }
        }
    }

    private fun videolariAc() {
        acikPanel = ::videolariAc
        panelAc(
            "Yakalanan videolar",
            "Bu sayfada henüz video yakalanmadı.\nSayfadaki videoyu bir kez başlatın, sonra buraya dönün.",
            yakalayici.videolar.map { v -> Satir(v.sayfaBasligi.ifBlank { Adresler.alan(v.url).orEmpty() }, v.url, v.tur.etiket, { videoSecenekleri(v) }) },
        ) { yakalayici.temizle(); videolariAc() }
    }

    private fun videoSecenekleri(v: Video) {
        val secenekler = mutableListOf<Pair<String, () -> Unit>>(
            "Oynat" to { startActivity(OynaticiActivity.niyet(this, v)) },
            "Başka oynatıcıda aç (VLC, MX Player...)" to { baskaOynaticidaAc(v) },
        )
        if (v.indirilebilir) secenekler += "İndir" to { indir(v) }
        secenekSor(v.tur.etiket, secenekler)
    }

    private fun baskaOynaticidaAc(v: Video) {
        val niyet = Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(v.url), v.tur.mime)
            .putExtra("title", v.sayfaBasligi)
            .putExtra("headers", v.basliklar.flatMap { listOf(it.key, it.value) }.toTypedArray())
        val secici = Intent.createChooser(niyet, "Oynatıcı seçin")
        try {
            startActivity(secici)
        } catch (_: ActivityNotFoundException) {
            mesaj("Yüklü bir video oynatıcı bulunamadı")
        }
    }

    private fun indir(v: Video) {
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
            checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
        ) {
            bekleyenIndirme = v
            requestPermissions(arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE), 1)
            return
        }
        runCatching {
            val ad = URLUtil.guessFileName(v.url, null, v.tur.mime.takeIf { !it.endsWith("*") })
            val istek = DownloadManager.Request(Uri.parse(v.url))
                .setTitle(ad)
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, ad)
            v.basliklar.forEach { (k, d) -> istek.addRequestHeader(k, d) }
            CookieManager.getInstance().getCookie(v.url)?.let { istek.addRequestHeader("Cookie", it) }
            (getSystemService(DOWNLOAD_SERVICE) as DownloadManager).enqueue(istek)
            mesaj("İndiriliyor: $ad (İndirilenler klasörü)")
        }.onFailure { mesaj("İndirme başlatılamadı: ${it.message}") }
    }

    override fun onRequestPermissionsResult(kod: Int, izinler: Array<out String>, sonuclar: IntArray) {
        val v = bekleyenIndirme.also { bekleyenIndirme = null } ?: return
        if (sonuclar.firstOrNull() == PackageManager.PERMISSION_GRANTED) indir(v) else mesaj("Depolama izni olmadan indirilemez")
    }

    private fun kalkanAc() {
        val alan = sayfaAlani?.let { Adresler.kokAlan(it) }?.takeIf { anaSayfa.visibility != View.VISIBLE }
        val secenekler = mutableListOf<Pair<String, () -> Unit>>()
        secenekler += (if (engelAcik) "Engelleyiciyi kapat" else "Engelleyiciyi aç") to {
            engelAcik = !engelAcik
            ayarlar.edit().putBoolean(AYAR_ENGEL, engelAcik).apply()
            engelDegisti()
        }
        if (engelAcik && alan != null) {
            val izinli = alan in izinliSiteler
            secenekler += (if (izinli) "$alan sitesinde yeniden engelle" else "$alan sitesinde reklamlara izin ver") to {
                izinliSiteler = if (izinli) izinliSiteler - alan else izinliSiteler + alan
                ayarlar.edit().putStringSet(AYAR_IZINLI, izinliSiteler).apply()
                engelDegisti()
            }
        }
        sonEngellenen?.let { u -> secenekler += "Son engellenen pencereyi aç: ${Adresler.alan(u)}" to { sayfaAc(u) } }
        secenekSor("Pop-up ve reklam engelleyici", secenekler)
    }

    private fun engelDegisti() {
        menuSayaclari()
        if (anaSayfa.visibility != View.VISIBLE) web?.reload()
    }

    private fun adresSor() {
        val kutu = EditText(this).apply {
            hint = getString(R.string.adres_ipucu)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            imeOptions = EditorInfo.IME_ACTION_GO
            setSingleLine()
            if (anaSayfa.visibility != View.VISIBLE) setText(web?.url)
            setSelectAllOnFocus(true)
        }
        val b = (20 * resources.displayMetrics.density).toInt()
        val cerceve = FrameLayout(this).apply { setPadding(b, b / 2, b, 0); addView(kutu) }
        fun git() {
            val url = Adresler.adreseCevir(kutu.text.toString())
            if (url != null) sayfaAc(url) else mesaj("Bu adres açılamıyor")
        }
        val pencere = AlertDialog.Builder(this).setTitle("Adres / Ara").setView(cerceve)
            .setPositiveButton("Git") { _, _ -> git() }
            .setNegativeButton("Vazgeç", null).create()
        kutu.setOnEditorActionListener { _, eylem, olay ->
            // Donanım klavyesinde Enter için bas/bırak ayrı gelir; bir kez çalışsın
            if (eylem != EditorInfo.IME_ACTION_GO && olay?.action != KeyEvent.ACTION_DOWN) return@setOnEditorActionListener false
            pencere.dismiss()
            git()
            true
        }
        pencere.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE)
        pencere.show()
        kutu.requestFocus()
    }

    // ---------------------------------------------------------------- WebView

    private fun engelEtkin() = engelAcik && !siteIzinli()

    private fun siteIzinli() = sayfaAlani?.let { Adresler.kokAlan(it) in izinliSiteler } == true

    @SuppressLint("SetJavaScriptEnabled")
    private fun webOlustur() {
        val w = try {
            WebView(this)
        } catch (e: RuntimeException) {
            // Sistem WebView'i yok ya da o an güncelleniyor
            mesaj("Android System WebView bulunamadı. Play Store'dan yükleyip yeniden deneyin.")
            return
        }
        web = w
        w.setBackgroundColor(0xFFFFFFFF.toInt())
        w.isFocusableInTouchMode = true
        w.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
            loadWithOverviewMode = true
            useWideViewPort = true
            setSupportZoom(false)
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            // Yeni pencere istekleri onCreateWindow'a düşsün, orada süzülür
            setSupportMultipleWindows(true)
            javaScriptCanOpenWindowsAutomatically = false
            allowFileAccess = false
            allowContentAccess = false
            userAgentString = masaustuKimligi(userAgentString)
        }
        CookieManager.getInstance().setAcceptThirdPartyCookies(w, true)
        w.addJavascriptInterface(Kopru(), "MahsunTV")
        baslangicJsVar = WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)
        if (baslangicJsVar) WebViewCompat.addDocumentStartJavaScript(w, korumaJs, setOf("*"))
        w.webViewClient = Istemci()
        w.webChromeClient = KromIstemcisi()
        w.setDownloadListener { url, _, _, mime, _ -> indirmeIstegi(url, mime) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            // Desteklemeyen WebView'lerde yalnızca service worker istekleri süzülmez
            runCatching {
                ServiceWorkerController.getInstance().setServiceWorkerClient(object : ServiceWorkerClient() {
                    override fun shouldInterceptRequest(istek: WebResourceRequest) = istegiSuz(istek)
                })
            }
        }
        webKutusu.addView(w, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    private fun webiYokEt() {
        web?.let { webKutusu.removeView(it); it.destroy() }
        web = null
    }

    /** Siteler mobil yerine masaüstü görünümü versin; Chrome sürümü kutudaki gerçek sürümdür */
    private fun masaustuKimligi(asil: String): String {
        val surum = Regex("Chrome/([\\d.]+)").find(asil)?.groupValues?.get(1) ?: return asil
        return "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$surum Safari/537.36"
    }

    /** Ağ iş parçacığında çalışır: reklamı keser, videoyu yakalar */
    private fun istegiSuz(istek: WebResourceRequest): WebResourceResponse? {
        val url = istek.url.toString()
        val alan = Adresler.alan(url)
        if (istek.isForMainFrame) {
            sayfaAlani = alan
            sayfaBasligi = ""
            yakalayici.temizle()
        } else if (engelEtkin() && engelleyici.istekEngellensinMi(alan, sayfaAlani)) {
            engelleyici.sayac.incrementAndGet()
            return WebResourceResponse("text/plain", "utf-8", 403, "Engellendi", emptyMap(), ByteArrayInputStream(ByteArray(0)))
        }
        VideoYakalayici.urldenTur(url)?.let { yakalayici.ekle(url, it, istek.requestHeaders.orEmpty(), sayfaBasligi) }
        return null
    }

    private fun pencereEngellendi(url: String?) {
        engelleyici.sayac.incrementAndGet()
        if (Adresler.webMi(url)) sonEngellenen = url
        menuSayaclari()
        mesaj("Açılır pencere engellendi" + (Adresler.alan(url)?.let { ": $it" } ?: ""))
    }

    private fun indirmeIstegi(url: String, mime: String?) {
        val tur = VideoYakalayici.mimedenTur(mime) ?: VideoYakalayici.urldenTur(url)
        val basliklar = mapOf("User-Agent" to web?.settings?.userAgentString.orEmpty(), "Referer" to web?.url.orEmpty())
        when {
            !Adresler.webMi(url) -> mesaj("Bu dosya indirilemiyor")
            tur != null -> {
                yakalayici.ekle(url, tur, basliklar, sayfaBasligi)
                videoSecenekleri(Video(url, tur, basliklar, sayfaBasligi))
            }
            // Reklamlar kendiliğinden dosya indirtmesin diye her zaman sorulur
            else -> sor("${URLUtil.guessFileName(url, null, mime)} indirilsin mi?\n(${Adresler.alan(url)})", "İndir") {
                indir(Video(url, Video.Tur.DIGER, basliklar, sayfaBasligi))
            }
        }
    }

    /** Sayfadaki koruma.js'in çağırdığı köprü; JavaBridge iş parçacığında çalışır */
    private inner class Kopru {
        @JavascriptInterface
        fun engelAcik(): Boolean = engelEtkin()

        @JavascriptInterface
        fun pencereEngellendi(url: String?) {
            anaIs.post { this@MainActivity.pencereEngellendi(url) }
        }

        @JavascriptInterface
        fun video(url: String?, mime: String?, sayfa: String?) {
            if (url == null || url.length > 4096 || !Adresler.webMi(url)) return
            val tur = VideoYakalayici.urldenTur(url) ?: VideoYakalayici.mimedenTur(mime) ?: return
            val basliklar = buildMap {
                put("User-Agent", kimlik)
                if (Adresler.webMi(sayfa)) put("Referer", sayfa!!)
            }
            yakalayici.ekle(url, tur, basliklar, sayfaBasligi)
        }

        private val kimlik = web?.settings?.userAgentString.orEmpty()
    }

    private inner class Istemci : WebViewClient() {
        override fun shouldInterceptRequest(view: WebView, istek: WebResourceRequest) = istegiSuz(istek)

        override fun shouldOverrideUrlLoading(view: WebView, istek: WebResourceRequest): Boolean {
            val url = istek.url.toString()
            if (!Adresler.webMi(url)) return !url.startsWith("about:") && !url.startsWith("blob:") && !url.startsWith("data:")
            if (istek.isForMainFrame && engelEtkin() &&
                engelleyici.pencereEngellensinMi(Adresler.alan(url), Adresler.alan(view.url))
            ) {
                pencereEngellendi(url)
                return true
            }
            return false
        }

        override fun onPageStarted(view: WebView, url: String, simge: Bitmap?) {
            sayfaAlani = Adresler.alan(url)
            korumaEkle(view)
        }

        override fun onPageCommitVisible(view: WebView, url: String) = korumaEkle(view)

        /**
         * Eski WebView'ler belge başında betik çalıştıramaz. onPageStarted anında ekleme önceki belgeye
         * denk gelebildiği için sonraki aşamalarda yinelenir; betik aynı belgede ikinci kez çalışmaz.
         */
        private fun korumaEkle(view: WebView) {
            if (!baslangicJsVar) view.evaluateJavascript(korumaJs, null)
        }

        override fun doUpdateVisitedHistory(view: WebView, url: String, yenileme: Boolean) {
            if (!Adresler.webMi(url) || kapaniyor) return
            sayfaAlani = Adresler.alan(url)
            if (!yenileme) arkaIs.execute { gecmis.ekle(url) }
        }

        override fun onPageFinished(view: WebView, url: String) {
            korumaEkle(view)
            baslikGeldi(view, view.title)
        }

        override fun onRenderProcessGone(view: WebView, ayrinti: RenderProcessGoneDetail): Boolean {
            // Bellek yetmeyince sistem sayfayı öldürebilir; uygulama kapanmasın, sayfa yeniden açılsın
            val url = view.url
            tamEkrandanCik()
            webiYokEt()
            webOlustur()
            mesaj("Sayfa bellek yetersizliğinden kapandı")
            val anaSayfada = anaSayfa.visibility == View.VISIBLE
            val simdi = SystemClock.uptimeMillis()
            if (!anaSayfada && Adresler.webMi(url) && simdi - sonCokme > 30_000) sayfaAc(url!!) else anaSayfayiGoster()
            sonCokme = simdi
            return true
        }
    }

    private var sonCokme = -30_001L

    private fun baslikGeldi(view: WebView, baslik: String?) {
        val url = view.url
        if (baslik.isNullOrBlank() || !Adresler.webMi(url) || baslik == url) return
        sayfaBasligi = baslik
        arkaIs.execute { gecmis.baslikYaz(url!!, baslik) }
    }

    private inner class KromIstemcisi : WebChromeClient() {
        override fun onProgressChanged(view: WebView, yuzde: Int) {
            ilerleme.progress = yuzde
            ilerleme.visibility = if (yuzde < 100 && anaSayfa.visibility != View.VISIBLE) View.VISIBLE else View.GONE
        }

        override fun onReceivedTitle(view: WebView, baslik: String?) = baslikGeldi(view, baslik)

        /**
         * Sayfa yeni pencere açmak istedi. Uygulamada tek pencere vardır:
         * kullanıcının gerçekten tıkladığı bağlantı aynı pencerede açılır, gerisi pop-up sayılıp engellenir.
         */
        override fun onCreateWindow(view: WebView, iletisim: Boolean, tiklamayla: Boolean, sonuc: Message): Boolean {
            val dokunulan = view.hitTestResult
            val baglanti = dokunulan.extra.takeIf { dokunulan.type == WebView.HitTestResult.SRC_ANCHOR_TYPE }
            if (engelEtkin() && !tiklamayla) {
                pencereEngellendi(null)
                return false
            }
            // Hedef adres ancak yeni pencereye yüklenirken öğrenilir; geçici bir WebView onu yakalar
            val gecici = WebView(this@MainActivity)
            var bitti = false
            fun karar(url: String) {
                if (bitti || url == "about:blank") return
                bitti = true
                anaIs.post { gecici.destroy() }
                val alan = Adresler.alan(url)
                val sayfa = Adresler.alan(view.url)
                val temiz = !engelleyici.pencereEngellensinMi(alan, sayfa)
                val istenen = url == baglanti || Adresler.ayniSite(alan, sayfa)
                when {
                    !Adresler.webMi(url) -> pencereEngellendi(url)
                    !engelEtkin() || (temiz && istenen) -> {
                        webiGoster()
                        view.loadUrl(url, mapOf("Referer" to view.url.orEmpty()))
                    }
                    else -> pencereEngellendi(url)
                }
            }
            gecici.webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(v: WebView, istek: WebResourceRequest): Boolean {
                    karar(istek.url.toString())
                    return true
                }

                override fun onPageStarted(v: WebView, url: String, simge: Bitmap?) {
                    v.stopLoading()
                    karar(url)
                }
            }
            (sonuc.obj as WebView.WebViewTransport).webView = gecici
            sonuc.sendToTarget()
            anaIs.postDelayed({ if (!bitti) { bitti = true; gecici.destroy() } }, 10_000)
            return true
        }

        override fun onShowCustomView(gorunum: View, geri: CustomViewCallback) {
            if (tamEkranGeri != null) {
                geri.onCustomViewHidden()
                return
            }
            tamEkranGeri = geri
            tamEkran.addView(gorunum, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            tamEkran.visibility = View.VISIBLE
            imlec.goster()
        }

        override fun onHideCustomView() = tamEkrandanCik()

        /** "Sayfadan ayrılmak istiyor musunuz?" tuzakları geçilir */
        override fun onJsBeforeUnload(view: WebView, url: String, ileti: String?, sonuc: JsResult): Boolean {
            if (!engelEtkin()) return false
            sonuc.confirm()
            return true
        }

        override fun onPermissionRequest(istek: PermissionRequest) {
            // Kamera/mikrofon verilmez; yalnızca korumalı yayınların resmî şifre çözücüsüne izin var
            val drm = PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID
            if (drm in istek.resources) istek.grant(arrayOf(drm)) else istek.deny()
        }

        override fun getDefaultVideoPoster(): Bitmap = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
    }

    private fun tamEkrandanCik() {
        val geri = tamEkranGeri ?: return
        tamEkranGeri = null
        tamEkran.removeAllViews()
        tamEkran.visibility = View.GONE
        geri.onCustomViewHidden()
    }

    // ---------------------------------------------------------------- yardımcılar

    private fun <T> arkadan(is_: () -> T, sonra: (T) -> Unit) {
        if (arkaIs.isShutdown) return
        arkaIs.execute {
            val sonuc = is_()
            anaIs.post { if (!isDestroyed) sonra(sonuc) }
        }
    }

    private fun mesaj(yazi: String) = Toast.makeText(this, yazi, Toast.LENGTH_SHORT).show()

    private fun sor(soru: String, evet: String, tamam: () -> Unit) {
        AlertDialog.Builder(this).setMessage(soru)
            .setPositiveButton(evet) { _, _ -> tamam() }
            .setNegativeButton("Vazgeç", null).show()
    }

    private fun secenekSor(baslik: String, secenekler: List<Pair<String, () -> Unit>>) {
        AlertDialog.Builder(this).setTitle(baslik)
            .setItems(secenekler.map { it.first }.toTypedArray()) { _, i -> secenekler[i].second() }
            .setNegativeButton("Vazgeç", null).show()
    }

    private companion object {
        const val AYAR_ENGEL = "engel_acik"
        const val AYAR_IZINLI = "izinli_siteler"
        const val ACILIS_SURESI = 4.2f
        const val KAPANIS_SURESI = 3.2f
        const val SOL_KENAR_DP = 3f
        val ATLAMA_TUSLARI = setOf(
            KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_ESCAPE,
        )
    }
}
