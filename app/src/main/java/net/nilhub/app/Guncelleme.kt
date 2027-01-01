package net.nilhub.app

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class Surum(val no: String, val adres: String)

/** APK mağazadan gelmediği için yeni sürümü uygulama kendisi haber verir: günde bir GitHub'daki son sürüme bakar. */
object Guncelleme {
    private const val DEPO = "abdullahnil/nilhub-android"
    var yeni by mutableStateOf<Surum?>(null); private set

    private fun ayar(c: Context) = c.getSharedPreferences("surum", Context.MODE_PRIVATE)

    suspend fun denetle(c: Context) {
        val a = ayar(c)
        if (System.currentTimeMillis() - a.getLong("bakildi", 0) > 24 * 3600_000L) {
            val s = withContext(Dispatchers.IO) { runCatching { sonSurum() }.getOrNull() }
            // Ulaşılamazsa zaman yazılmaz, sonraki açılışta yeniden denenir
            if (s != null) a.edit { putLong("bakildi", System.currentTimeMillis()); putString("no", s.no); putString("adres", s.adres) }
        }
        val s = Surum(a.getString("no", "").orEmpty(), a.getString("adres", "").orEmpty())
        yeni = s.takeIf { yeniMi(it.no, BuildConfig.VERSION_NAME) && it.no != a.getString("gecildi", "") }
    }

    fun gec(c: Context) { yeni?.let { s -> ayar(c).edit { putString("gecildi", s.no) } }; yeni = null }

    private fun sonSurum(): Surum? {
        val b = URL("https://api.github.com/repos/$DEPO/releases/latest").openConnection() as HttpURLConnection
        b.connectTimeout = 10_000; b.readTimeout = 10_000
        b.setRequestProperty("User-Agent", "nilHub-Android"); b.setRequestProperty("Accept", "application/vnd.github+json")
        try {
            if (b.responseCode != 200) return null
            val o = JSONObject(b.inputStream.bufferedReader().readText())
            val apk = o.dizi("assets").map { it.metin("browser_download_url") }.find { it.endsWith(".apk") } ?: return null
            return Surum(o.metin("tag_name").removePrefix("v"), apk).takeIf { apk.startsWith("https://github.com/$DEPO/") }
        } finally { b.disconnect() }
    }

    /** "1.10" > "1.9": parça parça sayı karşılaştırması. */
    fun yeniMi(aday: String, kurulu: String): Boolean {
        fun parca(s: String) = s.split(".").map { it.toIntOrNull() ?: 0 }
        val a = parca(aday); val k = parca(kurulu)
        for (i in 0 until maxOf(a.size, k.size)) { val f = (a.getOrElse(i) { 0 }).compareTo(k.getOrElse(i) { 0 }); if (f != 0) return f > 0 }
        return false
    }
}

@Composable
fun GuncellemeKarti() {
    val s = Guncelleme.yeni ?: return
    val c = LocalContext.current
    Row(
        Modifier.fillMaxWidth().padding(Kenar, 2.dp, Kenar, 12.dp).clip(Kose).background(Yuzey).border(1.dp, Gecis, Kose).padding(start = 14.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Metin("nilHub ${s.no} çıktı", 14.sp, kalin = 700)
            Metin("İndirip üstüne kur, listen silinmez.", 12.sp, Soluk)
        }
        Cip("İndir") { c.disariAc(s.adres) }
        IconButton({ Guncelleme.gec(c) }) { Icon(Icons.Rounded.Close, "Bu sürümü geç", tint = Soluk) }
    }
}
