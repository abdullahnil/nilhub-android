package net.nilhub.app

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView

fun alanAdi(adres: String) = android.net.Uri.parse(adres).host.orEmpty().removePrefix("www.")

// ---------------------------------------------------------------- Web sayfası
@Composable
fun SiteKart(s: Site, modifier: Modifier = Modifier) {
    val c = LocalContext.current
    Row(modifier.fillMaxWidth().clip(Kose).background(Yuzey).border(1.dp, Color(0x12FFFFFF), Kose).clickable { c.adresAc(s.adres) }.padding(12.dp)) {
        Box(Modifier.size(42.dp).clip(Kose).background(Gecis, alpha = .9f), Alignment.Center) { Metin(s.ad.take(1).uppercase(TR), 19.sp, Zemin, 800) }
        Column(Modifier.padding(start = 12.dp).weight(1f)) {
            Metin(s.ad, 14.5.sp, kalin = 700, satir = 2)
            Metin(alanAdi(s.adres), 12.sp, Turkuaz, 500, 1)
            if (s.aciklama.isNotEmpty()) Metin(s.aciklama, 12.5.sp, Soluk, satir = 3, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

@Composable
fun WebSayfa(veri: Veri) = Column {
    Baslik("Web")
    LazyColumn(contentPadding = PaddingValues(Kenar, 0.dp, Kenar, 28.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        for ((grup, l) in veri.siteler.groupBy { it.grup.ifEmpty { "Diğer" } } + ("Abdullah'ın sayfaları" to veri.baglantilar)) {
            item("g:$grup") { Metin(grup, 18.sp, kalin = 700, modifier = Modifier.padding(top = 10.dp)) }
            items(l, key = { "$grup ${it.adres}" }) { SiteKart(it) }
        }
    }
}

// ---------------------------------------------------------------- uygulama içi tarayıcı
class TarayiciActivity : ComponentActivity() {
    private lateinit var web: WebView
    private var adres by mutableStateOf("")
    private var baslik by mutableStateOf("")
    private var ilerleme by mutableIntStateOf(0)
    private var geriVar by mutableStateOf(false)
    private var hata by mutableStateOf(false)
    private var tam: Pair<View, WebChromeClient.CustomViewCallback>? = null

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.dark(0))
        adres = intent.getStringExtra("adres") ?: return finish()
        web = webKur()
        if (b == null || web.restoreState(b) == null) web.loadUrl(adres)
        setContent { Tema { Ekran() } }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun webKur() = WebView(this).apply {
        layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        settings.builtInZoomControls = true
        settings.displayZoomControls = false
        settings.useWideViewPort = true
        settings.loadWithOverviewMode = true
        setDownloadListener { url, _, _, _, _ -> disariAc(url) }   // indirmeyi telefonun tarayıcısı yapar
        webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
                if (!r.isForMainFrame || r.url.scheme == "https") return false
                // http, mailto, tel…: başka uygulamaya; sayfanın kendi kendine açmasına izin yok
                if (r.hasGesture() && r.url.scheme in setOf("http", "mailto", "tel")) disariAc(r.url.toString())
                return true
            }
            override fun onPageStarted(v: WebView, url: String, i: Bitmap?) { adres = url; hata = false }
            override fun doUpdateVisitedHistory(v: WebView, url: String, yeniden: Boolean) { adres = url; geriVar = v.canGoBack() }
            override fun onReceivedError(v: WebView, r: WebResourceRequest, e: WebResourceError) { if (r.isForMainFrame) hata = true }
            override fun onRenderProcessGone(v: WebView, d: RenderProcessGoneDetail): Boolean { finish(); return true }
        }
        webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(v: WebView, y: Int) { ilerleme = y }
            override fun onReceivedTitle(v: WebView, t: String?) { baslik = t.orEmpty() }
            override fun onShowCustomView(v: View, geri: CustomViewCallback) {
                if (tam != null) return geri.onCustomViewHidden()
                tam = v to geri
                v.setBackgroundColor(android.graphics.Color.BLACK)
                (window.decorView as FrameLayout).addView(v, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                cubuklar(false)
            }
            override fun onHideCustomView() {
                val (v, geri) = tam ?: return
                tam = null
                (window.decorView as FrameLayout).removeView(v); geri.onCustomViewHidden(); cubuklar(true)
            }
        }
    }

    override fun onSaveInstanceState(b: Bundle) { super.onSaveInstanceState(b); web.saveState(b) }
    override fun onPause() { super.onPause(); web.onPause() }
    override fun onResume() { super.onResume(); web.onResume() }
    override fun onDestroy() { super.onDestroy(); if (::web.isInitialized) { (web.parent as? ViewGroup)?.removeView(web); web.destroy() } }
    override fun finish() {
        super.finish()
        @Suppress("DEPRECATION") overridePendingTransition(R.anim.dur, R.anim.alta_cik)
    }

    @Composable
    private fun Ekran() {
        var menu by remember { mutableStateOf(false) }
        BackHandler { if (tam != null) web.webChromeClient?.onHideCustomView() else if (web.canGoBack()) web.goBack() else finish() }
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
            Row(Modifier.fillMaxWidth().height(54.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton({ finish() }) { Icon(Icons.Rounded.Close, "Kapat") }
                Column(Modifier.weight(1f)) {
                    Metin(baslik.ifEmpty { alanAdi(adres) }, 14.5.sp, kalin = 700, satir = 1)
                    Metin(alanAdi(adres), 11.5.sp, Soluk, satir = 1)
                }
                if (geriVar) IconButton({ web.goBack() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Önceki sayfa") }
                Box {
                    IconButton({ menu = true }) { Icon(Icons.Rounded.MoreVert, "Seçenekler") }
                    DropdownMenu(menu, { menu = false }, containerColor = Yuzey2) {
                        for ((ad, is_) in listOf<Pair<String, () -> Unit>>("Yenile" to { web.reload() }, "Paylaş" to { paylas(adres) }, "Tarayıcıda aç" to { disariAc(adres) }))
                            DropdownMenuItem({ Metin(ad, 15.sp) }, { menu = false; is_() })
                    }
                }
            }
            Box(Modifier.fillMaxWidth().height(2.dp)) { if (ilerleme in 1..99) Box(Modifier.fillMaxHeight().fillMaxWidth(ilerleme / 100f).background(Gecis)) }
            Box(Modifier.weight(1f).clipToBounds()) {
                AndroidView({ (web.parent as? ViewGroup)?.removeView(web); web }, Modifier.fillMaxSize())
                if (hata) Column(Modifier.fillMaxSize().background(Zemin).padding(32.dp), Arrangement.Center, Alignment.CenterHorizontally) {
                    Metin("Sayfa açılamadı", 17.sp, kalin = 700)
                    Metin("Bağlantını kontrol et ya da tarayıcıda dene.", 13.5.sp, Soluk, modifier = Modifier.padding(top = 6.dp, bottom = 16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Dugme("Yenile", Icons.Rounded.Refresh) { web.reload() }
                        Dugme("Tarayıcıda aç", Icons.AutoMirrored.Rounded.OpenInNew, ana = false) { disariAc(adres) }
                    }
                }
            }
        }
    }
}
