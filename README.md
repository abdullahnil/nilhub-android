# nilHub Android

[nilhub.net](https://nilhub.net) için Android uygulaması (Kotlin + Jetpack Compose, Android 8+).

- Günlük değişen vitrin, raflar, kategoriler, arama
- Kaldığın yerden devam, otomatik sonraki bölüm, tam ekran, küçük pencere
- Listem ve kanal takibi; yeni bölümde bildirim (telefon 6 saatte bir siteye bakar)
- İnternet yokken son kaydedilen içerikle açılır

İçerik sitenin herkese açık API'lerinden gelir; videolar YouTube'un kendi gömülü oynatıcısında açılır.

## Derleme

`local.properties` içinde `sdk.dir`, JDK 17 ya da 21:

    JAVA_HOME=~/.jdks/temurin-21 ./gradlew :app:assembleRelease

Yazı tipleri: Plus Jakarta Sans (OFL), Ubuntu (UFL); lisansları `lisanslar/` içinde.
