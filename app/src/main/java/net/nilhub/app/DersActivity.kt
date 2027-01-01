package net.nilhub.app

import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.WebView
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject
import kotlin.math.abs

fun Context.dersAc(id: String, ad: String) = startActivity(
    Intent(this, DersActivity::class.java).putExtra("ders", id).putExtra("ad", ad),
    ActivityOptions.makeCustomAnimation(this, R.anim.alttan_gir, R.anim.dur).toBundle(),
)

private val SEKMELER = listOf("Döküm", "Kalıplar", "Tekrar", "Bölümler")
private val TR_KIPLERI = listOf("TR açık", "Bulanık", "TR kapalı")

private fun saat(sn: Float): String {
    val s = sn.toInt().coerceAtLeast(0)
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}

/** nilAkademi dersi: video, onunla akan İngilizce-Türkçe döküm, kalıp kartları ve tekrar. Sitedeki ders.js'in native karşılığı. */
class DersActivity : ComponentActivity() {
    private lateinit var kimlik: String
    private lateinit var web: WebView
    private var ders by mutableStateOf<DersVerisi?>(null)
    private var yuklenemedi by mutableStateOf(false)
    private var hata by mutableStateOf<Int?>(null)
    private var oynuyor by mutableStateOf(false)
    private var yavas by mutableStateOf(false)
    private var satir by mutableIntStateOf(-1)             // şu an konuşulan satır
    private var kalip by mutableStateOf<Kalip?>(null)      // son 12 saniyede geçen kalıp
    private var bolum by mutableIntStateOf(-1)
    private var acikKart by mutableStateOf<Kalip?>(null)   // dokunularak açılan kart
    private var karttanSurdur = false
    private var zaman = 0f                                 // video zamanı (sn)
    private var durHedef: Float? = null                    // "tekrar dinle": satır sonunda dur
    private var durKurulu = false
    private var elleKaydirma = 0L
    private var yazilanKonum = 0f

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.dark(0))
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        kimlik = intent.getStringExtra("ders") ?: return finish()
        web = youtubeWeb(Kopru())
        yukle()
        setContent { Tema { Ekran() } }
    }

    private fun yukle() {
        yuklenemedi = false
        lifecycleScope.launch {
            val d = Depo.ders(kimlik)
            if (d == null) { yuklenemedi = true; return@launch }
            ders = d
            if (d.video.isNotEmpty()) {
                zaman = (Depo.konumlar[d.video]?.takeIf { !it.bitti && it.sn > 15 }?.sn ?: 0).toFloat()
                web.loadDataWithBaseURL("$SITE/", sayfa(d.video, zaman.toInt()), "text/html", "utf-8", null)
            }
            zamanGeldi(zaman)
        }
    }

    private fun sayfa(id: String, sn: Int) = """<!doctype html><html lang="tr"><meta name="viewport" content="width=device-width,initial-scale=1"><meta name="referrer" content="strict-origin-when-cross-origin">
<style>html,body{margin:0;height:100%;background:#000;overflow:hidden}#o{position:absolute;inset:0;width:100%;height:100%;border:0}</style><div id="o"></div><script>
var p,hazir=false,bekleyen=null;
function git(t){if(!hazir){bekleyen=t;return}p.seekTo(t,true);p.playVideo()}
function oynat(){if(hazir)p.playVideo()}
function duraklat(){if(hazir)p.pauseVideo()}
function hiz(r){if(hazir)p.setPlaybackRate(r)}
function onYouTubeIframeAPIReady(){p=new YT.Player('o',{host:'https://www.youtube-nocookie.com',width:'100%',height:'100%',videoId:${JSONObject.quote(id)},
playerVars:{autoplay:1,start:$sn,playsinline:1,rel:0,hl:'tr',fs:0,origin:'$SITE'},events:{
onReady:function(){hazir=true;if(bekleyen!=null)git(bekleyen);else p.playVideo()},
onStateChange:function(e){Android.durum(e.data)},onError:function(e){Android.hata(e.data)}}})}
setInterval(function(){if(hazir&&p.getCurrentTime)Android.zaman(p.getCurrentTime()||0,p.getDuration()||0)},150);
</script><script src="https://www.youtube.com/iframe_api" onerror="Android.hata(0)"></script></html>"""

    private inner class Kopru {
        @JavascriptInterface fun zaman(t: Double, sure: Double) = runOnUiThread {
            val d = ders ?: return@runOnUiThread
            if (t <= 0 && !oynuyor) return@runOnUiThread          // video başlamadan kaldığın satır silinmesin
            zamanGeldi(t.toFloat())
            if (oynuyor && sure > 0 && t > 5 && abs(t - yazilanKonum) >= 2) { yazilanKonum = t.toFloat(); Depo.konumYaz(d.video, Konum(t.toInt(), sure.toInt())) }
        }
        @JavascriptInterface fun durum(k: Int) = runOnUiThread {
            val d = ders ?: return@runOnUiThread
            oynuyor = k == 1 || k == 3
            when (k) {
                1 -> { hata = null; js("hiz(${if (yavas) .75 else 1.0})"); Depo.basladi(Devam("a:$kimlik", d.ad, "nilAkademi", d.video, System.currentTimeMillis())) }
                2 -> Depo.konumlariSakla()
                0 -> { Depo.izlendiYap(d.video, true); Depo.devamSil("a:$kimlik") }
            }
        }
        @JavascriptInterface fun hata(kod: Int) = runOnUiThread { oynuyor = false; hata = kod }
    }

    private fun js(k: String) = web.evaluateJavascript(k, null)

    // ------------------------------------------------------------ zaman
    private fun zamanGeldi(v: Float) {
        val d = ders ?: return
        zaman = v
        val t = v - d.kaydir
        durHedef?.let { h ->
            // Geri sarmanın hemen ardından eski konum gelebilir; önce hedefin gerisine inmesi beklenir
            if (!durKurulu) { if (t < h - .1f) durKurulu = true }
            else if (t >= h) { js("duraklat()"); durHedef = null }
        }
        val i = d.satirBul(t)
        satir = if (i >= 0 && t > d.satirlar[i].s + 1.5f) -1 else i
        kalip = d.kaliplar.lastOrNull { it.t <= t + .05f }?.takeIf { t - it.t < 12 }
        bolum = d.bolumler.indexOfLast { it.t <= t + .05f }
    }

    /** [t]: belgesel zamanı. */
    private fun git(t: Float, dur: Float? = null) {
        val d = ders ?: return
        elleKaydirma = 0; durHedef = dur; durKurulu = false
        val v = (t + d.kaydir).coerceAtLeast(0f)
        if (d.video.isEmpty() || hata != null) { durHedef = null; zamanGeldi(v) } else js("git($v)")
    }

    private fun satiraGit(yon: Int) {
        val d = ders ?: return
        val t = zaman - d.kaydir
        var i = if (satir >= 0) satir else d.satirBul(t)
        i = when {
            yon == 0 -> i
            yon > 0 -> i + 1
            i >= 0 && t - d.satirlar[i].b > 1.2f -> i      // satırın ortasındaysan başına dön
            else -> i - 1
        }.coerceIn(0, d.satirlar.lastIndex)
        git(d.satirlar[i].b - .1f, if (yon == 0) d.satirlar[i].s + .15f else null)
    }

    private fun oynatDurdur() { durHedef = null; js(if (oynuyor) "duraklat()" else "oynat()") }
    private fun hizDegistir() { yavas = !yavas; js("hiz(${if (yavas) .75 else 1.0})") }
    private fun trDegistir() { Depo.trKipYap((Depo.trKip + 1) % 3) }
    private fun kartAc(k: Kalip) { karttanSurdur = oynuyor; js("duraklat()"); acikKart = k }
    private fun kartKapat(surdur: Boolean = karttanSurdur) { acikKart = null; if (surdur) js("oynat()") }

    // ------------------------------------------------------------ pencere
    override fun finish() { super.finish(); @Suppress("DEPRECATION") overridePendingTransition(R.anim.dur, R.anim.alta_cik) }
    override fun onPause() { super.onPause(); js("duraklat()"); Depo.konumlariSakla() }
    override fun onStop() { super.onStop(); web.onPause() }
    override fun onStart() { super.onStart(); if (::web.isInitialized) web.onResume() }
    override fun onDestroy() { super.onDestroy(); if (::web.isInitialized) { (web.parent as? ViewGroup)?.removeView(web); web.destroy() } }

    private fun youtube(id: String) { js("duraklat()"); disariAc("https://www.youtube.com/watch?v=$id" + if (zaman > 1) "&t=${zaman.toInt()}s" else "") }

    // ------------------------------------------------------------ ekran
    @Composable
    private fun Ekran() {
        val tam = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
        LaunchedEffect(tam) { cubuklar(!tam) }
        BackHandler(tam) {
            if (requestedOrientation == ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE) requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED else finish()
        }
        val d = ders
        var dokunus by remember { mutableLongStateOf(0) }
        Column(Modifier.fillMaxSize().background(if (tam) Color.Black else Zemin).then(if (tam) Modifier else Modifier.statusBarsPadding())) {
            if (!tam) Row(Modifier.fillMaxWidth().height(50.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton({ finish() }) { Icon(Icons.Rounded.KeyboardArrowDown, "Kapat") }
                Metin(d?.ad ?: intent.getStringExtra("ad").orEmpty(), 15.sp, kalin = 700, satir = 1, modifier = Modifier.weight(1f))
                if (d != null && d.pdf.isNotEmpty()) IconButton({ pdfAc(d.pdf, d.ad) }) { Icon(Icons.Rounded.PictureAsPdf, "PDF kitapçık") }
                if (d != null && d.izle.isNotEmpty()) IconButton({ youtube(d.izle) }) { Icon(Icons.AutoMirrored.Rounded.OpenInNew, "YouTube'da altyazılı izle") }
                IconButton({ requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE }) { Icon(Icons.Rounded.Fullscreen, "Tam ekran") }
            }
            Box((if (tam) Modifier.fillMaxSize() else Modifier.fillMaxWidth().aspectRatio(16 / 9f)).pointerInput(Unit) {
                // Dokunuşu tüketmeden izler: YouTube'un kendi düğmeleri de çalışmaya devam eder
                awaitPointerEventScope { while (true) { awaitPointerEvent(PointerEventPass.Initial); dokunus = SystemClock.uptimeMillis() } }
            }) {
                AndroidView({ (web.parent as? ViewGroup)?.removeView(web); web }, Modifier.fillMaxSize().clipToBounds())   // boş WebView zeminini sınırının dışına da boyar
                if (d != null && d.video.isEmpty()) VideoYok("Dersin videosu henüz yayınlanmadı", "Döküm ve kalıp kartları hazır", null)
                hata?.let { VideoYok(if (it == 0) "YouTube'a bağlanılamadı" else "Video burada açılamadı", if (it == 0) "Döküm ve kartlar yine çalışır" else "Hata $it", d?.let { x -> x.izle.ifEmpty { x.video } }) }
                if (tam && d != null) TamEkran(d, dokunus)
            }
            if (!tam) when {
                d != null -> Calisma(d)
                yuklenemedi -> Column(Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally) {
                    Metin("Ders yüklenemedi. Bağlantını kontrol et.", renk = Soluk); Spacer(Modifier.height(16.dp))
                    Dugme("Yeniden dene", Icons.Rounded.Refresh) { yukle() }
                }
                else -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator(Modifier.size(28.dp), color = Mor, strokeWidth = 3.dp) }
            }
        }
        if (d != null) acikKart?.let { KartPenceresi(d, it) }
    }

    @Composable
    private fun VideoYok(m: String, alt: String, youtubeId: String?) = Column(Modifier.fillMaxSize().background(Yuzey), Arrangement.Center, Alignment.CenterHorizontally) {
        Metin(m, 15.sp, kalin = 600); Metin(alt, 12.5.sp, Soluk, modifier = Modifier.padding(top = 2.dp))
        if (hata == 0) Dugme("Yeniden dene", Icons.Rounded.Refresh, Modifier.padding(top = 12.dp)) { hata = null; yukle() }
        else if (youtubeId != null) Dugme("YouTube'da aç", Icons.AutoMirrored.Rounded.OpenInNew, Modifier.padding(top = 12.dp)) { youtube(youtubeId) }
    }

    @Composable
    private fun Ikon(simge: ImageVector, ad: String, tikla: () -> Unit) = IconButton(tikla, Modifier.size(44.dp)) { Icon(simge, ad, tint = Yazi) }

    @Composable
    private fun Calisma(d: DersVerisi) {
        var sekme by rememberSaveableInt()
        val dokumListesi = rememberLazyListState()
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 12.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Ikon(Icons.Rounded.SkipPrevious, "Önceki satır") { satiraGit(-1) }
            Ikon(if (oynuyor) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (oynuyor) "Duraklat" else "Oynat") { oynatDurdur() }
            Ikon(Icons.Rounded.Replay, "Satırı tekrar dinle") { satiraGit(0) }
            Ikon(Icons.Rounded.SkipNext, "Sonraki satır") { satiraGit(1) }
            Spacer(Modifier.weight(1f))
            Cip(TR_KIPLERI[Depo.trKip]) { trDegistir() }; Spacer(Modifier.width(6.dp))
            Cip(if (yavas) "0,75×" else "1×") { hizDegistir() }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp)) {
            SEKMELER.forEachIndexed { i, ad ->
                Column(Modifier.weight(1f).clip(Kose).clickable { sekme = i }.padding(top = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Metin(ad, 13.5.sp, if (sekme == i) Yazi else Soluk, if (sekme == i) 700 else 500, 1)
                    Box(Modifier.padding(top = 8.dp).height(2.dp).fillMaxWidth(.7f).background(if (sekme == i) Amber else Color.Transparent))
                }
            }
        }
        HorizontalDivider(color = Color(0x1AFFFFFF))
        Box(Modifier.fillMaxSize().navigationBarsPadding()) {
            when (sekme) { 0 -> Dokum(d, dokumListesi); 1 -> Kaliplar(d); 2 -> Tekrar(d); else -> Bolumler(d) }
            // Kalıp söylendiği anda alttan kartı çıkar
            var son by remember { mutableStateOf<Kalip?>(null) }
            LaunchedEffect(kalip) { kalip?.let { son = it } }
            AnimatedVisibility(kalip != null && sekme != 2, Modifier.align(Alignment.BottomCenter), enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
                son?.let { k ->
                    Row(Modifier.padding(10.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Yuzey2).border(1.dp, Amber.copy(alpha = .45f), RoundedCornerShape(12.dp))
                        .clickable { kartAc(k) }.padding(14.dp, 11.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) { Metin(k.ifade, 15.5.sp, Amber, 700, 2); Metin(k.anlam, 13.5.sp, satir = 2, modifier = Modifier.padding(top = 1.dp)) }
                        IconButton({ Depo.ogrenildiYap(d.id, k.id, k.id !in Depo.ogrenilen(d.id)) }) { OnayIsareti(k.id in Depo.ogrenilen(d.id)) }
                    }
                }
            }
        }
    }

    @Composable private fun rememberSaveableInt() = androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(0) }

    @Composable
    private fun OnayIsareti(var_: Boolean) = Icon(if (var_) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, if (var_) "Öğrenildi" else "Öğrendim olarak işaretle", tint = if (var_) Turkuaz else Soluk)

    /** Bulanık kipte dokununca açılan Türkçe satır. */
    @Composable
    private fun Turkce(m: String, boy: TextUnit, renk: Color, anahtar: Any, ortala: Boolean = false, modifier: Modifier = Modifier) {
        if (Depo.trKip == 2) return
        var acik by remember(anahtar, Depo.trKip) { mutableStateOf(false) }
        val gizli = Depo.trKip == 1 && !acik
        val eski = gizli && Build.VERSION.SDK_INT < 31          // bulanıklaştırma Android 12 ile geldi
        Text(m, modifier.then(if (gizli) Modifier.clickable(onClickLabel = "Türkçesini göster") { acik = true } else Modifier)
            .then(if (eski) Modifier.background(Yuzey2, RoundedCornerShape(4.dp)) else if (gizli) Modifier.blur(7.dp) else Modifier),
            color = if (eski) Color.Transparent else renk, fontSize = boy, lineHeight = boy * 1.35f, textAlign = if (ortala) TextAlign.Center else null)
    }

    // ------------------------------------------------------------ döküm
    @Composable
    private fun Dokum(d: DersVerisi, liste: androidx.compose.foundation.lazy.LazyListState) {
        // Liste öğeleri: bölüm başlıkları (-1 - bölüm) ve satırlar
        val (ogeler, yerler) = remember(d) {
            val o = ArrayList<Int>(); val y = IntArray(d.satirlar.size); var b = 0
            d.satirlar.forEachIndexed { i, s -> while (b < d.bolumler.size && d.bolumler[b].t <= s.b + .01f) { o += -1 - b; b++ }; y[i] = o.size; o += i }
            o to y
        }
        LaunchedEffect(liste) { liste.interactionSource.interactions.collect { if (it is DragInteraction) elleKaydirma = SystemClock.uptimeMillis() } }
        LaunchedEffect(satir) {
            if (satir < 0 || SystemClock.uptimeMillis() - elleKaydirma < 4000) return@LaunchedEffect
            val hedef = yerler[satir]; val pay = -(liste.layoutInfo.viewportSize.height * .25f).toInt()
            if (abs(liste.firstVisibleItemIndex - hedef) > 25) liste.scrollToItem(hedef, pay) else liste.animateScrollToItem(hedef, pay)
        }
        LazyColumn(Modifier.fillMaxSize(), liste, contentPadding = PaddingValues(top = 6.dp, bottom = 120.dp)) {
            items(ogeler, key = { it }) { i ->
                if (i < 0) Metin(d.bolumler[-1 - i].ad, 15.sp, Turkuaz, 700, modifier = Modifier.padding(Kenar, 14.dp, Kenar, 6.dp))
                else {
                    val s = d.satirlar[i]; val simdi = i == satir
                    val en = remember(d, i) { isaretli(s.en, d.satirKaliplari[i].orEmpty(), ::kartAc) }
                    Row(Modifier.fillMaxWidth().background(if (simdi) Yuzey2 else Color.Transparent).clickable { git(s.b - .1f) }.padding(Kenar, 8.dp)) {
                        Metin(saat(s.b + d.kaydir), 11.sp, if (simdi) Amber else Soluk, 600, modifier = Modifier.width(46.dp).padding(top = 3.dp))
                        Column {
                            Text(en, color = if (simdi) Color.White else Color(0xFFD5D8E2), fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold)
                            Turkce(s.tr, 14.sp, Soluk, i, modifier = Modifier.padding(top = 2.dp))
                        }
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------ kalıplar
    @Composable
    private fun Kaliplar(d: DersVerisi) {
        var ara by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
        var grup by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
        var yeni by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
        val bilinen = Depo.ogrenilen(d.id)
        val gruplar = remember(d) { d.kaliplar.groupingBy { it.grup }.eachCount().filterKeys { it.isNotEmpty() }.toList().sortedByDescending { it.second }.map { it.first } }
        val q = ara.trim().lowercase(TR)
        val l = d.kaliplar.filter { (grup.isEmpty() || it.grup == grup) && (!yeni || it.id !in bilinen) && (q.isEmpty() || "${it.ifade} ${it.anlam} ${it.not}".lowercase(TR).contains(q)) }
        LazyColumn(Modifier.fillMaxSize().imePadding(), contentPadding = PaddingValues(bottom = 120.dp)) {
            item {
                TextField(ara, { ara = it }, Modifier.fillMaxWidth().padding(Kenar, 10.dp, Kenar, 4.dp), singleLine = true, shape = Kose, placeholder = { Metin("Kalıp ya da anlam ara", 14.sp, Soluk) }, leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    trailingIcon = { if (ara.isNotEmpty()) IconButton({ ara = "" }) { Icon(Icons.Rounded.Close, "Temizle") } },
                    colors = TextFieldDefaults.colors(focusedContainerColor = Yuzey2, unfocusedContainerColor = Yuzey2, focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent, cursorColor = Turkuaz))
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(Kenar, 6.dp), Arrangement.spacedBy(8.dp)) {
                    Cip("Öğrenmediklerim", yeni) { yeni = !yeni }
                    for (g in gruplar) Cip(g, grup == g) { grup = if (grup == g) "" else g }
                }
                Metin("${bilinen.size} / ${d.kaliplar.size} kalıp öğrenildi", 12.5.sp, Turkuaz, 600, modifier = Modifier.padding(Kenar, 4.dp))
            }
            if (l.isEmpty()) item { Bos("Kalıp yok", "Aramayı ya da filtreyi değiştir.", 180.dp) }
            items(l, key = { it.id }) { k ->
                Row(Modifier.fillMaxWidth().clickable { kartAc(k) }.padding(start = 4.dp, end = Kenar, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton({ Depo.ogrenildiYap(d.id, k.id, k.id !in bilinen) }) { OnayIsareti(k.id in bilinen) }
                    Column(Modifier.weight(1f)) {
                        Metin(k.ifade, 15.sp, kalin = 700, satir = 2); Metin(k.anlam, 13.sp, Soluk, satir = 2)
                        Metin(k.etiket, 11.sp, Amber, 600)
                    }
                    Metin(saat(k.t + d.kaydir), 12.sp, Soluk, 600, modifier = Modifier.clip(Kose).clickable(onClickLabel = "Videoda bu ana git") { git(k.t - .3f) }.padding(10.dp))
                }
            }
        }
    }

    // ------------------------------------------------------------ tekrar: öğrenilmemiş kartlar; "tekrar sor" denen 3 kart sonra yeniden gelir
    private var deste by mutableStateOf<List<Int>?>(null)
    private var desteI by mutableIntStateOf(0)
    private var cevrildi by mutableStateOf(false)
    private fun desteKur(d: DersVerisi) { deste = d.kaliplar.map { it.id }.filter { it !in Depo.ogrenilen(d.id) }; desteI = 0; cevrildi = false }

    @Composable
    private fun Tekrar(d: DersVerisi) {
        LaunchedEffect(d) { if (deste == null) desteKur(d) }
        val l = deste ?: return
        val bilinen = Depo.ogrenilen(d.id).size
        val k = l.getOrNull(desteI)?.let { id -> d.kaliplar.find { it.id == id } }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Kenar)) {
            Row { Metin(if (k != null) "Sırada ${l.size - desteI} kart" else "", 12.5.sp, Soluk, modifier = Modifier.weight(1f)); Metin("$bilinen / ${d.kaliplar.size} öğrenildi", 12.5.sp, Turkuaz, 600) }
            Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(4.dp).clip(RoundedCornerShape(50)).background(Yuzey2)) { Box(Modifier.fillMaxHeight().fillMaxWidth((bilinen / d.kaliplar.size.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)).background(Gecis)) }
            if (k == null) {
                Bos("Bu tur bitti", "$bilinen kalıp öğrenildi olarak işaretli.", 170.dp)
                Dugme("Yeni tur başlat", Icons.Rounded.Replay, Modifier.fillMaxWidth()) { desteKur(d) }
                return@Column
            }
            val s = d.satirlar[k.satir]
            Column(Modifier.padding(vertical = 14.dp).fillMaxWidth().heightIn(min = 190.dp).clip(RoundedCornerShape(14.dp)).background(Yuzey).border(1.dp, Color(0x1FFFFFFF), RoundedCornerShape(14.dp)).clickable { cevrildi = !cevrildi }.padding(18.dp)) {
                Metin(k.etiket, 12.sp, Amber, 600)
                Metin(k.ifade, 22.sp, kalin = 800, modifier = Modifier.padding(top = 6.dp))
                IsaretliMetin(isaretli(s.en, listOf(k)), 15.sp, Color(0xFFD5D8E2), Modifier.padding(top = 10.dp))
                if (cevrildi) {
                    Metin(k.anlam, 17.sp, kalin = 700, modifier = Modifier.padding(top = 14.dp))
                    if (k.not.isNotEmpty()) Metin(k.not, 13.5.sp, Soluk, modifier = Modifier.padding(top = 4.dp))
                    Metin(s.tr, 14.sp, Soluk, modifier = Modifier.padding(top = 8.dp))
                } else Metin("Anlamını tahmin et, sonra karta dokun.", 13.sp, Soluk, modifier = Modifier.padding(top = 14.dp))
            }
            if (cevrildi) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Dugme("Tekrar sor", Icons.Rounded.Replay, Modifier.weight(1f), false) { deste = l.toMutableList().also { it.add(minOf(desteI + 4, l.size), k.id) }; desteI++; cevrildi = false }
                Dugme("Biliyordum", Icons.Rounded.Check, Modifier.weight(1f)) { Depo.ogrenildiYap(d.id, k.id, true); desteI++; cevrildi = false }
            } else Dugme("Kartı çevir", Icons.Rounded.Sync, Modifier.fillMaxWidth()) { cevrildi = true }
            Dugme("Videoda dinle · ${saat(k.t + d.kaydir)}", Icons.Rounded.PlayArrow, Modifier.fillMaxWidth().padding(top = 10.dp), false) { git(s.b - .1f, s.s + .15f) }
        }
    }

    // ------------------------------------------------------------ bölümler
    @Composable
    private fun Bolumler(d: DersVerisi) = LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 6.dp, bottom = 120.dp)) {
        itemsIndexed(d.bolumler) { i, b ->
            val son = d.bolumler.getOrNull(i + 1)?.t ?: Float.MAX_VALUE
            Row(Modifier.fillMaxWidth().background(if (i == bolum) Yuzey2 else Color.Transparent).clickable { git(b.t) }.padding(Kenar, 13.dp), verticalAlignment = Alignment.CenterVertically) {
                Metin(saat(b.t + d.kaydir), 12.sp, if (i == bolum) Amber else Soluk, 600, modifier = Modifier.width(56.dp))
                Metin(b.ad, 15.sp, kalin = 600, modifier = Modifier.weight(1f))
                Metin("${d.kaliplar.count { it.t >= b.t && it.t < son }} kalıp", 12.sp, Soluk, modifier = Modifier.padding(start = 10.dp))
            }
        }
    }

    // ------------------------------------------------------------ kalıp kartı
    @Composable
    private fun IsaretliMetin(m: AnnotatedString, boy: TextUnit, renk: Color, modifier: Modifier = Modifier) = Text(m, modifier, color = renk, fontSize = boy, lineHeight = boy * 1.35f)

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun KartPenceresi(d: DersVerisi, k: Kalip) {
        val s = d.satirlar[k.satir]
        val bilinen = k.id in Depo.ogrenilen(d.id)
        ModalBottomSheet({ kartKapat() }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Yuzey) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp, 0.dp, 20.dp, 20.dp)) {
                Row { Metin(k.etiket, 12.5.sp, Amber, 600, modifier = Modifier.weight(1f)); Metin(saat(k.t + d.kaydir), 12.5.sp, Soluk, 600) }
                Metin(k.ifade, 24.sp, kalin = 800, modifier = Modifier.padding(top = 6.dp))
                Metin(k.anlam, 17.sp, kalin = 600, modifier = Modifier.padding(top = 4.dp))
                if (k.not.isNotEmpty()) Metin(k.not, 14.sp, Soluk, modifier = Modifier.padding(top = 8.dp))
                Column(Modifier.padding(top = 14.dp).fillMaxWidth().clip(Kose).background(Yuzey2).padding(14.dp)) {
                    IsaretliMetin(isaretli(s.en, listOf(k)), 15.5.sp, Yazi); Metin(s.tr, 14.sp, Soluk, modifier = Modifier.padding(top = 4.dp))
                }
                Row(Modifier.padding(top = 16.dp), Arrangement.spacedBy(10.dp)) {
                    Dugme("Dinle", Icons.Rounded.Replay, Modifier.weight(1f)) { kartKapat(false); git(s.b - .1f) }
                    Dugme(if (bilinen) "Öğrenildi" else "Öğrendim", if (bilinen) Icons.Rounded.CheckCircle else Icons.Rounded.Check, Modifier.weight(1f), false) { Depo.ogrenildiYap(d.id, k.id, !bilinen) }
                }
            }
        }
    }

    // ------------------------------------------------------------ ders modu tam ekran: satır altta, kart sağ üstte
    @Composable
    private fun BoxScope.TamEkran(d: DersVerisi, dokunus: Long) {
        var kontrol by remember { mutableStateOf(true) }
        LaunchedEffect(dokunus) { kontrol = true; delay(3500); kontrol = false }
        AnimatedVisibility(kontrol, Modifier.align(Alignment.TopStart).safeDrawingPadding(), enter = fadeIn(), exit = fadeOut()) {
            Row(Modifier.padding(10.dp).clip(RoundedCornerShape(50)).background(Color(0xCC0A0A10)).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Ikon(Icons.Rounded.SkipPrevious, "Önceki satır") { satiraGit(-1) }
                Ikon(if (oynuyor) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (oynuyor) "Duraklat" else "Oynat") { oynatDurdur() }
                Ikon(Icons.Rounded.Replay, "Satırı tekrar dinle") { satiraGit(0) }
                Ikon(Icons.Rounded.SkipNext, "Sonraki satır") { satiraGit(1) }
                Cip(TR_KIPLERI[Depo.trKip]) { trDegistir() }; Spacer(Modifier.width(6.dp))
                Cip(if (yavas) "0,75×" else "1×") { hizDegistir() }
                Ikon(Icons.Rounded.FullscreenExit, "Tam ekrandan çık") { requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
            }
        }
        var son by remember { mutableStateOf<Kalip?>(null) }
        LaunchedEffect(kalip) { kalip?.let { son = it } }
        AnimatedVisibility(kalip != null, Modifier.align(Alignment.TopEnd).safeDrawingPadding(), enter = fadeIn(), exit = fadeOut()) {
            son?.let { k ->
                Column(Modifier.padding(top = 66.dp, end = 12.dp).width(250.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xE615151F)).border(1.dp, Amber.copy(alpha = .45f), RoundedCornerShape(12.dp)).clickable { kartAc(k) }.padding(13.dp)) {
                    Metin(k.etiket, 11.sp, Soluk, 600); Metin(k.ifade, 16.sp, Amber, 700); Metin(k.anlam, 13.5.sp, modifier = Modifier.padding(top = 2.dp))
                }
            }
        }
        d.satirlar.getOrNull(satir)?.let { s ->
            // Göz önce İngilizceyi okusun: uzun satırda Türkçe az sonra belirir (videodaki altyazıyla aynı kural)
            var goster by remember(satir) { mutableStateOf(s.s - s.b < 2.2f) }
            LaunchedEffect(satir) { delay(380); goster = true }
            val gorunum by animateFloatAsState(if (goster) 1f else 0f, tween(320), label = "tr")
            Column(Modifier.align(Alignment.BottomCenter).padding(40.dp, 0.dp, 40.dp, if (kontrol) 92.dp else 20.dp).clip(Kose).background(Color(0xB3000000)).padding(14.dp, 7.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(remember(satir) { isaretli(s.en, d.satirKaliplari[satir].orEmpty()) }, color = Color.White, fontSize = 19.sp, lineHeight = 25.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                Turkce(s.tr, 15.5.sp, Color(0xFFC9CEDA), satir, true, Modifier.alpha(gorunum))
            }
        }
    }
}
