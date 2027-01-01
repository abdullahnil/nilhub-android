package net.nilhub.app

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Listeme eklenen seri ("s:", "l:"), video ("v:") ya da kanal ("k:"). Akıştan düşse de kartı çizilebilsin diye adı ve kapağı da durur. */
data class Kayit(val anahtar: String, val ad: String, val alt: String, val kapak: String)

/** Kaldığın yer: seri başına (ya da tek videoda video başına) bir kayıt. */
data class Devam(val anahtar: String, val ad: String, val etiket: String, val videoId: String, val zaman: Long)
data class Konum(val sn: Int, val sure: Int) {
    val oran get() = if (sure > 0) (sn.toFloat() / sure).coerceIn(0f, 1f) else 0f
    val bitti get() = oran >= .93f
}

/** Uygulamanın tek veri kaynağı: siteden gelen içerik + telefonda duran listem/izleme kayıtları. */
object Depo {
    var veri by mutableStateOf<Veri?>(null); private set
    var hata by mutableStateOf(false); private set
    var yenileniyor by mutableStateOf(false); private set
    val listem = mutableStateListOf<Kayit>()
    val devam = mutableStateListOf<Devam>()
    val konumlar = mutableStateMapOf<String, Konum>()
    /** Bu telefonda açılmadığı görülen videolar (sunucunun listesine ek: ülke engeli, kanal videoları). */
    private val acilmayan = mutableStateMapOf<String, Boolean>()
    private val bolumOnbellek = HashMap<String, List<Bolum>>()
    private lateinit var ayar: SharedPreferences
    private lateinit var klasor: File
    private var sonYenileme = 0L

    fun kur(c: Context) {
        ayar = c.getSharedPreferences("nilhub", Context.MODE_PRIVATE)
        klasor = c.filesDir
        fun oku(ad: String) = runCatching { JSONArray(ayar.getString(ad, "[]")).nesneler() }.getOrDefault(emptyList())
        listem += oku("listem").map { Kayit(it.metin("a"), it.metin("ad"), it.metin("alt"), it.metin("k")) }
        devam += oku("devam").map { Devam(it.metin("a"), it.metin("ad"), it.metin("e"), it.metin("v"), it.optLong("z")) }
        ayar.getStringSet("acilmayan", null)?.forEach { acilmayan[it] = true }
        trKip = ayar.getInt("trKip", 0)
        ayar.all.forEach { (k, v) -> if (k.startsWith("ogrenildi:")) (v as? Set<*>)?.let { s -> ogrenilen[k.substringAfter(":")] = s.mapNotNull { it.toString().toIntOrNull() }.toSet() } }
        oku("konum").forEach { konumlar[it.metin("v")] = Konum(it.optInt("s"), it.optInt("t")) }
    }

    // ------------------------------------------------------------ içerik
    /** Önce telefondaki son kopya gösterilir, sonra siteden yenilenir. */
    suspend fun yukle(zorla: Boolean = false) {
        if (yenileniyor || (!zorla && veri != null && System.currentTimeMillis() - sonYenileme < 10 * 60_000)) return
        yenileniyor = true; hata = false
        try {
            if (veri == null) withContext(Dispatchers.IO) {
                runCatching { coz(File(klasor, "icerik.json").readText(), File(klasor, "akis.json").readText(), File(klasor, "dersler.json").readText()) }.getOrNull()
            }?.let { veri = it }
            val yeni = withContext(Dispatchers.IO) {
                runCatching {
                    val (i, a, d) = coroutineScope {
                        val i = async { indir("/api/icerik") }; val a = async { indir("/api/akis") }
                        val d = async { runCatching { indir("/ders/dersler.json") }.getOrDefault("[]") }
                        Triple(i.await(), a.await(), d.await())
                    }
                    coz(i, a, d).also {
                        // Yalnızca başarıyla çözülen yanıt saklanır; yarım yazılmış dosya kalmasın diye önce geçici dosya
                        for ((ad, m) in listOf("icerik" to i, "akis" to a, "dersler" to d))
                            File(klasor, "$ad.yeni").run { writeText(m); renameTo(File(klasor, "$ad.json")) }
                    }
                }.getOrNull()
            }
            if (yeni != null) { veri = yeni; sonYenileme = System.currentTimeMillis(); synchronized(bolumOnbellek) { bolumOnbellek.clear() } } else hata = true
        } finally { yenileniyor = false }
    }

    private fun coz(i: String, a: String, d: String) = Veri(JSONObject(i), JSONObject(a), JSONArray(d))

    fun indir(yol: String): String {
        val b = URL(SITE + yol).openConnection() as HttpURLConnection
        b.connectTimeout = 15_000; b.readTimeout = 30_000
        b.setRequestProperty("User-Agent", "nilHub-Android")
        try {
            if (b.responseCode != 200) throw java.io.IOException("HTTP ${b.responseCode}")
            return b.inputStream.bufferedReader().readText()
        } finally { b.disconnect() }
    }

    /** Bölümler; hata olursa null, sunucu bu listeyi bilmiyorsa (kanal serileri) boş liste. */
    suspend fun bolumler(s: Seri): List<Bolum>? {
        if (s.listeId == null) return s.videolar
        synchronized(bolumOnbellek) { bolumOnbellek[s.listeId] }?.let { return it }
        return withContext(Dispatchers.IO) {
            runCatching {
                val ham = JSONObject(indir("/api/liste?id=" + java.net.URLEncoder.encode(s.listeId, "UTF-8"))).dizi("bolumler")
                val adlar = ham.map { it.metin("ad") }.let { if (s.bolge == "muzikler") it else bolumAdlari(it) }
                ham.mapIndexed { i, o -> Bolum(o.metin("id"), adlar[i]) }.distinctBy { it.id }
                    .also { l -> if (l.isNotEmpty()) synchronized(bolumOnbellek) { bolumOnbellek[s.listeId] = l } }
            }.getOrNull()
        }
    }

    // ------------------------------------------------------------ nilAkademi
    /** Ders başına öğrenildi işaretli kalıplar. */
    private val ogrenilen = mutableStateMapOf<String, Set<Int>>()
    fun ogrenilen(ders: String): Set<Int> = ogrenilen[ders].orEmpty()
    fun ogrenildiYap(ders: String, kalip: Int, ogrenildi: Boolean) {
        val s = if (ogrenildi) ogrenilen(ders) + kalip else ogrenilen(ders) - kalip
        ogrenilen[ders] = s
        ayar.edit { putStringSet("ogrenildi:$ders", s.map { it.toString() }.toSet()) }
    }
    /** Derste Türkçe satır: 0 açık, 1 bulanık, 2 kapalı. */
    var trKip by mutableStateOf(0); private set
    fun trKipYap(k: Int) { trKip = k; ayar.edit { putInt("trKip", k) } }

    /** Dersin dökümü ve kalıpları. Bağlantı yoksa telefondaki son kopya. */
    suspend fun ders(id: String): DersVerisi? = withContext(Dispatchers.IO) {
        if (!Regex("[a-z0-9-]+").matches(id)) return@withContext null
        val dosya = File(klasor, "ders-$id.json")
        runCatching { indir("/ders/veri/$id.json").let { m -> DersVerisi(JSONObject(m)).also { dosya.writeText(m) } } }.getOrNull()
            ?: runCatching { DersVerisi(JSONObject(dosya.readText())) }.getOrNull()
    }

    // ------------------------------------------------------------ listem
    fun listede(anahtar: String) = listem.any { it.anahtar == anahtar }
    fun listeDegistir(k: Kayit) {
        if (!listem.removeAll { it.anahtar == k.anahtar }) listem.add(0, k)
        val a = JSONArray(listem.map { JSONObject().put("a", it.anahtar).put("ad", it.ad).put("alt", it.alt).put("k", it.kapak) })
        ayar.edit { putString("listem", a.toString()) }
    }

    // ------------------------------------------------------------ izleme
    fun oynamaz(id: String) = id in acilmayan || veri?.oynamaz?.contains(id) == true
    fun oynamazYap(id: String, oynamaz: Boolean) {
        if (oynamaz == (id in acilmayan)) return
        if (oynamaz) acilmayan[id] = true else acilmayan.remove(id)
        ayar.edit { putStringSet("acilmayan", acilmayan.keys.toSet()) }
    }
    fun basladi(d: Devam) { devam.removeAll { it.anahtar == d.anahtar }; devam.add(0, d); while (devam.size > 40) devam.removeAt(devam.lastIndex); devamYaz() }
    fun devamSil(anahtar: String) { devam.removeAll { it.anahtar == anahtar }; devamYaz() }
    fun konumYaz(id: String, k: Konum) { konumlar[id] = k }
    fun izlendiYap(id: String, izlendi: Boolean) { if (izlendi) konumlar[id] = Konum(1, 1) else konumlar.remove(id); konumlariSakla() }
    fun gecmisiSil() { devam.clear(); konumlar.clear(); devamYaz(); konumlariSakla() }

    private fun devamYaz() = ayar.edit {
        putString("devam", JSONArray(devam.map { JSONObject().put("a", it.anahtar).put("ad", it.ad).put("e", it.etiket).put("v", it.videoId).put("z", it.zaman) }).toString())
    }
    fun konumlariSakla() = ayar.edit {
        putString("konum", JSONArray(konumlar.map { (v, k) -> JSONObject().put("v", v).put("s", k.sn).put("t", k.sure) }).toString())
    }
}

fun Seri.kayit() = Kayit(anahtar, ad, kanal, kapak)
fun Video.kayit() = Kayit("v:$id", baslik, kanal, id)
fun Kanal.kayit() = Kayit("k:$id", ad, "Kanal", videolar.firstOrNull()?.id.orEmpty())
