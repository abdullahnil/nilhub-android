package net.nilhub.app

import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch

class Uygulama : android.app.Application() {
    override fun onCreate() { super.onCreate(); Depo.kur(this); Bildirim.kur(this) }
}

class MainActivity : ComponentActivity() {
    /** Bildirimden gelen hedef yol ("seri/…", "kanal/…"). */
    private var hedef by mutableStateOf<String?>(null)

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.dark(0))
        if (b == null) hedef = intent.getStringExtra("yol")
        setContent { Tema { Kok(hedef) { hedef = null } } }
    }

    override fun onNewIntent(i: Intent) { super.onNewIntent(i); i.getStringExtra("yol")?.let { hedef = it } }
    override fun onStart() { super.onStart(); lifecycleScope.launch { Depo.yukle() }; lifecycleScope.launch { Guncelleme.denetle(this@MainActivity) } }
}

private val SEKMELER = listOf(
    Triple("ana", "Ana Sayfa", Icons.Rounded.Home to Icons.Outlined.Home),
    Triple("yeni", "Yeni", Icons.Rounded.VideoLibrary to Icons.Outlined.VideoLibrary),
    Triple("ara", "Ara", Icons.Rounded.Search to Icons.Rounded.Search),
    Triple("benim", "Listem", Icons.Rounded.Person to Icons.Rounded.PersonOutline),
)

/** Gezinme: yollar metin olarak bir yığında durur ("ana", "seri/<anahtar>", "kanal/<id>" …). */
@Composable
private fun Kok(hedef: String?, hedefAlindi: () -> Unit) {
    var yigin by rememberSaveable(stateSaver = listSaver({ it }, { it })) { mutableStateOf(listOf("ana")) }
    val durumlar = rememberSaveableStateHolder()
    val kapsam = rememberCoroutineScope()
    val git: (String) -> Unit = { yol -> if (yigin.last() != yol) yigin = yigin + yol }
    LaunchedEffect(hedef) { if (hedef != null) { git(hedef); hedefAlindi() } }
    BackHandler(yigin.size > 1 || yigin[0] != "ana") { yigin = if (yigin.size > 1) yigin.dropLast(1) else listOf("ana") }

    val veri = Depo.veri
    if (veri == null) {
        Column(Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally) {
            Logo(44.sp); Spacer(Modifier.height(28.dp))
            if (Depo.hata) {
                Metin("İçerik yüklenemedi. Bağlantını kontrol et.", renk = Soluk); Spacer(Modifier.height(18.dp))
                Dugme("Yeniden dene", Icons.Rounded.Refresh) { kapsam.launch { Depo.yukle(true) } }
            } else CircularProgressIndicator(Modifier.size(28.dp), color = Mor, strokeWidth = 3.dp)
        }
        return
    }
    Box(Modifier.fillMaxSize()) { Column(Modifier.fillMaxSize()) {
        AnimatedContent(yigin.last(), Modifier.weight(1f), transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(120)) }, label = "sayfa") { yol ->
            durumlar.SaveableStateProvider(yol) {
                val kim = yol.substringAfter("/", "")
                when (yol.substringBefore("/")) {
                    "ana" -> AnaSayfa(veri, git)
                    "yeni" -> YeniSayfa(veri, git)
                    "ara" -> AraSayfa(veri, git)
                    "benim" -> BenimSayfa(veri, git)
                    "akademi" -> AkademiSayfa(veri)
                    "web" -> WebSayfa(veri)
                    "seri" -> SeriSayfa(veri, kim, git)
                    "bolge" -> BolgeSayfa(veri, kim, git)
                    "kategoriler" -> KategorilerSayfa(veri, git)
                    "kategori" -> KategoriSayfa(veri, kim, git)
                    "kanal" -> KanalSayfa(veri, kim, git)
                    "yapim" -> YapimSayfa(veri, kim, git)
                    "yapimlar" -> YapimlarSayfa(veri, kim == "film", git)
                }
            }
        }
        Row(Modifier.fillMaxWidth().background(Yuzey).navigationBarsPadding().height(58.dp)) {
            for ((yol, ad, simge) in SEKMELER) {
                val secili = yigin[0] == yol
                Column(
                    Modifier.weight(1f).fillMaxHeight().clickable(remember { MutableInteractionSource() }, null) { yigin = listOf(yol) },
                    Arrangement.Center, Alignment.CenterHorizontally,
                ) {
                    Icon(if (secili) simge.first else simge.second, null, Modifier.size(24.dp), tint = if (secili) Yazi else Soluk)
                    Metin(ad, 11.sp, if (secili) Yazi else Soluk, if (secili) 700 else 500)
                }
            }
        }
    }
        // Kayan içerik saat ve simgelerle karışmasın
        Box(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(Zemin.copy(alpha = .72f)))
    }
}

// ---------------------------------------------------------------- dışarı açılanlar
private val DISARIDA = setOf("youtube.com", "youtu.be", "play.google.com")

/** Bağlantılar uygulamanın içinde açılır; YouTube gibi kendi uygulaması olanlar oraya gider. */
fun Context.adresAc(adres: String) {
    val u = Uri.parse(adres)
    val ev = u.host.orEmpty().lowercase()
    if (u.scheme != "https" || DISARIDA.any { ev == it || ev.endsWith(".$it") }) disariAc(adres)
    else startActivity(Intent(this, TarayiciActivity::class.java).putExtra("adres", adres), ActivityOptions.makeCustomAnimation(this, R.anim.alttan_gir, R.anim.dur).toBundle())
}

fun Context.disariAc(adres: String) {
    runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(adres))) }
        .onFailure { android.widget.Toast.makeText(this, "Bu bağlantıyı açacak uygulama yok", android.widget.Toast.LENGTH_SHORT).show() }
}

fun Context.paylas(metin: String) =
    startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, metin), null))
