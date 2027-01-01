package net.nilhub.app

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.Bundle
import android.os.ParcelFileDescriptor
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.URL

// ---------------------------------------------------------------- ders verisi (/ders/veri/<id>.json)
class Satir(val b: Float, val s: Float, val en: String, val tr: String)
class DersBolum(val t: Float, val ad: String)
class Kalip(
    val id: Int, val t: Float, val satir: Int, val ifade: String, val seviye: String, val tur: String, val grup: String,
    val anlam: String, val not: String, val vurgu: List<String>,
) { val etiket get() = listOf(seviye, tur).filter { it.isNotEmpty() }.joinToString(" · ") }

/** Satır, kalıp ve bölüm zamanları belgesele göredir; videoda [kaydir] saniye sonradır (kanal introsu). */
class DersVerisi(o: JSONObject) {
    val id = o.metin("id")
    val ad = o.metin("baslik")
    val kaydir = o.optDouble("kaydirma", 0.0).toFloat()
    val video = o.optJSONObject("video")?.takeIf { it.metin("tur") == "youtube" }?.metin("id").orEmpty()
    /** Altyazısı videoya gömülü, herkese açık sürüm. */
    val izle = o.optJSONObject("video")?.metin("izle").orEmpty()
    val pdf = o.metin("pdf").let { if (it.startsWith("/")) SITE + it else it }
    val satirlar = o.dizi("satirlar").map { Satir(it.optDouble("b").toFloat(), it.optDouble("s").toFloat(), it.metin("en"), it.metin("tr")) }
    val bolumler = o.dizi("bolumler").map { DersBolum(it.optDouble("t").toFloat(), it.metin("ad")) }
    val kaliplar = o.dizi("kaliplar").map { k ->
        Kalip(k.optInt("id"), k.optDouble("t").toFloat(), k.optInt("satir"), k.metin("ifade"), k.metin("seviye"), k.metin("tur"), k.metin("grup"), k.metin("anlam"), k.metin("not"),
            k.optJSONArray("vurgu")?.let { a -> (0 until a.length()).map { a.optString(it) } }.orEmpty())
    }.filter { it.satir in satirlar.indices }
    val satirKaliplari = kaliplar.groupBy { it.satir }
    init { require(satirlar.isNotEmpty()) }

    fun satirBul(t: Float): Int {
        var lo = 0; var hi = satirlar.lastIndex; var r = -1
        while (lo <= hi) { val m = (lo + hi) / 2; if (satirlar[m].b <= t + .05f) { r = m; lo = m + 1 } else hi = m - 1 }
        return r
    }
}

/** Kalıpları amber işaretler; [tikla] verilirse kalıba dokunmak kartını açar. */
fun isaretli(metin: String, kaliplar: List<Kalip>, tikla: ((Kalip) -> Unit)? = null): AnnotatedString = buildAnnotatedString {
    append(metin)
    for (k in kaliplar) for (v in k.vurgu) {
        val desen = v.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.joinToString("\\s+") { Regex.escape(it) }
        val yer = if (desen.isEmpty()) null else Regex(desen, RegexOption.IGNORE_CASE).find(metin)?.range
        if (yer != null) {
            if (tikla == null) addStyle(SpanStyle(color = Amber), yer.first, yer.last + 1)
            else addLink(LinkAnnotation.Clickable("k${k.id}", TextLinkStyles(SpanStyle(color = Amber))) { tikla(k) }, yer.first, yer.last + 1)
        }
    }
}

// ---------------------------------------------------------------- nilAkademi ana sayfası
@Composable
fun AkademiSayfa(veri: Veri) {
    val c = LocalContext.current
    val geri = androidx.activity.compose.LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 28.dp)) {
        item { Box(Modifier.statusBarsPadding().padding(start = Kenar, top = 6.dp).height(48.dp), Alignment.CenterStart) { LogoKoprusu(true) { geri?.onBackPressed() } } }
        item {
            Column(Modifier.padding(Kenar, 18.dp)) {
                Metin("BELGESELLERLE İNGİLİZCE", 12.sp, Amber, 700)
                Metin("Gerçek İngilizceyi, iyi bir belgeselin içinde öğren.", 27.sp, kalin = 800, modifier = Modifier.padding(top = 6.dp))
                Metin("Her ders tam bir belgesel: konuşulan her cümle İngilizce ve Türkçe olarak videoyla birlikte akar, önemli kalıplar söylendiği anda kart olarak açılır.", 14.5.sp, Soluk, modifier = Modifier.padding(top = 10.dp))
                Column(Modifier.padding(top = 18.dp), Arrangement.spacedBy(12.dp)) {
                    for ((simge, ad, alt) in listOf(
                        Triple(Icons.Rounded.PlayArrow, "İzle", "İngilizce satıra odaklan; Türkçeyi bulanıklaştırıp yalnızca takıldığında aç."),
                        Triple(Icons.Rounded.Lightbulb, "Yakala", "Amber renkte yanan kalıba dokun, anlamı ve notu açılsın."),
                        Triple(Icons.Rounded.Replay, "Tekrar et", "Satırı yeniden dinle, kartları çevirerek çalış, PDF'le pekiştir."),
                    )) Row {
                        Box(Modifier.size(38.dp).clip(Kose).background(Yuzey2), Alignment.Center) { Icon(simge, null, tint = Amber, modifier = Modifier.size(21.dp)) }
                        Column(Modifier.padding(start = 12.dp)) { Metin(ad, 14.5.sp, kalin = 700); Metin(alt, 13.sp, Soluk) }
                    }
                }
            }
        }
        item { Metin("Dersler", 19.sp, kalin = 700, modifier = Modifier.padding(Kenar, 6.dp)) }
        if (veri.dersler.isEmpty()) item { Bos("Dersler yüklenemedi", "Bağlantın gelince burada görünür.", 180.dp) }
        items(veri.dersler, key = { it.id }) { DersKart(it) }
        item {
            Column(Modifier.padding(Kenar, 24.dp)) {
                Metin("nilAkademi kâr amacı gütmeyen, kişisel bir eğitim projesidir. Reklam, üyelik ya da ücretli içerik yoktur. Belgesel görüntülerinin hakları sahiplerine aittir.", 12.5.sp, Soluk)
                Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(8.dp)) {
                    Cip("Kullanım koşulları") { c.adresAc("$AKADEMI/kullanim-kosullari") }
                    Cip("Gizlilik") { c.adresAc("$AKADEMI/gizlilik") }
                }
            }
        }
    }
}

@Composable
private fun DersKart(d: Ders) {
    val c = LocalContext.current
    val ogrenilen = Depo.ogrenilen(d.id).size
    val kaldigi = Depo.devam.find { it.anahtar == "a:" + d.id }
    val oran = kaldigi?.let { Depo.konumlar[it.videoId]?.oran } ?: 0f
    val kose = RoundedCornerShape(14.dp)
    Column(Modifier.padding(Kenar, 8.dp).clip(kose).background(Yuzey).border(1.dp, Color(0x14FFFFFF), kose).clickable { c.dersAc(d.id, d.ad) }) {
        Box(Modifier.fillMaxWidth().aspectRatio(16 / 9f)) { Kapak(d.kapak, Modifier.fillMaxSize()); IlerlemeCubugu(oran) }
        Column(Modifier.padding(14.dp)) {
            Metin(listOf(d.seviye, if (d.kalip > 0) "${d.kalip} kalıp" else "", d.sure).filter { it.isNotEmpty() }.joinToString("  •  "), 12.5.sp, Amber, 600)
            Metin(d.ad, 19.sp, kalin = 800, modifier = Modifier.padding(top = 4.dp))
            Metin(d.aciklama, 13.5.sp, Soluk, satir = 5, modifier = Modifier.padding(top = 6.dp))
            if (ogrenilen > 0 && d.kalip > 0) {
                Metin("$ogrenilen / ${d.kalip} kalıp öğrenildi", 12.5.sp, Turkuaz, 600, modifier = Modifier.padding(top = 10.dp, bottom = 5.dp))
                Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(50)).background(Yuzey2)) { Box(Modifier.fillMaxHeight().fillMaxWidth((ogrenilen / d.kalip.toFloat()).coerceAtMost(1f)).background(Gecis)) }
            }
            Row(Modifier.padding(top = 14.dp), Arrangement.spacedBy(10.dp)) {
                Dugme(if (kaldigi != null) "Sürdür" else "Derse başla", Icons.Rounded.PlayArrow, Modifier.weight(1f)) { c.dersAc(d.id, d.ad) }
                if (d.pdf.isNotEmpty()) Dugme("Kitapçık", Icons.Rounded.PictureAsPdf, Modifier.weight(1f), false) { c.pdfAc(d.pdf, d.ad) }
            }
        }
    }
}

// ---------------------------------------------------------------- PDF kitapçık
fun android.content.Context.pdfAc(adres: String, ad: String) =
    startActivity(android.content.Intent(this, PdfActivity::class.java).putExtra("adres", adres).putExtra("ad", ad))

class PdfActivity : ComponentActivity() {
    private var pdf by mutableStateOf<PdfRenderer?>(null)
    private val kilit = Mutex()   // PdfRenderer aynı anda tek sayfa açabilir

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.dark(0))
        val adres = intent.getStringExtra("adres") ?: return finish()
        setContent { Tema { Ekran(adres, intent.getStringExtra("ad").orEmpty()) } }
    }

    override fun onDestroy() { super.onDestroy(); pdf?.let { p -> if (kilit.tryLock()) p.close() } }

    /** İndirilen kitapçık önbellekte kalır; bağlantı yoksa son kopya açılır. */
    private fun indir(adres: String): PdfRenderer {
        val dosya = File(cacheDir, "pdf-" + adres.substringAfterLast("/").replace(Regex("[^A-Za-z0-9.-]"), "_"))
        fun ac() = PdfRenderer(ParcelFileDescriptor.open(dosya, ParcelFileDescriptor.MODE_READ_ONLY))
        runCatching {
            val gecici = File(cacheDir, dosya.name + ".yeni")
            val b = URL(adres).openConnection().apply { connectTimeout = 15_000; readTimeout = 30_000 } as java.net.HttpURLConnection
            try {
                check(b.responseCode == 200)
                if (!dosya.exists() || dosya.length() != b.contentLengthLong) { b.inputStream.use { g -> gecici.outputStream().use { g.copyTo(it) } }; gecici.renameTo(dosya) }
            } finally { b.disconnect() }
        }
        return ac()
    }

    @Composable
    private fun Ekran(adres: String, ad: String) {
        var hata by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { withContext(Dispatchers.IO) { runCatching { indir(adres) } }.onSuccess { pdf = it }.onFailure { hata = true } }
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(Modifier.fillMaxWidth().height(54.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton({ finish() }) { Icon(Icons.Rounded.Close, "Kapat") }
                Column(Modifier.weight(1f)) { Metin("Kalıp kitapçığı", 15.sp, kalin = 700); Metin(ad, 11.5.sp, Soluk, satir = 1) }
                IconButton({ disariAc(adres) }) { Icon(Icons.AutoMirrored.Rounded.OpenInNew, "Tarayıcıda aç, indir") }
            }
            val p = pdf
            when {
                hata -> Bos("Kitapçık açılamadı", "Bağlantını kontrol edip yeniden dene.")
                p == null -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator(Modifier.size(28.dp), color = Mor, strokeWidth = 3.dp) }
                else -> BoxWithConstraints(Modifier.fillMaxSize().navigationBarsPadding()) {
                    var olcek by remember { mutableFloatStateOf(1f) }
                    val en = maxWidth
                    Box(Modifier.fillMaxSize()
                        .pointerInput(Unit) { awaitEachGesture {
                            awaitFirstDown(false, PointerEventPass.Initial)
                            do {
                                val o = awaitPointerEvent(PointerEventPass.Initial)
                                if (o.changes.count { it.pressed } > 1) { olcek = (olcek * o.calculateZoom()).coerceIn(1f, 3f); o.changes.forEach { it.consume() } }
                            } while (o.changes.any { it.pressed })
                        } }
                        .horizontalScroll(rememberScrollState())) {
                        LazyColumn(Modifier.width(en * olcek), contentPadding = PaddingValues(bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(p.pageCount) { PdfSayfa(p, it) }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun PdfSayfa(p: PdfRenderer, no: Int) {
        val gen = (resources.displayMetrics.widthPixels * 1.5f).toInt().coerceAtMost(1800)
        val resim by produceState<Bitmap?>(null, no) {
            value = withContext(Dispatchers.Default) {
                kilit.withLock { runCatching {
                    p.openPage(no).use { s ->
                        Bitmap.createBitmap(gen, gen * s.height / s.width, Bitmap.Config.ARGB_8888).also { it.eraseColor(android.graphics.Color.WHITE); s.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY) }
                    }
                }.getOrNull() }
            }
        }
        val r = resim
        if (r == null) Box(Modifier.fillMaxWidth().aspectRatio(210 / 297f).background(Color.White))
        else Image(r.asImageBitmap(), "Sayfa ${no + 1}", Modifier.fillMaxWidth().aspectRatio(r.width / r.height.toFloat()))
    }
}
