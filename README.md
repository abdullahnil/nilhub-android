# nilHub Android

[nilhub.net](https://nilhub.net) için Android uygulaması (Kotlin + Jetpack Compose, Android 8+).

- Günlük değişen vitrin, raflar, kategoriler, arama
- Kaldığın yerden devam, otomatik sonraki bölüm, tam ekran, küçük pencere
- Listem ve kanal takibi; yeni bölümde bildirim (telefon 6 saatte bir siteye bakar)
- nilAkademi: videoyla akan İngilizce-Türkçe döküm, kalıp kartları, tekrar, PDF kitapçık
- Web: seçilmiş siteler uygulamanın içinde açılır
- "Bana bir şey seç": seçkiden rastgele bir seri
- Yeni sürüm çıkınca haber verir (günde bir GitHub'a bakar)
- İnternet yokken son kaydedilen içerikle açılır

İçerik sitenin herkese açık API'lerinden gelir; videolar YouTube'un kendi gömülü oynatıcısında açılır.

## Kurulum

[Son sürümün](https://github.com/abdullahnil/nilhub-android/releases/latest) APK'sını indirip aç. Güncellemeleri [Obtainium](https://github.com/ImranR98/Obtainium) ile izlemek için uygulama adresi olarak `https://github.com/abdullahnil/nilhub-android` ekle.

## Derleme

`local.properties` içinde `sdk.dir`, JDK 17 ya da 21:

    JAVA_HOME=~/.jdks/temurin-21 ./gradlew :app:assembleRelease

## Lisans

Copyright (C) 2027 Abdullah Nil

Kod [GNU GPL v3](LICENSE) ile lisanslıdır. nilHub adı ve logosu bu lisansa dahil değildir.

Yazı tipleri kendi lisanslarındadır: Plus Jakarta Sans (OFL), Ubuntu (UFL); metinleri `lisanslar/` içinde.
