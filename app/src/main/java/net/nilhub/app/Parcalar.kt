package net.nilhub.app

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage

// ---------------------------------------------------------------- tema (sitenin renkleri)
val Zemin = Color(0xFF0A0A10)
val Yuzey = Color(0xFF15151F)
val Yuzey2 = Color(0xFF22222F)
val Yazi = Color(0xFFF2F3F8)
val Soluk = Color(0xFF98A2B3)
val Mor = Color(0xFF8B7CF6)
val Turkuaz = Color(0xFF2DD4BF)
val Amber = Color(0xFFF5C451)   // nilAkademi kalıpları
val Gecis = Brush.linearGradient(listOf(Mor, Turkuaz))
val Kose = RoundedCornerShape(8.dp)
val Kenar = 16.dp

@OptIn(ExperimentalTextApi::class)
private fun jakarta(w: Int) = Font(R.font.jakarta, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))
val Jakarta = FontFamily(jakarta(400), jakarta(500), jakarta(600), jakarta(700), jakarta(800))
private val Ubuntu = FontFamily(Font(R.font.ubuntu), Font(R.font.ubuntu_kalin, FontWeight.Bold))

@Composable
fun Tema(icerik: @Composable () -> Unit) {
    val t = Typography()
    fun TextStyle.j() = copy(fontFamily = Jakarta)
    MaterialTheme(
        colorScheme = darkColorScheme(primary = Mor, secondary = Turkuaz, background = Zemin, surface = Zemin, onBackground = Yazi, onSurface = Yazi, surfaceContainer = Yuzey, onSurfaceVariant = Soluk),
        typography = Typography(t.displayLarge.j(), t.displayMedium.j(), t.displaySmall.j(), t.headlineLarge.j(), t.headlineMedium.j(), t.headlineSmall.j(), t.titleLarge.j(), t.titleMedium.j(), t.titleSmall.j(), t.bodyLarge.j(), t.bodyMedium.j(), t.bodySmall.j(), t.labelLarge.j(), t.labelMedium.j(), t.labelSmall.j()),
    ) { Surface(color = Zemin, contentColor = Yazi, content = icerik) }
}

@Composable
fun Logo(boy: TextUnit = 27.sp) = Text(buildAnnotatedString {
    append("nil"); withStyle(SpanStyle(fontWeight = FontWeight.Bold, brush = Gecis)) { append("Hub") }
}, fontFamily = Ubuntu, fontSize = boy)

/** Ana sayfanın ve nilAkademi'nin üstünde iki logo yan yana durur: bulunduğun yer parlak, öteki bir dokunuş uzakta. */
@Composable
fun LogoKoprusu(akademi: Boolean, gec: () -> Unit) = Row(verticalAlignment = Alignment.CenterVertically) {
    val oteki = Modifier.clip(Kose).clickable(onClickLabel = if (akademi) "nilHub'a dön" else "nilAkademi'ye geç", onClick = gec).padding(5.dp, 10.dp)
    val ayrac = @Composable { Box(Modifier.padding(horizontal = 7.dp).size(1.dp, 20.dp).background(Color(0x40FFFFFF))) }
    if (akademi) {
        Text("nilHub", oteki, Soluk, fontFamily = Ubuntu, fontSize = 18.sp); ayrac()
        Text(buildAnnotatedString { append("nil"); withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("Akademi") } }, fontFamily = Ubuntu, fontSize = 27.sp)
    } else { Logo(); ayrac(); Text("nilAkademi", oteki, Soluk, fontFamily = Ubuntu, fontSize = 18.sp) }
}

@Composable
fun Metin(m: String, boy: TextUnit = 14.sp, renk: Color = Yazi, kalin: Int = 400, satir: Int = Int.MAX_VALUE, modifier: Modifier = Modifier) =
    Text(m, modifier, color = renk, fontSize = boy, lineHeight = boy * 1.35f, fontWeight = FontWeight(kalin), letterSpacing = (-.01).em, maxLines = satir, overflow = TextOverflow.Ellipsis)

// ---------------------------------------------------------------- görseller
fun kapakAdresi(id: String, boy: String = "mqdefault") = if (id.startsWith("http")) id else "https://i.ytimg.com/vi/$id/$boy.jpg"

/** YouTube kapağı. Büyük istenip yoksa (eski videolarda maxres olmaz) orta boya düşer. */
@Composable
fun Kapak(id: String, modifier: Modifier = Modifier, buyuk: Boolean = false) {
    var yedek by remember(id) { mutableStateOf(false) }
    Box(modifier.background(Yuzey2)) {
        if (id.isNotEmpty()) AsyncImage(
            kapakAdresi(id, if (buyuk && !yedek) "maxresdefault" else if (buyuk) "hqdefault" else "mqdefault"), null,
            Modifier.fillMaxSize(), contentScale = ContentScale.Crop, onError = { if (buyuk) yedek = true },
        )
    }
}

@Composable
fun BoxScope.IlerlemeCubugu(oran: Float) {
    if (oran > 0f) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp).background(Color(0x66FFFFFF))) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(oran).background(Gecis))
    }
}

@Composable
fun BoxScope.Rozet(m: String) = Text(
    m, Modifier.align(Alignment.TopStart).padding(6.dp).background(Gecis, RoundedCornerShape(4.dp)).padding(horizontal = 6.dp, vertical = 2.dp),
    color = Zemin, fontSize = 10.sp, lineHeight = 13.sp, fontWeight = FontWeight.Bold,
)

// ---------------------------------------------------------------- kartlar
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun YatayKart(
    kapak: String, ad: String, alt: String, modifier: Modifier = Modifier.width(168.dp), rozet: String = "", oran: Float = 0f,
    oynat: Boolean = false, kare: Boolean = false, uzunBas: (() -> Unit)? = null, tikla: () -> Unit,
) {
    Column(modifier.clip(Kose).combinedClickable(onClick = tikla, onLongClick = uzunBas)) {
        Box(Modifier.fillMaxWidth().aspectRatio(if (kare) 1f else 16 / 9f).clip(Kose)) {
            Kapak(kapak, Modifier.fillMaxSize(), buyuk = kare)
            if (rozet.isNotEmpty()) Rozet(rozet)
            if (oynat) Box(Modifier.align(Alignment.Center).size(40.dp).background(Color(0x99000000), RoundedCornerShape(50)).border(1.5.dp, Color.White, RoundedCornerShape(50)), Alignment.Center) {
                Icon(Icons.Rounded.PlayArrow, null, tint = Color.White)
            }
            IlerlemeCubugu(oran)
        }
        Metin(ad, 13.sp, kalin = 600, satir = 2, modifier = Modifier.padding(top = 7.dp, start = 2.dp, end = 2.dp))
        if (alt.isNotEmpty()) Metin(alt, 11.5.sp, Soluk, satir = 1, modifier = Modifier.padding(top = 1.dp, start = 2.dp, end = 2.dp, bottom = 2.dp))
    }
}

@Composable
fun SeriKart(s: Seri, modifier: Modifier = Modifier.width(168.dp), git: (String) -> Unit) = YatayKart(
    s.kapak, s.ad, listOf(s.kanal, if (s.sayi > 0) "${s.sayi} ${if (s.bolge == "muzikler") "parça" else "bölüm"}" else "").filter { it.isNotEmpty() }.joinToString(" · "),
    modifier, kare = s.bolge == "muzikler",
) { git("seri/${s.anahtar}") }

@Composable
fun AfisKart(y: Yapim, modifier: Modifier = Modifier.width(112.dp), git: (String) -> Unit) =
    Box(modifier.aspectRatio(2 / 3f).clip(Kose).background(Yuzey2).clickable { git("yapim/${y.anahtar}") }) {
        Metin(y.ad, 13.sp, Soluk, 600, modifier = Modifier.align(Alignment.Center).padding(8.dp))
        AsyncImage(y.afis, y.ad, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        if (!y.film && y.bolum > 0) IlerlemeCubugu((y.izlenen.toFloat() / y.bolum).coerceAtMost(1f))
    }

@Composable
fun <T> Raf(baslik: String, ogeler: List<T>, anahtar: (T) -> Any, tumu: (() -> Unit)? = null, kart: @Composable (T) -> Unit) {
    if (ogeler.isEmpty()) return
    Column(Modifier.padding(top = 24.dp)) {
        Row(
            Modifier.fillMaxWidth().then(if (tumu != null) Modifier.clickable(onClick = tumu) else Modifier).padding(horizontal = Kenar, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Metin(baslik, 18.sp, kalin = 700, satir = 1, modifier = Modifier.weight(1f))
            if (tumu != null) Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Tümü", tint = Soluk)
        }
        LazyRow(Modifier.padding(top = 6.dp), contentPadding = PaddingValues(horizontal = Kenar), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(ogeler, key = anahtar) { kart(it) }
        }
    }
}

// ---------------------------------------------------------------- düğmeler
@Composable
fun Dugme(ad: String, simge: ImageVector, modifier: Modifier = Modifier, ana: Boolean = true, tikla: () -> Unit) = Row(
    modifier.height(46.dp).clip(Kose).background(if (ana) Color.White else Color(0xB32A2A38)).clickable(onClick = tikla).padding(horizontal = 14.dp),
    Arrangement.Center, Alignment.CenterVertically,
) {
    Icon(simge, null, tint = if (ana) Zemin else Yazi, modifier = Modifier.size(24.dp))
    Spacer(Modifier.width(6.dp))
    Metin(ad, 15.sp, if (ana) Zemin else Yazi, 700, 1)
}

@Composable
fun SimgeDugme(ad: String, simge: ImageVector, tikla: () -> Unit) = Column(
    Modifier.clip(Kose).clickable(onClick = tikla).padding(horizontal = 14.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally,
) { Icon(simge, null, tint = Yazi); Metin(ad, 11.5.sp, Soluk, 500, modifier = Modifier.padding(top = 4.dp)) }

@Composable
fun Cip(ad: String, secili: Boolean = false, renk: Color? = null, tikla: () -> Unit) = Row(
    Modifier.height(34.dp).clip(RoundedCornerShape(50)).background(if (secili) Color.White else Color(0x14FFFFFF))
        .border(1.dp, if (secili) Color.White else Color(0x40FFFFFF), RoundedCornerShape(50)).clickable(onClick = tikla).padding(horizontal = 14.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    if (secili) { Icon(Icons.Rounded.Check, null, Modifier.size(15.dp), tint = Zemin); Spacer(Modifier.width(5.dp)) }
    else if (renk != null) { Box(Modifier.size(8.dp).background(renk, RoundedCornerShape(50))); Spacer(Modifier.width(7.dp)) }
    Metin(ad, 13.sp, if (secili) Zemin else Yazi, 600, 1)
}

@Composable
fun Bos(m: String, alt: String = "", yukseklik: Dp = 260.dp) = Column(Modifier.fillMaxWidth().height(yukseklik).padding(32.dp), Arrangement.Center, Alignment.CenterHorizontally) {
    Metin(m, 17.sp, kalin = 700)
    if (alt.isNotEmpty()) Text(alt, Modifier.padding(top = 8.dp), color = Soluk, fontSize = 14.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
}
