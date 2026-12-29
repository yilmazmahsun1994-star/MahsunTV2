# Mahsun TV Browmuser

Android TV (Xiaomi Mi Box 3 ve benzerleri) için kumandayla kullanılan web tarayıcı.

- **Paket adı:** `com.mahsuntv04` (Android en az bir nokta ister; tek başına `mahsuntv04` kurulamaz)
- **Gereken sürüm:** Android 6.0 ve üstü

## Özellikler

- **Pürüzsüz imleç:** Her ekran yenilemesinde (60 Hz) bir adım ilerler; yumuşak kalkar ve durur.
- **Sol tuşlar:** İmleç sol kenara değince belirir, imleç uzaklaşınca kaybolur.
- **Pop-up ve reklam engelleyici:** Yaklaşık 55 bin EasyList alan kuralı, görünmez reklam katmanı koruması,
  reklam yönlendirmesi engeli. Site bazında kapatılabilir; yanlış engellenen pencere menüden açılır.
- **Video yakalayıcı:** Sayfadaki HLS, DASH, MP4, WebM ve MKV adreslerini listeler. Uygulama içinde veya
  VLC/MX Player gibi bir oynatıcıda açar; tek dosyalı videoları indirir.
- **Son kullanılanlar** ve **Geçmiş** bölümleri.
- Kayan açılış ve kapanış yazıları, **Kapat** tuşu.

## Kumanda

| Tuş | İşlev |
|---|---|
| Yön tuşları | İmleci gezdirir; üst, alt ve sağ kenarda sayfayı kaydırır |
| Tamam | Tıklar (açılış yazısını da atlar) |
| Tamam (uzun) veya Menü | Sol tuşları açar |
| Geri | Önceki sayfa; ana sayfada iki kez basınca uygulamayı kapatır |
| Oynatıcıda sağ/sol | 10 saniye ileri/geri |

## Sınırlar

- DRM korumalı yayınlar (Netflix vb.) ve YouTube gibi akışı parçalayan siteler yakalanamaz.
- HLS/DASH yayınlar oynatılır, indirilemez.
- Sayfayla aynı alan adından gelen reklamlar engellenemez.

## Derleme

```
./gradlew testReleaseUnitTest assembleRelease
```

APK: `app/build/outputs/apk/release/app-release.apk`. GitHub'da **Actions > APK derle** çalışmasının
**Artifacts** bölümünden de indirilebilir.

`app/kisisel.keystore` herkese açık bir imza anahtarıdır, yalnızca kişisel kurulum içindir. Uygulamayı
yayımlayacaksanız kendi gizli anahtarınızla imzalayın.

Reklam listesini tazelemek için: `python3 tools/reklam_listesi_guncelle.py`

## Kullanılan açık kaynaklar

| Kaynak | Kullanım | Lisans |
|---|---|---|
| [EasyList](https://easylist.to) | `reklam_alanlari.txt` (değiştirilmiş alt küme) | CC BY-SA 3.0 / GPLv3 |
| [TV Bro](https://github.com/truefedex/tv-bro) | İmleç yaklaşımı için örnek alındı, kod kopyalanmadı | BSD-3-Clause |
| [AndroidX Media3](https://github.com/androidx/media) | Video oynatıcı | Apache 2.0 |
| [AndroidX Webkit, RecyclerView](https://github.com/androidx/androidx) | WebView desteği, listeler | Apache 2.0 |
| [Material Icons](https://github.com/google/material-design-icons) | Tuş simgeleri | Apache 2.0 |
