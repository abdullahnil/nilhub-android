package net.nilhub.app

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.launch

@Composable
fun Baslik(ad: String) {
    val geri = androidx.activity.compose.LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(end = Kenar).height(54.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton({ geri?.onBackPressed() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Geri") }
        Metin(ad, 20.sp, kalin = 700, satir = 1)
    }
}

@Composable
private fun SekmeBasligi(ad: String, sag: @Composable () -> Unit = {}) =
    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(start = Kenar, end = 4.dp).height(54.dp), verticalAlignment = Alignment.CenterVertically) {
        Metin(ad, 24.sp, kalin = 800, modifier = Modifier.weight(1f)); sag()
    }

// ---------------------------------------------------------------- seri ayrıntısı
@Composable
fun SeriSayfa(veri: Veri, anahtar: String, git: (String) -> Unit) {
    val s = veri.seri(anahtar) ?: return Column { Baslik("Seri"); Bos("Bu seri artık listede yok") }
    val c = LocalContext.current
    val kapsam = rememberCoroutineScope()
    var deneme by remember { mutableIntStateOf(0) }
    var bolumler by remember(s) { mutableStateOf<List<Bolum>?>(s.videolar.ifEmpty { null }) }
    var hata by remember(s) { mutableStateOf(false) }
    LaunchedEffect(s, deneme) { if (bolumler == null) { hata = false; bolumler = Depo.bolumler(s); hata = bolumler == null } }
    val devam = Depo.devam.find { it.anahtar == s.anahtar }
    val l = bolumler.orEmpty()
    val kaldigi = l.indexOfFirst { it.id == devam?.videoId }
    val sezonlar = l.map { it.sezon }.filter { it > 0 }.distinct().sorted()
    var secilen by rememberSaveable(anahtar) { mutableIntStateOf(0) }
    val sezon = if (sezonlar.isEmpty()) 0 else secilen.takeIf { it in sezonlar } ?: l.getOrNull(kaldigi)?.sezon ?: sezonlar[0]
    val gorunen = l.withIndex().filter { sezon == 0 || it.value.sezon == sezon }
    val benzer = remember(s) { veri.seriler.filter { it.bolge == s.bolge && it.anahtar != s.anahtar }.sortedByDescending { it.grup == s.grup }.take(12) }

    LazyColumn(contentPadding = PaddingValues(bottom = 28.dp)) {
        item { AfisBasligi(s.kapak) }
        item {
            Column(Modifier.padding(horizontal = Kenar)) {
                Metin(s.ad, 25.sp, kalin = 800)
                Metin(listOf(s.kanal, s.grup, (l.size.takeIf { it > 0 } ?: s.sayi).let { if (it > 0) "$it bölüm" else "" }).filter { it.isNotEmpty() }.distinct().joinToString("  •  "),
                    13.sp, Soluk, 500, modifier = Modifier.padding(top = 6.dp, bottom = 14.dp))
                Dugme(if (kaldigi >= 0) "Devam et: ${bolumNo(l, kaldigi)}" else "Oynat", Icons.Rounded.PlayArrow, Modifier.fillMaxWidth()) { kapsam.launch { c.seriOynat(s) } }
                if (kaldigi >= 0) Box(Modifier.padding(top = 10.dp).fillMaxWidth().height(3.dp)) { IlerlemeCubugu((Depo.konumlar[l[kaldigi].id]?.oran ?: 0f).coerceAtLeast(.01f)) }
                if (s.aciklama.isNotEmpty()) Metin(s.aciklama, 14.5.sp, Color(0xFFD5D8E2), modifier = Modifier.padding(top = 14.dp))
                Row(Modifier.padding(top = 8.dp)) {
                    SimgeDugme("Listem", if (Depo.listede(s.anahtar)) Icons.Rounded.Check else Icons.Rounded.Add) { c.listemeEkle(s.kayit()) }
                    SimgeDugme("Paylaş", Icons.Rounded.Share) { c.paylas("${s.ad}\n${youtubeAdresi(s)}") }
                    SimgeDugme("YouTube", Icons.AutoMirrored.Rounded.OpenInNew) { c.adresAc(youtubeAdresi(s)) }
                }
            }
        }
        if (sezonlar.size > 1) item {
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = Kenar, vertical = 8.dp), Arrangement.spacedBy(8.dp)) {
                for (z in sezonlar) Cip("$z. Sezon", z == sezon) { secilen = z }
            }
        }
        item { Metin(if (s.bolge == "muzikler") "Parçalar" else "Bölümler", 18.sp, kalin = 700, modifier = Modifier.padding(horizontal = Kenar, vertical = 10.dp)) }
        when {
            hata -> item { Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) { Metin("Bölümler yüklenemedi", renk = Soluk); Spacer(Modifier.height(12.dp)); Dugme("Yeniden dene", Icons.Rounded.Refresh, ana = false) { deneme++ } } }
            bolumler == null -> item { Box(Modifier.fillMaxWidth().height(140.dp), Alignment.Center) { CircularProgressIndicator(Modifier.size(26.dp), strokeWidth = 3.dp) } }
            l.isEmpty() -> item { Metin("Bölümler oynatıcıda listelenir.", 13.5.sp, Soluk, modifier = Modifier.padding(horizontal = Kenar)) }
            else -> items(gorunen, key = { it.value.id }) { (i, b) ->
                BolumSatiri(b, gorunen.first().index.let { ilk -> i - ilk + 1 }, i == kaldigi) { kapsam.launch { c.seriOynat(s, i) } }
            }
        }
        item { Raf("Benzerleri", benzer, { it.anahtar }) { SeriKart(it, git = git) } }
    }
}

fun bolumNo(l: List<Bolum>, i: Int): String {
    val b = l[i]
    if (b.sezon == 0) return "${i + 1}. bölüm"
    return "${b.sezon}. sezon ${l.take(i + 1).count { it.sezon == b.sezon }}. bölüm"
}

fun bolumEtiketi(l: List<Bolum>, i: Int) = bolumNo(l, i) + if (l[i].ad.isEmpty()) "" else ": ${l[i].ad}"

fun youtubeAdresi(s: Seri) = if (s.listeId != null) "https://www.youtube.com/playlist?list=${s.listeId}"
    else "https://www.youtube.com/watch_videos?video_ids=" + s.videolar.take(50).joinToString(",") { it.id }

@Composable
private fun AfisBasligi(kapak: String, afis: Boolean = false) {
    val geri = androidx.activity.compose.LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    Box(Modifier.fillMaxWidth().aspectRatio(if (afis) 1f else 1.3f)) {
        Kapak(kapak, Modifier.fillMaxSize(), buyuk = true)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(0x880A0A10), .3f to Color.Transparent, .6f to Color(0x330A0A10), 1f to Zemin)))
        IconButton({ geri?.onBackPressed() }, Modifier.statusBarsPadding().padding(6.dp).background(Color(0x80000000), RoundedCornerShape(50))) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Geri") }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BolumSatiri(b: Bolum, no: Int, secili: Boolean, tikla: () -> Unit) {
    val k = Depo.konumlar[b.id]
    Row(
        Modifier.fillMaxWidth().background(if (secili) Yuzey else Color.Transparent)
            .combinedClickable(onClick = tikla, onLongClickLabel = "İzlendi işaretle", onLongClick = { Depo.izlendiYap(b.id, k?.bitti != true) })
            .padding(horizontal = Kenar, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(128.dp).aspectRatio(16 / 9f).clip(RoundedCornerShape(6.dp))) {
            Kapak(b.id, Modifier.fillMaxSize())
            Icon(Icons.Rounded.PlayArrow, null, Modifier.align(Alignment.Center).size(30.dp).background(Color(0x80000000), RoundedCornerShape(50)).padding(4.dp), tint = Color.White)
            IlerlemeCubugu(k?.oran ?: 0f)
        }
        Column(Modifier.padding(start = 12.dp).weight(1f)) {
            Metin(if (b.ad.isEmpty()) "$no. bölüm" else "$no. ${b.ad}", 14.sp, if (k?.bitti == true) Soluk else Yazi, 600, 3)
            if (Depo.oynamaz(b.id)) Metin("Yalnızca YouTube'da açılıyor", 12.sp, Color(0xFFFBBF24), 500)
            else if (k?.bitti == true) Metin("✓ İzlendi", 12.sp, Turkuaz, 500)
            else if (k != null && k.sure > 60) Metin("${(k.sure - k.sn) / 60} dk kaldı", 12.sp, Soluk, 500)
        }
    }
}

// ---------------------------------------------------------------- Belgeseller / Programlar / Eğitimler / Müzik
@Composable
fun BolgeSayfa(veri: Veri, bolge: String, git: (String) -> Unit) {
    val hepsi = veri.seriler.filter { it.bolge == bolge }
    val grup = (hepsi.map { it.grup } + if (bolge == "egitimler") veri.egitimSiteleri.map { it.grup } else emptyList()).filter { it.isNotEmpty() }.distinct()
    var secili by rememberSaveable { mutableStateOf("") }
    Column {
        Baslik(BOLGELER[bolge].orEmpty())
        if (grup.size > 1) LazyRow(contentPadding = PaddingValues(horizontal = Kenar), horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 8.dp)) {
            item { Cip("Tümü", secili.isEmpty()) { secili = "" } }
            items(grup) { Cip(it, secili == it) { secili = if (secili == it) "" else it } }
        }
        val siteler = if (bolge == "egitimler") veri.egitimSiteleri.filter { secili.isEmpty() || it.grup == secili } else emptyList()
        Izgara {
            items(hepsi.filter { secili.isEmpty() || it.grup == secili }, key = { it.anahtar }) { SeriKart(it, Modifier.fillMaxWidth(), git) }
            if (bolge == "muzikler") item(span = { GridItemSpan(maxLineSpan) }) { SiteKart(veri.baglantilar.last()) }
            if (siteler.isNotEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { Metin("Siteler", 18.sp, kalin = 700, modifier = Modifier.padding(top = 10.dp)) }
            items(siteler, key = { it.adres }, span = { GridItemSpan(maxLineSpan) }) { SiteKart(it) }
        }
    }
}

@Composable
private fun Izgara(en: Int = 156, icerik: androidx.compose.foundation.lazy.grid.LazyGridScope.() -> Unit) = LazyVerticalGrid(
    GridCells.Adaptive(en.dp), contentPadding = PaddingValues(Kenar, 8.dp, Kenar, 28.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(16.dp), content = icerik,
)

@Composable
fun YapimlarSayfa(veri: Veri, film: Boolean, git: (String) -> Unit) {
    val l = veri.yapimlar.filter { it.film == film }
    Column {
        Baslik(if (film) "Filmler" else "Diziler")
        Izgara(104) {
            for ((ad, s) in listOf("İzlediklerim" to l.filter { !it.sirada }, "Sırada" to l.filter { it.sirada })) if (s.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) { Metin(ad, 17.sp, kalin = 700, modifier = Modifier.padding(top = 6.dp)) }
                items(s, key = { it.anahtar }) { AfisKart(it, Modifier.fillMaxWidth(), git) }
            }
        }
    }
}

// ---------------------------------------------------------------- kategoriler ve kanallar
@Composable
fun KategorilerSayfa(veri: Veri, git: (String) -> Unit) = Column {
    Baslik("Kategoriler")
    Izgara {
        items(veri.kategoriler, key = { it.id }) { k ->
            val kanallar = veri.kanallar.filter { it.kategori == k.id }
            Box(Modifier.fillMaxWidth().height(92.dp).clip(Kose).background(Brush.linearGradient(listOf(Color(k.renk).copy(alpha = .55f), Color(k.renk).copy(alpha = .12f)))).clickable { git("kategori/${k.id}") }.padding(12.dp)) {
                Metin(k.ad, 15.sp, kalin = 700, satir = 2)
                Metin("${kanallar.size} kanal", 12.sp, Color(0xCCFFFFFF), 500, modifier = Modifier.align(Alignment.BottomStart))
            }
        }
    }
}

@Composable
fun KategoriSayfa(veri: Veri, id: String, git: (String) -> Unit) {
    val kanallar = remember(veri, id) { veri.kanallar.filter { it.kategori == id } }
    val videolar = remember(veri, id) { veri.videolar.filter { it.kategori == id }.take(120) }
    Column {
        Baslik(veri.kategoriHaritasi[id]?.ad.orEmpty())
        LazyColumn(contentPadding = PaddingValues(bottom = 28.dp)) {
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = Kenar, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(kanallar, key = { it.id }) { Cip(it.ad) { git("kanal/${it.id}") } }
                }
            }
            val seriler = kanallar.flatMap { it.seriler }
            if (seriler.isNotEmpty()) item { Raf("Seriler", seriler.take(60), { it.anahtar }) { SeriKart(it, git = git) } }
            videoAkisi(videolar, veri, git)
        }
    }
}

@Composable
fun KanalSayfa(veri: Veri, id: String, git: (String) -> Unit) {
    val k = veri.kanal(id) ?: return Column { Baslik("Kanal"); Bos("Bu kanal artık listede yok") }
    val c = LocalContext.current
    val takipte = Depo.listede("k:$id")
    LazyColumn(contentPadding = PaddingValues(bottom = 28.dp)) {
        item { AfisBasligi(k.videolar.firstOrNull()?.id.orEmpty()) }
        item {
            Column(Modifier.padding(horizontal = Kenar)) {
                Metin(k.ad, 25.sp, kalin = 800)
                Metin(veri.kategoriHaritasi[k.kategori]?.ad ?: "Belgesel arşivi", 13.sp, Soluk, 500, modifier = Modifier.padding(top = 4.dp, bottom = 14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Dugme(if (takipte) "Takipte" else "Takip et", if (takipte) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsNone, Modifier.weight(1f), !takipte) { c.listemeEkle(k.kayit()) }
                    Dugme("YouTube", Icons.AutoMirrored.Rounded.OpenInNew, Modifier.weight(1f), false) { c.adresAc("https://www.youtube.com/channel/$id") }
                }
            }
        }
        item { Raf("Seriler", k.seriler, { it.anahtar }) { SeriKart(it, git = git) } }
        item { Metin("Son videolar", 18.sp, kalin = 700, modifier = Modifier.padding(start = Kenar, top = 24.dp)) }
        if (k.videolar.isEmpty()) item { Bos("Video bulunamadı") }
        videoAkisi(k.videolar, veri, git)
    }
}

/** Alt alta büyük video kartları (Yeni sekmesi, kategori ve kanal sayfaları). */
@OptIn(ExperimentalFoundationApi::class)
private fun LazyListScope.videoAkisi(l: List<Video>, veri: Veri, git: (String) -> Unit) = items(l, key = { it.id }) { v ->
    val c = LocalContext.current
    Column(Modifier.fillMaxWidth().clickable { c.videoOynat(v) }.padding(horizontal = Kenar, vertical = 10.dp)) {
        Box(Modifier.fillMaxWidth().aspectRatio(16 / 9f).clip(RoundedCornerShape(10.dp))) {
            Kapak(v.id, Modifier.fillMaxSize(), buyuk = true)
            if (System.currentTimeMillis() - v.tarih < 86_400_000) Rozet("YENİ")
            IlerlemeCubugu(Depo.konumlar[v.id]?.oran ?: 0f)
        }
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Metin(v.baslik, 15.sp, kalin = 700, satir = 2)
                Row(Modifier.padding(top = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(7.dp).background(Color(veri.kategoriHaritasi[v.kategori]?.renk ?: 0xFF2DD4BF), RoundedCornerShape(50)))
                    Metin(v.kanal, 12.5.sp, Yazi, 600, 1, Modifier.padding(start = 6.dp).weight(1f, false).clickable { git("kanal/${v.kanalId}") })
                    Metin("  ·  " + listOf(zamanOnce(v.tarih), if (v.izlenme > 0) "${sayiYaz(v.izlenme)} izlenme" else "").filter { it.isNotEmpty() }.joinToString("  ·  "), 12.sp, Soluk, satir = 1)
                }
            }
            IconButton({ c.listemeEkle(v.kayit()) }) { Icon(if (Depo.listede("v:${v.id}")) Icons.Rounded.Check else Icons.Rounded.Add, "Listeme ekle") }
        }
    }
}

// ---------------------------------------------------------------- Yeni
@Composable
fun YeniSayfa(veri: Veri, git: (String) -> Unit) {
    var secili by rememberSaveable { mutableStateOf("") }
    val takipler = Depo.listem.filter { it.anahtar.startsWith("k:") }.map { it.anahtar.drop(2) }.toSet()
    val l = remember(veri, secili, takipler) {
        veri.videolar.filter { secili.isEmpty() || (if (secili == "takip") it.kanalId in takipler else it.kategori == secili) }.take(150)
    }
    val liste = androidx.compose.foundation.lazy.rememberLazyListState()
    val kapsam = rememberCoroutineScope()
    fun sec(x: String) { secili = x; kapsam.launch { liste.scrollToItem(0) } }
    Column {
        SekmeBasligi("Yeni videolar")
        LazyRow(contentPadding = PaddingValues(horizontal = Kenar, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item { Cip("Tümü", secili.isEmpty()) { sec("") } }
            if (takipler.isNotEmpty()) item { Cip("Takip ettiklerim", secili == "takip") { sec("takip") } }
            items(veri.kategoriler, key = { it.id }) { Cip(it.ad, secili == it.id, Color(it.renk)) { sec(it.id) } }
        }
        LazyColumn(state = liste, contentPadding = PaddingValues(bottom = 24.dp)) {
            if (l.isEmpty()) item { Bos("Burada yeni video yok") }
            videoAkisi(l, veri, git)
        }
    }
}

// ---------------------------------------------------------------- Ara
@Composable
fun AraSayfa(veri: Veri, git: (String) -> Unit) {
    var metin by rememberSaveable { mutableStateOf("") }
    val c = LocalContext.current
    val odak = LocalFocusManager.current
    val q = metin.trim().lowercase(TR)
    fun uyar(vararg m: String) = m.any { it.lowercase(TR).contains(q) }
    val sonuc = remember(veri, q) {
        if (q.length < 2) null else Sonuc(
            (veri.seriler + veri.kanallar.flatMap { it.seriler }).filter { uyar(it.ad, it.kanal, it.grup, it.aciklama) }.distinctBy { it.anahtar }.take(40),
            veri.kanallar.filter { uyar(it.ad) }.take(20), veri.videolar.filter { uyar(it.baslik, it.kanal) }.take(50), veri.yapimlar.filter { uyar(it.ad, it.digerAd) }.take(20),
            veri.dersler.filter { uyar(it.ad, it.aciklama, "nilAkademi") }, (veri.siteler + veri.baglantilar).distinctBy { it.adres }.filter { uyar(it.ad, it.aciklama, it.grup) },
        )
    }
    Column(Modifier.statusBarsPadding().imePadding()) {
        TextField(
            metin, { metin = it }, Modifier.fillMaxWidth().padding(Kenar, 10.dp), singleLine = true, shape = Kose,
            placeholder = { Metin("Belgesel, kanal, video, dizi ara", 15.sp, Soluk) }, leadingIcon = { Icon(Icons.Rounded.Search, null) },
            trailingIcon = { if (metin.isNotEmpty()) IconButton({ metin = "" }) { Icon(Icons.Rounded.Close, "Temizle") } },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions { odak.clearFocus() },
            colors = TextFieldDefaults.colors(focusedContainerColor = Yuzey2, unfocusedContainerColor = Yuzey2, focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent, cursorColor = Turkuaz),
        )
        LazyColumn(contentPadding = PaddingValues(bottom = 28.dp)) {
            if (sonuc == null) {
                item { Metin("Seçtiklerim", 18.sp, kalin = 700, modifier = Modifier.padding(Kenar, 8.dp)) }
                items(veri.seriler.filter { it.bolge != "muzikler" }.take(40), key = { it.anahtar }) { s -> SonucSatiri(s.kapak, s.ad, listOf(s.kanal, s.grup).filter { it.isNotEmpty() }.distinct().joinToString(" · ")) { git("seri/${s.anahtar}") } }
            } else if (sonuc.bos) item { Bos("“${metin.trim()}” bulunamadı", "Arama seriler, kanallar, son videolar, diziler, dersler ve siteler içinde yapılır.") }
            else {
                item { Raf("Seriler", sonuc.seriler, { it.anahtar }) { SeriKart(it, git = git) } }
                item { Raf("nilAkademi dersleri", sonuc.dersler, { it.id }) { d -> YatayKart(d.kapak, d.ad, d.alt) { c.dersAc(d.id, d.ad) } } }
                item { Raf("Diziler ve filmler", sonuc.yapimlar, { it.anahtar }) { AfisKart(it, git = git) } }
                item { Raf("Kanallar", sonuc.kanallar, { it.id }) { k -> YatayKart(k.videolar.firstOrNull()?.id.orEmpty(), k.ad, veri.kategoriHaritasi[k.kategori]?.ad.orEmpty()) { git("kanal/${k.id}") } } }
                if (sonuc.siteler.isNotEmpty()) item { Metin("Siteler", 18.sp, kalin = 700, modifier = Modifier.padding(start = Kenar, top = 24.dp, bottom = 2.dp)) }
                items(sonuc.siteler, key = { "w" + it.adres }) { SiteKart(it, Modifier.padding(Kenar, 5.dp)) }
                if (sonuc.videolar.isNotEmpty()) item { Metin("Videolar", 18.sp, kalin = 700, modifier = Modifier.padding(start = Kenar, top = 24.dp, bottom = 6.dp)) }
                items(sonuc.videolar, key = { "v" + it.id }) { v -> SonucSatiri(v.id, v.baslik, v.kanal + " · " + zamanOnce(v.tarih)) { c.videoOynat(v) } }
            }
        }
    }
}

private class Sonuc(val seriler: List<Seri>, val kanallar: List<Kanal>, val videolar: List<Video>, val yapimlar: List<Yapim>, val dersler: List<Ders>, val siteler: List<Site>) {
    val bos get() = seriler.isEmpty() && kanallar.isEmpty() && videolar.isEmpty() && yapimlar.isEmpty() && dersler.isEmpty() && siteler.isEmpty()
}

@Composable
fun SonucSatiri(kapak: String, ad: String, alt: String, tikla: () -> Unit) =
    Row(Modifier.fillMaxWidth().clickable(onClick = tikla).padding(Kenar, 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Kapak(kapak, Modifier.width(132.dp).aspectRatio(16 / 9f).clip(RoundedCornerShape(6.dp)))
        Column(Modifier.padding(horizontal = 12.dp).weight(1f)) { Metin(ad, 14.sp, kalin = 600, satir = 2); Metin(alt, 12.sp, Soluk, satir = 1) }
        Icon(Icons.Rounded.PlayCircleOutline, null, tint = Soluk)
    }

// ---------------------------------------------------------------- Listem
@Composable
fun BenimSayfa(veri: Veri, git: (String) -> Unit) {
    val c = LocalContext.current
    var silSor by remember { mutableStateOf(false) }
    val (kanallar, digerleri) = Depo.listem.partition { it.anahtar.startsWith("k:") }
    LazyColumn(contentPadding = PaddingValues(bottom = 28.dp)) {
        item { SekmeBasligi("Listem") { if (Depo.devam.isNotEmpty() || Depo.konumlar.isNotEmpty()) IconButton({ silSor = true }) { Icon(Icons.Rounded.DeleteOutline, "İzleme geçmişini sil") } } }
        item { DevamRafi(veri) }
        if (Depo.listem.isEmpty() && Depo.devam.isEmpty()) item { Bos("Listen henüz boş", "Bir belgesel ya da programda “Listem”e dokun, burada dursun. Yeni bölüm gelince haber veririm.", 380.dp) }
        item { Raf("Kaydettiklerim", digerleri, { it.anahtar }) { KayitKart(it, veri, git) } }
        item { Raf("Takip ettiğim kanallar", kanallar, { it.anahtar }) { KayitKart(it, veri, git) } }
        item {
            Column(Modifier.padding(Kenar, 32.dp)) {
                Metin("Listen ve izleme geçmişin bu telefonda durur, nilHub sunucusuna gönderilmez.", 12.5.sp, Soluk)
                Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(8.dp)) { Cip("nilhub.net") { c.adresAc(SITE) }; Cip("abdullahnil.com") { c.adresAc("https://abdullahnil.com") } }
                Metin("Sürüm ${BuildConfig.VERSION_NAME}", 12.sp, Soluk, modifier = Modifier.padding(top = 14.dp))
            }
        }
    }
    if (silSor) AlertDialog(
        { silSor = false }, containerColor = Yuzey2, title = { Text("İzleme geçmişi silinsin mi?") }, text = { Text("Kaldığın yerler ve izlendi işaretleri silinir. Listen durur.") },
        confirmButton = { TextButton({ Depo.gecmisiSil(); silSor = false }) { Text("Sil") } }, dismissButton = { TextButton({ silSor = false }) { Text("Vazgeç") } },
    )
}

// ---------------------------------------------------------------- dizi / film
@Composable
fun YapimSayfa(veri: Veri, anahtar: String, git: (String) -> Unit) {
    val y = veri.yapimlar.find { it.anahtar == anahtar } ?: return Column { Baslik("Dizi"); Bos("Artık listede yok") }
    val c = LocalContext.current
    LazyColumn(contentPadding = PaddingValues(bottom = 28.dp)) {
        item { AfisBasligi(y.fragman.ifEmpty { y.afis }) }
        item {
            Column(Modifier.padding(horizontal = Kenar)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    AsyncImage(y.afis, null, Modifier.width(104.dp).aspectRatio(2 / 3f).clip(Kose).background(Yuzey2), contentScale = ContentScale.Crop)
                    Column(Modifier.padding(start = 14.dp)) {
                        Metin(y.ad, 23.sp, kalin = 800)
                        if (y.digerAd.isNotEmpty() && y.digerAd != y.ad) Metin(y.digerAd, 13.sp, Soluk)
                        Metin(listOf(if (y.yil > 0) "${y.yil}" else "", if (y.puan > 0) "★ ${String.format(TR, "%.1f", y.puan)}" else "", if (y.film) "Film" else "Dizi").filter { it.isNotEmpty() }.joinToString("  •  "), 13.sp, Turkuaz, 600, modifier = Modifier.padding(top = 4.dp))
                    }
                }
                Metin(y.turler.distinct().joinToString(", "), 13.5.sp, Soluk, modifier = Modifier.padding(vertical = 12.dp))
                Metin(when {
                    y.sirada -> "Abdullah'ın izleme sırasında."
                    y.film -> "Abdullah bu filmi izledi."
                    y.bolum in 1..y.izlenen -> "Abdullah ${y.bolum} bölümün hepsini izledi."
                    else -> "Abdullah ${y.bolum} bölümün ${y.izlenen} tanesini izledi." + if (y.kaldigi.isNotEmpty()) " Sırada ${y.kaldigi}." else ""
                }, 14.sp, modifier = Modifier.padding(bottom = 16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (y.fragman.isNotEmpty()) Dugme("Fragman", Icons.Rounded.PlayArrow, Modifier.weight(1f)) { c.oynat(Kuyruk(null, y.ad, listOf(Bolum(y.fragman, "${y.ad}: fragman")), 0, kaydet = false)) }
                    Dugme("Nerede?", Icons.Rounded.TravelExplore, Modifier.weight(1f), false) { c.adresAc("https://www.justwatch.com/tr/arama?q=" + android.net.Uri.encode(y.ad)) }
                }
                Row(Modifier.padding(top = 12.dp)) { Cip("Trakt sayfası") { c.adresAc("https://trakt.tv/${if (y.film) "movies" else "shows"}/${y.slug}") } }
            }
        }
        item { Raf(if (y.film) "Diğer filmler" else "Diğer diziler", veri.yapimlar.filter { it.film == y.film && it.slug != y.slug }, { it.anahtar }) { AfisKart(it, git = git) } }
    }
}
