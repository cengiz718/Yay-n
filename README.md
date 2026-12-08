# GitVault

GitVault, Android üzerinde çalışan bir GitHub depo yöneticisi ve geliştirme yardımcısıdır.

## Özellikler

- GitHub depolarını görüntüleme ve yönetme; dal, dosya, commit, pull request ve Actions işlemleri.
- ZIP arşivlerini açma, düzenleme, oluşturma ve dosya transferi.
- Yerel Kasa: dosya ve paketleri Room metadata veritabanı ile uygulamanın özel dosya dizininde kalıcı saklama.
- Yapay zekâ yardımcıları: depo/ZIP kod taraması, hata açıklama ve düzeltme önerileri, proje üretimi.
- Yapay zekâ API anahtarı girilmediğinde sınırlı çevrimdışı biçim kontrolleri.

## Gereksinimler

- JDK 21
- Android SDK (compileSdk 36)
- Android Studio
- Android Gradle Plugin ve Kotlin sürümleri Gradle Version Catalog üzerinden yönetilir.

## Derleme

```bash
./gradlew :app:assembleDebug
```

## Test

```bash
./gradlew :app:testDebugUnitTest
```

## Lint

```bash
./gradlew :app:lintDebug
```

## API anahtarları

Uygulamayı açıp sağ üstteki **Ayarlar** bölümünden GitHub kullanıcı adını ve GitHub PAT değerini girin. Yapay zekâ özellikleri için aynı ekrandan OpenAI, DeepSeek veya Anthropic Claude API anahtarlarından kullanacağınızı ekleyebilirsiniz. Temel çevrimdışı kontroller API anahtarı olmadan da çalışır.

## Güvenlik

- GitHub PAT ve yapay zekâ API anahtarları Android Keystore tarafından korunan AES-GCM anahtarıyla cihazda şifreli saklanır.
- Eski DataStore düz metin anahtarları ilk ayar okumasında şifreli biçime taşınır.
- Android uygulama yedeklemesi kapalıdır; sırlar sistem yedeklerine dahil edilmez.
- Gerçek token, API anahtarı veya imzalama parolasını asla Git deposuna eklemeyin.
- Release imzası için `KEYSTORE_PATH`, `STORE_PASSWORD` ve `KEY_PASSWORD` ortam değişkenleri gerekir.

## Yerel Kasa

Yerel Kasa kayıtları yalnızca bu cihazda tutulur. Kayıt metaverileri Room veritabanında, dosya içeriği uygulamanın özel `filesDir` dizininde saklanır. Sunucu senkronizasyonu veya cihazlar arası paylaşım hizmeti yoktur. Yerel paylaşım kodu yalnızca bu cihazdaki kaydı tanımlar.

## Lisans

Lisans belirtilmemiş.
