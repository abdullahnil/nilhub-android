package net.nilhub.app

import android.Manifest
import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.edit
import androidx.work.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** Listemdeki serilere bölüm, takip edilen kanallara video gelince haber verir. Sunucuda hesap ya da anahtar yok; telefon siteye bakar. */
object Bildirim {
    private const val KANAL = "yeni"

    fun kur(c: Context) {
        c.getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(KANAL, "Yeni bölümler", NotificationManager.IMPORTANCE_DEFAULT))
        WorkManager.getInstance(c).enqueueUniquePeriodicWork("yeni", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<Denetle>(6, TimeUnit.HOURS).setConstraints(Constraints(requiredNetworkType = NetworkType.CONNECTED)).build())
    }

    fun izinIste(a: Activity) {
        if (Build.VERSION.SDK_INT >= 33 && a.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            a.requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
    }

    fun goster(c: Context, k: Kayit, metin: String) {
        if (Build.VERSION.SDK_INT >= 33 && c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val yol = if (k.anahtar.startsWith("k:")) "kanal/" + k.anahtar.drop(2) else "seri/" + k.anahtar
        val ac = PendingIntent.getActivity(c, k.anahtar.hashCode(), Intent(c, MainActivity::class.java).putExtra("yol", yol).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        NotificationManagerCompat.from(c).notify(k.anahtar.hashCode(), NotificationCompat.Builder(c, KANAL).setSmallIcon(R.drawable.bildirim).setColor(0xFF8B7CF6.toInt())
            .setContentTitle(k.ad).setContentText(metin).setStyle(NotificationCompat.BigTextStyle().bigText(metin)).setContentIntent(ac).setAutoCancel(true).build())
    }
}

class Denetle(c: Context, p: WorkerParameters) : CoroutineWorker(c, p) {
    override suspend fun doWork(): Result {
        val izlenen = withContext(Dispatchers.Main) { Depo.listem.toList() }.filter { !it.anahtar.startsWith("v:") }
        if (izlenen.isEmpty()) return Result.success()
        val akis = withContext(Dispatchers.IO) { runCatching { JSONObject(Depo.indir("/api/akis")) }.getOrNull() } ?: return Result.retry()
        val sayilar = (akis.dizi("listeler") + akis.dizi("kanallar").flatMap { it.dizi("seriler") }).associate { "l:" + it.metin("id") to it.optInt("sayi") }
        val kanallar = akis.dizi("kanallar").associateBy { "k:" + it.metin("id") }
        val ayar = applicationContext.getSharedPreferences("gorulen", Context.MODE_PRIVATE)
        ayar.edit {
            for (k in izlenen) {
                val eski = ayar.getString(k.anahtar, null)   // ilk bakışta yalnızca kaydedilir, bildirim gelmez
                val sayi = sayilar[k.anahtar]
                if (sayi != null && sayi > 0) {
                    val fark = sayi - (eski?.toIntOrNull() ?: sayi)
                    if (fark > 0) Bildirim.goster(applicationContext, k, if (fark == 1) "Yeni bölüm eklendi" else "$fark yeni bölüm eklendi")
                    putString(k.anahtar, "$sayi")
                }
                val son = kanallar[k.anahtar]?.dizi("videolar")?.maxByOrNull { it.metin("tarih") } ?: continue
                if (eski != null && son.metin("tarih") > eski) Bildirim.goster(applicationContext, k, son.metin("baslik"))
                if (eski == null || son.metin("tarih") > eski) putString(k.anahtar, son.metin("tarih"))
            }
        }
        return Result.success()
    }
}

/** Listeye ekler/çıkarır; ilk eklemede bildirim izni ister. */
fun Context.listemeEkle(k: Kayit) {
    Depo.listeDegistir(k)
    val eklendi = Depo.listede(k.anahtar)
    Toast.makeText(this, if (eklendi) "Listene eklendi" else "Listenden çıkarıldı", Toast.LENGTH_SHORT).show()
    if (eklendi && !k.anahtar.startsWith("v:")) (this as? Activity)?.let(Bildirim::izinIste)
}
