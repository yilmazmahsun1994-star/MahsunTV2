package com.mahsuntv04

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.webkit.CookieManager
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView

/** Yakalanan videoyu sayfa olmadan, donanım çözücüyle tam ekran oynatır (Media3 ExoPlayer). */
@OptIn(UnstableApi::class)
class OynaticiActivity : Activity() {
    private lateinit var gorunum: PlayerView
    private var oynatici: ExoPlayer? = null
    private var konum = C.TIME_UNSET
    private var oynasin = true

    override fun onCreate(durum: Bundle?) {
        super.onCreate(durum)
        setContentView(R.layout.ekran_oynatici)
        gorunum = findViewById(R.id.oynatici)
        tamEkranYap(window)
        durum?.let { konum = it.getLong("konum", C.TIME_UNSET) }
    }

    override fun onStart() {
        super.onStart()
        val url = intent.dataString ?: return finish()
        val basliklar = intent.getBundleExtra(BASLIKLAR)
            ?.let { b -> b.keySet().associateWith { b.getString(it).orEmpty() } }.orEmpty()

        val http = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setDefaultRequestProperties(basliklar.filterKeys { !it.equals("User-Agent", true) })
        basliklar.entries.firstOrNull { it.key.equals("User-Agent", true) }?.let { http.setUserAgent(it.value) }
        // Çerez her adres için ayrı sorulur; bir sitenin çerezi başka sunucuya gitmez
        val kaynak = ResolvingDataSource.Factory(http) { istek ->
            val cerez = CookieManager.getInstance().getCookie(istek.uri.toString())
            if (cerez.isNullOrEmpty()) istek else istek.withAdditionalHeaders(mapOf("Cookie" to cerez))
        }

        oynatici = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(kaynak))
            .setSeekBackIncrementMs(ATLAMA_MS)
            .setSeekForwardIncrementMs(ATLAMA_MS)
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true,
            )
            .build().also { p ->
                gorunum.player = p
                p.addListener(object : Player.Listener {
                    override fun onPlayerError(hata: PlaybackException) {
                        if (hata.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
                            p.seekToDefaultPosition()
                            p.prepare()
                        } else {
                            Toast.makeText(this@OynaticiActivity, "Video oynatılamadı: ${hata.errorCodeName}", Toast.LENGTH_LONG).show()
                        }
                    }
                })
                val mime = intent.type?.takeIf { it.startsWith("application/") }
                p.setMediaItem(
                    MediaItem.Builder().setUri(url).setMimeType(mime)
                        .setMediaMetadata(MediaMetadata.Builder().setTitle(intent.getStringExtra(BASLIK)).build())
                        .build(),
                )
                if (konum != C.TIME_UNSET) p.seekTo(konum)
                p.playWhenReady = oynasin
                p.prepare()
            }
    }

    override fun onStop() {
        super.onStop()
        oynatici?.let {
            konum = if (it.isCurrentMediaItemLive) C.TIME_UNSET else it.currentPosition
            oynasin = it.playWhenReady
            it.release()
        }
        gorunum.player = null
        oynatici = null
    }

    override fun onSaveInstanceState(durum: Bundle) {
        super.onSaveInstanceState(durum)
        durum.putLong("konum", oynatici?.currentPosition ?: konum)
    }

    override fun dispatchKeyEvent(olay: KeyEvent): Boolean {
        // Denetim çubuğu kapalıyken sağ/sol doğrudan 10 saniye atlar
        val p = oynatici
        if (p != null && !gorunum.isControllerFullyVisible &&
            (olay.keyCode == KeyEvent.KEYCODE_DPAD_LEFT || olay.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT)
        ) {
            if (olay.action == KeyEvent.ACTION_DOWN && p.isCurrentMediaItemSeekable) {
                if (olay.keyCode == KeyEvent.KEYCODE_DPAD_LEFT) p.seekBack() else p.seekForward()
            }
            return true
        }
        if (olay.keyCode == KeyEvent.KEYCODE_BACK) {
            if (gorunum.isControllerFullyVisible && p?.isPlaying == true) {
                if (olay.action == KeyEvent.ACTION_UP) gorunum.hideController()
                return true
            }
            return super.dispatchKeyEvent(olay)
        }
        return gorunum.dispatchKeyEvent(olay) || super.dispatchKeyEvent(olay)
    }

    override fun onWindowFocusChanged(odak: Boolean) {
        super.onWindowFocusChanged(odak)
        if (odak) tamEkranYap(window)
    }

    companion object {
        private const val BASLIKLAR = "basliklar"
        private const val BASLIK = "baslik"
        private const val ATLAMA_MS = 10_000L

        fun niyet(c: Context, v: Video): Intent = Intent(c, OynaticiActivity::class.java)
            .setDataAndType(Uri.parse(v.url), v.tur.mime)
            .putExtra(BASLIK, v.sayfaBasligi)
            .putExtra(BASLIKLAR, Bundle().apply { v.basliklar.forEach { (k, d) -> putString(k, d) } })
    }
}

@Suppress("DEPRECATION")
fun tamEkranYap(pencere: android.view.Window) {
    pencere.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN or
        View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
        View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
        View.SYSTEM_UI_FLAG_LAYOUT_STABLE
}
