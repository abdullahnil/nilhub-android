package net.nilhub.app

import org.json.JSONArray
import org.json.JSONObject
import java.time.OffsetDateTime
import java.util.Locale

// nilhub.net'in herkese açık API'lerinden gelen içerik (/api/icerik, /api/akis, /ders/dersler.json).

data class Bolum(val id: String, val ad: String, val sezon: Int = 0)

/** Belgesel, program, ders ya da müzik listesi. [listeId] varsa bölümler /api/liste'den gelir. */
data class Seri(
    val anahtar: String, val ad: String, val aciklama: String, val grup: String, val kanal: String,
    val bolge: String, val kapak: String, val sayi: Int, val videolar: List<Bolum>, val listeId: String?,
    val ilk: String = videolar.firstOrNull()?.id ?: kapak,
)

data class Video(
    val id: String, val baslik: String, val tarih: Long, val izlenme: Long,
    val kanalId: String, val kanal: String, val kategori: String,
)

data class Kanal(val id: String, val ad: String, val kategori: String, val videolar: List<Video>, val seriler: List<Seri>)
data class Kategori(val id: String, val ad: String, val renk: Long)
data class Yapim(
    val slug: String, val ad: String, val digerAd: String, val yil: Int, val afis: String, val fragman: String,
    val turler: List<String>, val puan: Double, val bolum: Int, val izlenen: Int, val film: Boolean, val sirada: Boolean,
    val kaldigi: String,
) { val anahtar get() = (if (film) "f:" else "d:") + slug }

data class Site(val ad: String, val aciklama: String, val grup: String, val adres: String)

/** nilAkademi dersinin kartı (/ders/dersler.json). Döküm ve kalıplar [DersVerisi]'nde. */
data class Ders(
    val id: String, val ad: String, val aciklama: String, val seviye: String, val sure: String, val kalip: Int, val kapak: String, val pdf: String,
) { val alt get() = listOf(seviye, sure).filter(String::isNotEmpty).joinToString(" · ") }

const val SITE = "https://nilhub.net"
const val AKADEMI = "https://akademi.nilhub.net"
const val MUZIK_KANAL = "https://music.youtube.com/@nilistatic"
val TR: Locale = Locale.forLanguageTag("tr")
val BOLGELER = linkedMapOf("belgeseller" to "Belgeseller", "programlar" to "Programlar", "egitimler" to "Eğitimler", "muzikler" to "Müzik")

class Veri(icerik: JSONObject, akis: JSONObject, dersler: JSONArray) {
    /** Gömülü oynatıcıda açılmayan bölümler (yaş sınırı, gömme yasağı); sunucu denetler. */
    val oynamaz: Set<String> = akis.optJSONArray("oynamaz")?.let { a -> (0 until a.length()).map { a.optString(it) }.toSet() }.orEmpty()
    val kategoriler: List<Kategori> = icerik.dizi("kategoriler").map { Kategori(it.metin("id"), it.metin("ad"), renkCoz(it.metin("renk"))) }
    val kategoriHaritasi = kategoriler.associateBy { it.id }

    val kanallar: List<Kanal> = akis.dizi("kanallar").map { k ->
        val id = k.metin("id"); val ad = k.metin("ad"); val kat = k.metin("kategori")
        Kanal(
            id, ad, kat,
            k.dizi("videolar").map { Video(it.metin("id"), it.metin("baslik"), zaman(it.metin("tarih")), it.optLong("izlenme"), id, ad, kat) },
            k.dizi("seriler").map {
                Seri("l:" + it.metin("id"), it.metin("ad"), "", "", ad, "kanal", it.metin("kapak"), it.optInt("sayi"), emptyList(), it.metin("id"))
            },
        )
    }
    val videolar: List<Video> = kanallar.flatMap { it.videolar }.distinctBy { it.id }.sortedByDescending { it.tarih }
    val arsiv: Kanal? = kanallar.find { it.kategori == "arsiv" }

    val seriler: List<Seri> = run {
        val ozet = akis.dizi("listeler").associateBy { it.metin("id") }
        BOLGELER.keys.flatMap { bolge ->
            icerik.dizi(bolge).mapNotNull { o ->
                when (o.metin("tur")) {
                    "liste" -> {
                        val l = ozet[o.metin("id")]
                        Seri("l:" + o.metin("id"), o.metin("ad"), o.metin("aciklama"), o.metin("grup"),
                            o.metin("kanal").ifEmpty { l?.metin("kanal").orEmpty() }, bolge, l?.metin("kapak").orEmpty(),
                            l?.optInt("sayi") ?: 0, emptyList(), o.metin("id"), l?.metin("ilk").orEmpty().ifEmpty { l?.metin("kapak").orEmpty() })
                    }
                    "seri" -> {
                        val v = o.dizi("videolar").map { Bolum(it.metin("id"), it.metin("ad"), it.optInt("sezon")) }
                        if (v.isEmpty()) null
                        else Seri("s:" + o.metin("ad"), o.metin("ad"), o.metin("aciklama"), o.metin("grup"), o.metin("kanal"), bolge, v[0].id, v.size, v, null)
                    }
                    else -> null
                }
            }
        }.distinctBy { it.anahtar }
    }
    private val seriHaritasi = (kanallar.flatMap { it.seriler } + seriler).associateBy { it.anahtar }
    fun seri(anahtar: String) = seriHaritasi[anahtar]
    fun kanal(id: String) = kanallar.find { it.id == id }

    val siteler: List<Site> = (icerik.dizi("siteler") + icerik.dizi("egitimler").filter { it.metin("tur") == "baglanti" })
        .filter { it.metin("adres").startsWith("http") }
        .map { Site(it.metin("ad"), it.metin("aciklama"), it.metin("grup"), it.metin("adres")) }
        .distinctBy { it.adres }
    /** Eğitimler bölümüne eklenmiş siteler; Eğitimler sayfasında da görünür. */
    val egitimSiteleri: List<Site> = icerik.dizi("egitimler").filter { it.metin("tur") == "baglanti" }.map { it.metin("adres") }.toSet()
        .let { a -> siteler.filter { it.adres in a } }
    /** Abdullah'ın kendi sayfaları. */
    val baglantilar: List<Site> = listOfNotNull(
        Site("abdullahnil.com", "Abdullah'ın kişisel sitesi", "", "https://abdullahnil.com"),
        Site("nilhub.net", "Bu uygulamanın sitesi", "", SITE),
        icerik.optJSONObject("trakt")?.takeIf { it.optBoolean("acik") && it.metin("kullanici").isNotEmpty() }
            ?.let { Site("Trakt", "İzlediği dizi ve filmlerin tamamı", "", "https://trakt.tv/users/" + it.metin("kullanici")) },
        Site("YouTube Music", "Çalma listeleri", "", MUZIK_KANAL),
    )

    val dersler: List<Ders> = dersler.nesneler().map {
        fun adres(ad: String) = it.metin(ad).let { x -> if (x.startsWith("/")) SITE + x else x }
        Ders(it.metin("id"), it.metin("ad"), it.metin("aciklama"), it.metin("seviye"), it.metin("sure"), it.optInt("kalip"), adres("kapak"), adres("pdf"))
    }

    val yapimlar: List<Yapim> = akis.optJSONObject("trakt")?.let { t ->
        listOf("diziler" to false, "filmler" to true).flatMap { (tur, film) ->
            val o = t.optJSONObject(tur)
            listOf("izlenen" to false, "liste" to true).flatMap { (ad, sirada) -> o?.dizi(ad).orEmpty().map { yapim(it, film, sirada) } }
        }
    }.orEmpty().distinctBy { it.anahtar }

    private fun yapim(o: JSONObject, film: Boolean, sirada: Boolean) = Yapim(
        o.metin("slug"), o.metin("ad"), o.metin("digerAd"), o.optInt("yil"), o.metin("afis"), o.metin("fragman"),
        o.optJSONArray("turler")?.let { a -> (0 until a.length()).map { TURLER[a.optString(it)] ?: a.optString(it) } }.orEmpty(),
        o.optDouble("puan", 0.0), o.optInt("bolum"), o.optInt("izlenen"), film, sirada,
        o.optJSONObject("kaldigi")?.let { "${it.optInt("sezon")}. sezon ${it.optInt("bolum")}. bölüm" }.orEmpty(),
    )
}

private val TURLER = mapOf(
    "drama" to "Dram", "crime" to "Suç", "thriller" to "Gerilim", "comedy" to "Komedi", "action" to "Aksiyon", "adventure" to "Macera",
    "science-fiction" to "Bilim kurgu", "fantasy" to "Fantastik", "horror" to "Korku", "mystery" to "Gizem", "romance" to "Romantik",
    "history" to "Tarih", "war" to "Savaş", "documentary" to "Belgesel", "animation" to "Animasyon", "family" to "Aile", "music" to "Müzik",
    "western" to "Vahşi Batı", "anime" to "Anime", "children" to "Çocuk", "superhero" to "Süper kahraman", "biography" to "Biyografi",
    "suspense" to "Gerilim", "soap" to "Pembe dizi", "musical" to "Müzikal", "reality" to "Gerçeklik", "mini-series" to "Mini dizi",
)

// ---------------------------------------------------------------- JSON yardımcıları
fun JSONObject.metin(ad: String): String = if (isNull(ad)) "" else optString(ad, "")
fun JSONObject.dizi(ad: String): List<JSONObject> = optJSONArray(ad)?.nesneler().orEmpty()
fun JSONArray.nesneler(): List<JSONObject> = (0 until length()).mapNotNull { optJSONObject(it) }
private fun zaman(s: String) = runCatching { OffsetDateTime.parse(s).toInstant().toEpochMilli() }.getOrDefault(0L)
private fun renkCoz(s: String) = s.removePrefix("#").takeIf { it.length == 6 }?.toLongOrNull(16)?.let { 0xFF000000 or it } ?: 0xFF8B7CF6

// ---------------------------------------------------------------- biçim
fun zamanOnce(ms: Long): String {
    if (ms <= 0) return ""
    val sn = (System.currentTimeMillis() - ms) / 1000
    for ((s, ad) in listOf(31536000L to "yıl", 2592000L to "ay", 604800L to "hafta", 86400L to "gün", 3600L to "saat", 60L to "dakika"))
        if (sn >= s) return "${sn / s} $ad önce"
    return "az önce"
}

fun sayiYaz(n: Long): String = when {
    n >= 1_000_000 -> String.format(TR, "%.1f", n / 1e6).removeSuffix(",0") + " Mn"
    n >= 1_000 -> "${Math.round(n / 1e3)} B"
    else -> "$n"
}

/** Listedeki adların çoğunda tekrarlanan parçaları atar (sitedeki bolumAdlari'nın aynısı). */
fun bolumAdlari(adlar: List<String>): List<String> {
    val ayrac = Regex("""\s+[-|–—/]\s+|\s*\|\s*|\s*\(([^)]*)\)""")
    fun parcala(ad: String): List<String> {
        val cikan = mutableListOf<String>(); var son = 0
        for (m in ayrac.findAll(ad)) { cikan += ad.substring(son, m.range.first); m.groups[1]?.let { cikan += it.value }; son = m.range.last + 1 }
        cikan += ad.substring(son)
        return cikan.map { it.trim() }.filter { it.isNotEmpty() }
    }
    val rakam = Regex("""\d+"""); val bosluk = Regex("""\s+"""); val ikiNokta = Regex(""":\s+""")
    fun anahtar(x: String) = x.lowercase(TR).replace(rakam, "#").replace(bosluk, " ")
    val sayac = HashMap<String, Int>(); val onek = HashMap<String, Int>()
    for (ad in adlar) {
        parcala(ad).map(::anahtar).toSet().forEach { sayac.merge(it, 1, Int::plus) }
        ad.split(ikiNokta).dropLast(1).map(::anahtar).toSet().forEach { onek.merge(it, 1, Int::plus) }
    }
    val esik = maxOf(2.0, adlar.size * 0.4)
    val kalite = Regex("""\s*\b(\d{3,4}p|4k|full hd|hd|türkçe dublaj|türkçe d\.?)(?=\s|$)""", RegexOption.IGNORE_CASE)
    val yalnizNo = Regex("""^(b|bölüm|episode|ep)\s*\.?\s*\d+$""", RegexOption.IGNORE_CASE)
    return adlar.map { ad ->
        parcala(ad).filter { (sayac[anahtar(it)] ?: 0) < esik && !yalnizNo.matches(it) }
            .map { x -> x.split(ikiNokta).let { l -> l.filterIndexed { i, o -> i == l.lastIndex || (onek[anahtar(o)] ?: 0) < esik } }.joinToString(": ") }
            .map { it.replace(kalite, "").trim() }.filter { it.isNotEmpty() }
            .joinToString(" · ").ifEmpty { ad }
    }
}
