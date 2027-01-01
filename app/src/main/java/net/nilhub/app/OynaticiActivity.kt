package net.nilhub.app

import android.annotation.SuppressLint
import android.app.ActivityOptions
import android.app.PictureInPictureParams
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.Bundle
import android.util.Rational
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject

/** Oynatılacak bölümler. [seri] doluysa kaldığın bölüm o seriye yazılır. [listeId] yalnızca bölümleri bilinmeyen kanal serilerinde dolu. */
data class Kuyruk(
    val seri: String?, val baslik: String, val bolumler: List<Bolum>, val sira: Int, val alt: String = "",
    val kaydet: Boolean = true, val listeId: String? = null,
) {
    fun json() = JSONObject().put("seri", seri ?: "").put("baslik", baslik).put("sira", sira).put("alt", alt).put("kaydet", kaydet).put("liste", listeId ?: "")
        .put("b", JSONArray(bolumler.map { JSONObject().put("i", it.id).put("a", it.ad).put("s", it.sezon) })).toString()
}

private fun kuyrukCoz(s: String): Kuyruk = JSONObject(s).run {
    Kuyruk(metin("seri").ifEmpty { null }, metin("baslik"), dizi("b").map { Bolum(it.metin("i"), it.metin("a"), it.optInt("s")) }, optInt("sira"), metin("alt"), optBoolean("kaydet"), metin("liste").ifEmpty { null })
}

/** Oynatıcı aynı pencerede alttan kayarak açılır. */
fun Context.oynat(k: Kuyruk) = startActivity(
    Intent(this, OynaticiActivity::class.java).putExtra("kuyruk", k.json()),
    ActivityOptions.makeCustomAnimation(this, R.anim.alttan_gir, R.anim.dur).toBundle(),
)
fun Context.videoOynat(v: Video) = oynat(Kuyruk(null, v.baslik, listOf(Bolum(v.id, v.baslik)), 0, alt = v.kanal))

/** [sira] verilmezse kaldığın bölümden, hiç izlenmediyse baştan başlar. */
suspend fun Context.seriOynat(s: Seri, sira: Int? = null, videoId: String? = null) {
    val l = Depo.bolumler(s)
    if (l == null) { Toast.makeText(this, "Bölümler yüklenemedi, bağlantını kontrol et", Toast.LENGTH_SHORT).show(); return }
    val hedef = videoId ?: Depo.devam.find { it.anahtar == s.anahtar }?.videoId
    oynat(Kuyruk(s.anahtar, s.ad, l, sira ?: l.indexOfFirst { it.id == hedef }.coerceAtLeast(0), s.kanal, listeId = s.listeId.takeIf { l.isEmpty() }))
}

suspend fun Context.devamOynat(d: Devam, veri: Veri) {
    if (d.anahtar.startsWith("a:")) return dersAc(d.anahtar.drop(2), d.ad)
    val s = veri.seri(d.anahtar)
    if (s != null) seriOynat(s, videoId = d.videoId) else oynat(Kuyruk(null, d.ad, listOf(Bolum(d.videoId, d.ad)), 0, alt = d.etiket))
}

/** YouTube sayfasını taşıyan WebView; oynatıcı ve nilAkademi dersi ortak kullanır. [kopru] sayfada "Android" adıyla durur. */
@SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
fun ComponentActivity.youtubeWeb(kopru: Any) = WebView(this).apply {
    // WRAP_CONTENT kalırsa sayfadaki yüzde yükseklikler 0 olur, video görünmez
    layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
    setBackgroundColor(android.graphics.Color.BLACK)
    settings.javaScriptEnabled = true
    settings.domStorageEnabled = true
    settings.mediaPlaybackRequiresUserGesture = false
    settings.allowFileAccess = false
    addJavascriptInterface(kopru, "Android")
    webViewClient = object : WebViewClient() {
        // Oynatıcıdaki YouTube bağlantıları uygulamanın içinde değil YouTube'da açılır
        override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
            if (!r.isForMainFrame) return false
            if (r.url.scheme == "https") adresAc(r.url.toString())
            return true
        }
        override fun onRenderProcessGone(v: WebView, d: android.webkit.RenderProcessGoneDetail): Boolean { finish(); return true }
    }
}

/** Saat ve gezinme çubuklarını gösterir/gizler. */
fun ComponentActivity.cubuklar(goster: Boolean) = WindowCompat.getInsetsController(window, window.decorView).run {
    systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    if (goster) show(WindowInsetsCompat.Type.systemBars()) else hide(WindowInsetsCompat.Type.systemBars())
}

class OynaticiActivity : ComponentActivity() {
    private var kuyruk by mutableStateOf(Kuyruk(null, "", emptyList(), 0))
    private var sira by mutableIntStateOf(0)
    private var oynuyor = false
    private var hata by mutableStateOf<Int?>(null)     // YouTube hata kodu (101/150: gömme kapalı)
    private var geriSayim by mutableIntStateOf(0)          // >0: sıradaki bölüme kalan saniye
    private var kucuk by mutableStateOf(false)             // resim içinde resim
    private var tamEkranGorunum: View? = null              // YouTube'un kendi tam ekran düğmesi
    private var tamEkranKapat: WebChromeClient.CustomViewCallback? = null
    private lateinit var web: WebView
    private val simdiki get() = kuyruk.bolumler.getOrNull(sira)

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.dark(0))
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        web = webKur()
        // Sistem etkinliği yeniden kurduysa son bölümden sürer
        ac(intent, b?.getInt("sira"))
        setContent { Tema { Ekran() } }
    }

    override fun onNewIntent(i: Intent) { super.onNewIntent(i); setIntent(i); ac(i, null) }
    override fun onSaveInstanceState(b: Bundle) { super.onSaveInstanceState(b); b.putInt("sira", sira) }

    private fun ac(i: Intent, kayitliSira: Int?) {
        kuyruk = kuyrukCoz(i.getStringExtra("kuyruk") ?: return finish())
        sira = (kayitliSira ?: kuyruk.sira).coerceIn(0, maxOf(0, kuyruk.bolumler.lastIndex))
        hata = null; geriSayim = 0
        web.loadDataWithBaseURL("$SITE/", sayfa(), "text/html", "utf-8", null)
    }

    // ------------------------------------------------------------ bölümler
    private fun baslangic(id: String) = Depo.konumlar[id]?.takeIf { !it.bitti && it.sn > 15 }?.sn ?: 0

    private fun gec(i: Int) {
        if (i !in kuyruk.bolumler.indices) return
        sira = i; hata = null; geriSayim = 0
        val id = kuyruk.bolumler[i].id
        web.evaluateJavascript("ac(${JSONObject.quote(id)},${baslangic(id)})", null)
    }

    /** Sezonlu seride sezon sonunda durur (sitedeki gibi). */
    private fun sonraki(): Int? = (sira + 1).takeIf { it < kuyruk.bolumler.size && kuyruk.bolumler[it].sezon == kuyruk.bolumler[sira].sezon }

    private fun basladiYaz() {
        val b = simdiki ?: return
        if (!kuyruk.kaydet) return
        val seri = kuyruk.seri
        Depo.basladi(
            if (seri != null) Devam(seri, kuyruk.baslik, bolumEtiketi(kuyruk.bolumler, sira), b.id, System.currentTimeMillis())
            else Devam("v:" + b.id, kuyruk.baslik, kuyruk.alt, b.id, System.currentTimeMillis()),
        )
    }

    private fun bitti() {
        val b = simdiki ?: return
        oynuyor = false
        if (kuyruk.kaydet) Depo.izlendiYap(b.id, true)
        val s = sonraki()
        when {
            s == null -> if (kuyruk.kaydet) {
                // Sezon bittiyse bir sonraki sezon "devam"da durur, seri bittiyse listeden çıkar
                if (sira + 1 < kuyruk.bolumler.size) {
                    val y = kuyruk.bolumler[sira + 1]
                    Depo.basladi(Devam(kuyruk.seri!!, kuyruk.baslik, bolumEtiketi(kuyruk.bolumler, sira + 1), y.id, System.currentTimeMillis()))
                } else Depo.devamSil(kuyruk.seri ?: ("v:" + b.id))
            }
            kucuk -> gec(s)
            else -> geriSayim = 6
        }
    }

    private inner class Kopru {
        @JavascriptInterface fun konum(id: String, sn: Int, sure: Int) = runOnUiThread {
            if (kuyruk.kaydet && id == simdiki?.id && sure > 0 && sn > 5) Depo.konumYaz(id, Konum(sn, sure))
        }
        @JavascriptInterface fun durum(d: Int) = runOnUiThread {
            oynuyor = d == 1 || d == 3
            when (d) { 1 -> { hata = null; geriSayim = 0; simdiki?.let { Depo.oynamazYap(it.id, false) }; basladiYaz() }; 2 -> Depo.konumlariSakla(); 0 -> bitti() }
        }
        @JavascriptInterface fun hata(kod: Int) = runOnUiThread { android.util.Log.w("nilHub", "YouTube hatası $kod: ${simdiki?.id}"); oynuyor = false; hata = kod
            if (kod == 100 || kod == 101 || kod == 150) simdiki?.let { Depo.oynamazYap(it.id, true) }
        }
        /** Bölüm adlarını sunucunun bilmediği kanal serileri: sıralama YouTube'dan gelir. */
        @JavascriptInterface fun liste(json: String) = runOnUiThread {
            val a = runCatching { JSONArray(json) }.getOrNull() ?: return@runOnUiThread
            if (kuyruk.bolumler.isNotEmpty() || a.length() == 0) return@runOnUiThread
            val adlar = Depo.veri?.videolar.orEmpty().associate { it.id to it.baslik }
            kuyruk = kuyruk.copy(bolumler = (0 until a.length()).map { a.getString(it) }.distinct().map { Bolum(it, adlar[it].orEmpty()) })
            val kaldigi = Depo.devam.find { it.anahtar == kuyruk.seri }?.videoId
            gec(kuyruk.bolumler.indexOfFirst { it.id == kaldigi }.coerceAtLeast(0))
        }
        @JavascriptInterface fun ad(id: String, ad: String) = runOnUiThread {
            if (kuyruk.listeId == null || ad.isEmpty()) return@runOnUiThread
            kuyruk = kuyruk.copy(bolumler = kuyruk.bolumler.map { if (it.id == id) it.copy(ad = ad) else it })
        }
    }

    private fun sayfa(): String {
        val id = simdiki?.id
        val kaynak = if (id != null) "videoId:${JSONObject.quote(id)}," else ""
        val liste = if (id == null) "listType:'playlist',list:${JSONObject.quote(kuyruk.listeId ?: "")}," else "autoplay:1,start:${baslangic(id)},"
        return """<!doctype html><html lang="tr"><meta name="viewport" content="width=device-width,initial-scale=1"><meta name="referrer" content="strict-origin-when-cross-origin">
<style>html,body{margin:0;height:100%;background:#000;overflow:hidden}#o{position:absolute;inset:0;width:100%;height:100%;border:0}</style><div id="o"></div><script>
var p,hazir=false,bekleyen=null;
function kimlik(){try{return p.getVideoData().video_id||''}catch(e){return ''}}
function ac(id,sn){if(!hazir){bekleyen=[id,sn];return}p.loadVideoById({videoId:id,startSeconds:sn})}
function duraklat(){if(hazir)p.pauseVideo()}
function bildir(){if(hazir&&p.getCurrentTime)Android.konum(kimlik(),Math.floor(p.getCurrentTime()),Math.floor(p.getDuration()||0))}
function onYouTubeIframeAPIReady(){p=new YT.Player('o',{host:'https://www.youtube-nocookie.com',width:'100%',height:'100%',$kaynak
playerVars:{$liste playsinline:1,rel:0,hl:'tr',fs:1,origin:'$SITE'},events:{
onReady:function(){hazir=true;if(bekleyen){ac(bekleyen[0],bekleyen[1]);return}
 ${if (id == null) "var n=0,t=setInterval(function(){var l=p.getPlaylist();if(l&&l.length){clearInterval(t);Android.liste(JSON.stringify(l))}else if(++n>20){clearInterval(t);Android.hata(0)}},300)" else "p.playVideo()"}},
onStateChange:function(e){if(e.data==1||e.data==2)bildir();if(e.data==1)Android.ad(kimlik(),p.getVideoData().title||'');Android.durum(e.data)},
onError:function(e){Android.hata(e.data)}}})}
setInterval(function(){if(hazir&&p.getPlayerState&&p.getPlayerState()==1)bildir()},2000);
</script><script src="https://www.youtube.com/iframe_api" onerror="Android.hata(0)"></script></html>"""
    }

    private fun webKur() = youtubeWeb(Kopru()).apply {
        webChromeClient = object : WebChromeClient() {
            override fun onShowCustomView(v: View, geri: CustomViewCallback) {
                if (tamEkranGorunum != null) return geri.onCustomViewHidden()
                tamEkranGorunum = v; tamEkranKapat = geri
                (window.decorView as FrameLayout).addView(v, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                cubuklar(false)
            }
            override fun onHideCustomView() {
                val v = tamEkranGorunum ?: return
                (window.decorView as FrameLayout).removeView(v)
                tamEkranGorunum = null; tamEkranKapat?.onCustomViewHidden(); tamEkranKapat = null
                requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        }
    }

    // ------------------------------------------------------------ pencere
    /** Ana ekrana dönünce video küçük pencerede sürer. */
    override fun onUserLeaveHint() { super.onUserLeaveHint(); kucult() }

    private fun kucult(): Boolean =
        oynuyor && packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE) &&
            runCatching { enterPictureInPictureMode(PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9)).build()) }.getOrDefault(false)
    override fun onPictureInPictureModeChanged(k: Boolean, c: Configuration) {
        super.onPictureInPictureModeChanged(k, c); kucuk = k
        if (k) geriSayim = 0
        else if (!lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) finish()   // küçük pencere çarpıyla kapatıldı
    }

    override fun finish() {
        super.finish()
        @Suppress("DEPRECATION") overridePendingTransition(R.anim.dur, R.anim.alta_cik)
    }

    override fun onPause() { super.onPause(); if (!isInPictureInPictureMode) web.evaluateJavascript("duraklat()", null); Depo.konumlariSakla() }
    // Küçük pencere kapatılınca ya da uygulama arkaya gidince ses arkada sürmesin
    override fun onStop() { super.onStop(); web.evaluateJavascript("duraklat()", null); web.onPause() }
    override fun onStart() { super.onStart(); web.onResume() }
    override fun onDestroy() { super.onDestroy(); (web.parent as? ViewGroup)?.removeView(web); web.destroy() }

    // ------------------------------------------------------------ ekran
    @Composable
    private fun Ekran() {
        val yatay = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
        val tam = yatay || kucuk
        LaunchedEffect(tam) { cubuklar(!tam) }
        BackHandler(tam && !kucuk) {
            if (tamEkranGorunum != null) tamEkranKapat?.onCustomViewHidden().also { web.webChromeClient?.onHideCustomView() }
            else if (requestedOrientation == ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE) requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            else finish()
        }
        LaunchedEffect(geriSayim) { if (geriSayim > 0) { delay(1000); if (geriSayim == 1) sonraki()?.let(::gec) else if (geriSayim > 0) geriSayim-- } }

        Column(Modifier.fillMaxSize().background(if (tam) Color.Black else Zemin).then(if (tam) Modifier else Modifier.statusBarsPadding())) {
            if (!tam) Row(Modifier.fillMaxWidth().height(50.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton({ if (!kucult()) finish() }) { Icon(Icons.Rounded.KeyboardArrowDown, "Küçült") }
                Metin(kuyruk.baslik, 15.sp, kalin = 700, satir = 1, modifier = Modifier.weight(1f))
                IconButton({ requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE }) { Icon(Icons.Rounded.Fullscreen, "Tam ekran") }
            }
            Box(if (tam) Modifier.fillMaxSize() else Modifier.fillMaxWidth().aspectRatio(16 / 9f)) {
                AndroidView({ (web.parent as? ViewGroup)?.removeView(web); web }, Modifier.fillMaxSize().clipToBounds())   // boş WebView zeminini sınırının dışına da boyar
                if (geriSayim > 0) Siradaki()
                hata?.let { kod -> Column(Modifier.fillMaxSize().background(Zemin), Arrangement.Center, Alignment.CenterHorizontally) {
                    Metin(when (kod) { 0 -> "YouTube'a bağlanılamadı"; 100 -> "Bu video kaldırılmış ya da gizli"; else -> "Bu video yalnızca YouTube'da izlenebiliyor" }, 15.sp, kalin = 600)
                    Metin(if (kod == 101 || kod == 150) "Yaş sınırı var ya da yayıncı izin vermiyor" else "Hata $kod", 12.sp, Soluk, modifier = Modifier.padding(top = 2.dp))
                    Row(Modifier.padding(top = 14.dp), Arrangement.spacedBy(10.dp)) {
                        Dugme("YouTube'da aç", Icons.AutoMirrored.Rounded.OpenInNew) { youtube() }
                        sonraki()?.let { s -> Dugme("Sonraki", Icons.Rounded.SkipNext, ana = false) { gec(s) } }
                    }
                } }
            }
            if (!tam) AltKisim()
        }
    }

    private fun youtube() = adresAc(simdiki?.let { "https://www.youtube.com/watch?v=${it.id}" } ?: "https://www.youtube.com/playlist?list=${kuyruk.listeId}")

    @Composable
    private fun Siradaki() {
        val b = sonraki()?.let { kuyruk.bolumler[it] } ?: return
        Column(Modifier.fillMaxSize().background(Color(0xF00A0A10)).padding(20.dp), Arrangement.Center, Alignment.CenterHorizontally) {
            Metin("Sıradaki bölüm $geriSayim sn sonra", 13.sp, Soluk, 500)
            Metin(b.ad.ifEmpty { bolumNo(kuyruk.bolumler, sira + 1) }, 17.sp, kalin = 700, satir = 2, modifier = Modifier.padding(top = 4.dp, bottom = 14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Dugme("Şimdi oynat", Icons.Rounded.PlayArrow) { sonraki()?.let(::gec) }
                Dugme("Dur", Icons.Rounded.Close, ana = false) { geriSayim = 0 }
            }
        }
    }

    @Composable
    private fun AltKisim() {
        val l = kuyruk.bolumler
        val b = simdiki
        val liste = rememberLazyListState()
        LaunchedEffect(sira, l.size) { if (l.size > 1) liste.animateScrollToItem(maxOf(0, sira - 1)) }
        Column(Modifier.padding(Kenar, 14.dp)) {
            if (!b?.ad.isNullOrEmpty()) Metin(b!!.ad, 19.sp, kalin = 800, satir = 3)
            Metin(listOf(if (l.size > 1) bolumNo(l, sira) else "", kuyruk.alt).filter { it.isNotEmpty() }.joinToString("  •  "), 13.sp, Soluk, 500, modifier = Modifier.padding(top = 4.dp))
            Row(Modifier.padding(top = 8.dp)) {
                if (b != null && kuyruk.kaydet) {
                    val k = if (kuyruk.seri != null) Kayit(kuyruk.seri!!, kuyruk.baslik, kuyruk.alt, l[0].id) else Kayit("v:${b.id}", kuyruk.baslik, kuyruk.alt, b.id)
                    SimgeDugme("Listem", if (Depo.listede(k.anahtar)) Icons.Rounded.Check else Icons.Rounded.Add) { listemeEkle(k) }
                }
                if (b != null) SimgeDugme("Paylaş", Icons.Rounded.Share) { paylas("${b.ad.ifEmpty { kuyruk.baslik }}\nhttps://youtu.be/${b.id}") }
                SimgeDugme("YouTube", Icons.AutoMirrored.Rounded.OpenInNew) { youtube() }
                if (sira + 1 < l.size) SimgeDugme("Sonraki", Icons.Rounded.SkipNext) { gec(sira + 1) }
            }
        }
        // Tek videoda altta aynı kanalın diğer videoları durur
        val digerleri = remember(b?.id, l.size) {
            val veri = Depo.veri
            if (l.size != 1 || veri == null) emptyList() else veri.videolar.find { it.id == b?.id }?.let { v -> veri.kanal(v.kanalId)?.videolar?.filter { it.id != v.id } }.orEmpty()
        }
        LazyColumn(Modifier.navigationBarsPadding(), state = liste) {
            if (digerleri.isNotEmpty()) {
                item { Metin("Bu kanaldan", 17.sp, kalin = 700, modifier = Modifier.padding(Kenar, 8.dp)) }
                items(digerleri, key = { it.id }) { v -> SonucSatiri(v.id, v.baslik, zamanOnce(v.tarih)) { videoOynat(v) } }
            }
            if (l.size > 1) itemsIndexed(l, key = { _, x -> x.id }) { i, x ->
                if (x.sezon > 0 && (i == 0 || l[i - 1].sezon != x.sezon)) Metin("${x.sezon}. Sezon", 16.sp, kalin = 700, modifier = Modifier.padding(Kenar, 10.dp))
                BolumSatiri(x, if (x.sezon > 0) l.take(i + 1).count { it.sezon == x.sezon } else i + 1, i == sira) { gec(i) }
            }
        }
    }
}
