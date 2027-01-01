package net.nilhub.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.random.Random

/** Bölgedeki serileri grup grup raflara böler; tek tük kalan gruplar bölge adıyla tek rafta toplanır. */
fun gruplar(veri: Veri, bolge: String): List<Pair<String, List<Seri>>> {
    val (buyuk, kucuk) = veri.seriler.filter { it.bolge == bolge }.groupBy { it.grup }.toList().partition { it.first.isNotEmpty() && it.second.size >= 3 }
    val kalan = kucuk.flatMap { it.second }
    return buyuk + if (kalan.isEmpty()) emptyList() else listOf((if (buyuk.isEmpty()) BOLGELER[bolge]!! else "Diğer ${BOLGELER[bolge]!!.lowercase(TR)}") to kalan)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnaSayfa(veri: Veri, git: (String) -> Unit) {
    val c = LocalContext.current
    val kapsam = rememberCoroutineScope()
    val liste = rememberLazyListState()
    // Vitrin her gün değişir, gün içinde sabit kalır
    val vitrin = remember(veri) { veri.seriler.filter { it.bolge == "belgeseller" && it.kapak.isNotEmpty() && !Depo.oynamaz(it.ilk) }.shuffled(Random(LocalDate.now().toEpochDay())).take(6) }
    val pager = rememberPagerState { vitrin.size }
    val raflar = remember(veri) { listOf("belgeseller", "programlar", "egitimler").associateWith { gruplar(veri, it) } }
    val sonlar = remember(veri) { veri.videolar.take(25) }

    var secim by remember { mutableStateOf<Seri?>(null) }
    secim?.let { s -> SecimPenceresi(s, { secim = rastgele(veri, s) }, { secim = null }, git) }

    Box(Modifier.fillMaxSize()) {
        // Vitrindeki kapağın rengi sayfanın üstüne yayılır
        vitrin.getOrNull(pager.currentPage)?.let { s ->
            Box(Modifier.fillMaxWidth().height(560.dp).graphicsLayer {
                translationY = if (liste.firstVisibleItemIndex == 0) -liste.firstVisibleItemScrollOffset.toFloat() else -size.height
            }) {
                Kapak(s.kapak, Modifier.fillMaxSize().blur(70.dp).alpha(.55f))
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x550A0A10), Color(0x990A0A10), Zemin))))
            }
        }
        PullToRefreshBox(Depo.yenileniyor, { kapsam.launch { Depo.yukle(true) } }, Modifier.fillMaxSize()) {
            LazyColumn(state = liste, contentPadding = PaddingValues(bottom = 28.dp)) {
                item("ust") {
                    Column(Modifier.statusBarsPadding()) {
                        Row(Modifier.fillMaxWidth().padding(start = Kenar, end = 4.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            LogoKoprusu(false) { git("akademi") }; Spacer(Modifier.weight(1f))
                            IconButton({ git("ara") }) { Icon(Icons.Rounded.Search, "Ara") }
                        }
                        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = Kenar, vertical = 8.dp), Arrangement.spacedBy(8.dp)) {
                            for ((id, ad) in BOLGELER) if (veri.seriler.any { it.bolge == id }) Cip(ad) { git("bolge/$id") }
                            Cip("Kategoriler") { git("kategoriler") }
                            Cip("Web") { git("web") }
                        }
                        if (Depo.hata) Metin("Bağlantı yok, son kaydedilen içerik gösteriliyor. Yenilemek için aşağı çek.", 12.5.sp, Soluk, modifier = Modifier.padding(Kenar, 4.dp, Kenar, 10.dp))
                    }
                }
                item("guncelleme") { GuncellemeKarti() }
                item("vitrin") {
                    HorizontalPager(pager, contentPadding = PaddingValues(horizontal = 22.dp), pageSpacing = 12.dp) { VitrinKart(vitrin[it], git) }
                    Row(Modifier.fillMaxWidth().padding(top = 10.dp), Arrangement.Center) {
                        repeat(vitrin.size) { Box(Modifier.padding(3.dp).size(if (it == pager.currentPage) 16.dp else 5.dp, 5.dp).background(if (it == pager.currentPage) Yazi else Color(0x55FFFFFF), RoundedCornerShape(50))) }
                    }
                }
                item("sec") {
                    Box(Modifier.fillMaxWidth().padding(top = 14.dp), Alignment.Center) { Dugme("Bana bir şey seç", Icons.Rounded.Shuffle, ana = false) { secim = rastgele(veri, null) } }
                }
                item("devam") { DevamRafi(veri) }
                item("listem") { Raf("Listem", Depo.listem.toList(), { it.anahtar }, { git("benim") }) { KayitKart(it, veri, git) } }
                item("yeni") {
                    Raf("Yeni videolar", sonlar, { it.id }, { git("yeni") }) { v ->
                        YatayKart(v.id, v.baslik, v.kanal, rozet = if (System.currentTimeMillis() - v.tarih < 86_400_000) "YENİ" else "", oran = Depo.konumlar[v.id]?.oran ?: 0f) { c.videoOynat(v) }
                    }
                }
                for ((bolge, l) in raflar) {
                    for ((ad, s) in l) item("$bolge/$ad") { Raf(ad, s, { it.anahtar }, { git("bolge/$bolge") }) { SeriKart(it, git = git) } }
                    if (bolge == "belgeseller") item("arsiv") {
                        veri.arsiv?.let { a -> Raf(a.ad, a.videolar, { it.id }, { git("kanal/${a.id}") }) { v -> YatayKart(v.id, v.baslik, zamanOnce(v.tarih), oran = Depo.konumlar[v.id]?.oran ?: 0f) { c.videoOynat(v) } } }
                    }
                }
                item("akademi") { Raf("nilAkademi", veri.dersler, { it.id }, { git("akademi") }) { d -> YatayKart(d.kapak, d.ad, d.alt, Modifier.width(230.dp)) { c.dersAc(d.id, d.ad) } } }
                item("diziler") { Raf("Diziler", veri.yapimlar.filter { !it.film }, { it.anahtar }, { git("yapimlar/dizi") }) { AfisKart(it, git = git) } }
                item("filmler") { Raf("Filmler", veri.yapimlar.filter { it.film }, { it.anahtar }, { git("yapimlar/film") }) { AfisKart(it, git = git) } }
                item("muzik") { Raf("Müzik", veri.seriler.filter { it.bolge == "muzikler" }, { it.anahtar }, { git("bolge/muzikler") }) { SeriKart(it, Modifier.width(140.dp), git) } }
                item("web") {
                    Raf("Web'den seçtiklerim", veri.siteler, { it.adres }, { git("web") }) { s ->
                        Column(Modifier.size(210.dp, 104.dp).clip(Kose).background(Yuzey).border(1.dp, Color(0x12FFFFFF), Kose).clickable { c.adresAc(s.adres) }.padding(12.dp)) {
                            Metin(s.ad, 13.5.sp, kalin = 700, satir = 2)
                            Metin(s.aciklama.ifEmpty { s.grup }, 12.sp, Soluk, satir = 2, modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                }
            }
        }
    }
}

/** Henüz başlanmamış, ilk bölümü açılan bir belgesel ya da program. */
private fun rastgele(veri: Veri, onceki: Seri?): Seri? {
    val hepsi = veri.seriler.filter { (it.bolge == "belgeseller" || it.bolge == "programlar") && it.kapak.isNotEmpty() && !Depo.oynamaz(it.ilk) && it != onceki }
    val baslanan = Depo.devam.map { it.anahtar }.toSet()
    return hepsi.filter { it.anahtar !in baslanan }.randomOrNull() ?: hepsi.randomOrNull() ?: onceki
}

@Composable
private fun SecimPenceresi(s: Seri, baska: () -> Unit, kapat: () -> Unit, git: (String) -> Unit) {
    val c = LocalContext.current
    val kapsam = rememberCoroutineScope()
    Dialog(kapat) {
        Column(Modifier.clip(RoundedCornerShape(16.dp)).background(Yuzey)) {
            Kapak(s.kapak, Modifier.fillMaxWidth().aspectRatio(16 / 9f).clickable { kapat(); git("seri/${s.anahtar}") }, buyuk = true)
            Column(Modifier.padding(16.dp)) {
                Metin(s.ad, 20.sp, kalin = 800, satir = 3)
                Metin(listOf(s.kanal, s.grup, if (s.sayi > 0) "${s.sayi} bölüm" else "").filter { it.isNotEmpty() }.distinct().joinToString("  •  "), 12.5.sp, Soluk, 500, 2, Modifier.padding(top = 4.dp))
                if (s.aciklama.isNotEmpty()) Metin(s.aciklama, 13.5.sp, satir = 4, modifier = Modifier.padding(top = 10.dp))
                // Pencere kapanınca kapsamı da biter; oynatıcı açıldıktan sonra kapatılır
                Dugme("Oynat", Icons.Rounded.PlayArrow, Modifier.fillMaxWidth().padding(top = 16.dp)) { kapsam.launch { c.seriOynat(s); kapat() } }
                Dugme("Başka bir şey", Icons.Rounded.Shuffle, Modifier.fillMaxWidth().padding(top = 8.dp), false, baska)
            }
        }
    }
}

@Composable
private fun VitrinKart(s: Seri, git: (String) -> Unit) {
    val c = LocalContext.current
    val kapsam = rememberCoroutineScope()
    val boy = minOf(430, LocalConfiguration.current.screenHeightDp * 7 / 10).dp   // yatayda ekrana sığsın
    Box(Modifier.fillMaxWidth().height(boy).clip(RoundedCornerShape(14.dp)).border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(14.dp)).clickable { git("seri/${s.anahtar}") }) {
        Kapak(s.kapak, Modifier.fillMaxSize(), buyuk = true)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(.35f to Color.Transparent, .72f to Color(0xCC0A0A10), 1f to Color(0xF50A0A10))))
        Column(Modifier.align(Alignment.BottomCenter).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            androidx.compose.material3.Text(s.ad, fontSize = 26.sp, lineHeight = 31.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold, textAlign = TextAlign.Center, maxLines = 3)
            Metin(listOf(s.grup, s.kanal, "${s.sayi} bölüm").filter { it.isNotEmpty() }.distinct().joinToString("  •  "), 12.5.sp, Color(0xFFD5D8E2), 500, 1, Modifier.padding(top = 8.dp, bottom = 14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Dugme("Oynat", Icons.Rounded.PlayArrow, Modifier.weight(1f)) { kapsam.launch { c.seriOynat(s) } }
                Dugme("Listem", if (Depo.listede(s.anahtar)) Icons.Rounded.Check else Icons.Rounded.Add, Modifier.weight(1f), false) { c.listemeEkle(s.kayit()) }
            }
        }
    }
}

@Composable
fun DevamRafi(veri: Veri) {
    val c = LocalContext.current
    val kapsam = rememberCoroutineScope()
    Raf("İzlemeye devam et", Depo.devam.take(15), { it.anahtar }) { d ->
        YatayKart(d.videoId, d.ad, d.etiket, Modifier.width(210.dp), oran = Depo.konumlar[d.videoId]?.oran ?: 0f, oynat = true,
            uzunBas = { Depo.devamSil(d.anahtar); android.widget.Toast.makeText(c, "Devam listesinden çıkarıldı", android.widget.Toast.LENGTH_SHORT).show() },
        ) { kapsam.launch { c.devamOynat(d, veri) } }
    }
}

/** Listemdeki kaydın kartı: seri ve kanal kendi sayfasını açar, video oynar. */
@Composable
fun KayitKart(k: Kayit, veri: Veri, git: (String) -> Unit, modifier: Modifier = Modifier.width(168.dp)) {
    val c = LocalContext.current
    YatayKart(k.kapak, k.ad, k.alt, modifier, oran = if (k.anahtar.startsWith("v:")) Depo.konumlar[k.anahtar.drop(2)]?.oran ?: 0f else 0f) {
        when {
            k.anahtar.startsWith("k:") -> git("kanal/" + k.anahtar.drop(2))
            k.anahtar.startsWith("v:") -> c.oynat(Kuyruk(null, k.ad, listOf(Bolum(k.anahtar.drop(2), k.ad)), 0, alt = k.alt))
            else -> git("seri/" + k.anahtar)
        }
    }
}
