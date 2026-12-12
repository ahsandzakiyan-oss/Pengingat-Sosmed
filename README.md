# LessAddiction

*Less distraction. More life.* Aplikasi Android untuk mengurangi distraksi HP,
penerus **Pengingat Sosmed**.

Kotlin · Jetpack Compose · Material 3 · MVVM · Room · DataStore.

## Struktur

```
app/src/main/java/id/asjelita/lessaddiction/
  ui/            tema, komponen, navigasi, 5 layar (Home, Block, Schedule, Insights, Settings)
  domain/        model data
  data/          Room (db/), daftar blokir, aplikasi terpasang, DataStore (settings/)
  engine/
    analytics/   pembaca data penggunaan Android
    reminder/    layanan pengingat sosmed (dari Pengingat Sosmed)
    blocking/    blokir aplikasi lewat Aksesibilitas + layar blokir
    scheduling/  jadwal, Quick Block, Strict Mode, jeda (Fase 3)
```

## Build

Setiap push ke GitHub membuat APK otomatis (`.github/workflows/build-apk.yml`).
Unduh `LessAddiction.apk` dari halaman **Releases**.

APK ditandatangani dengan kunci tetap di `keystore/` supaya versi baru bisa
menimpa versi lama tanpa menghapus aplikasi. Kunci ini hanya untuk pemakaian
pribadi; bila aplikasi akan disebarkan, pindahkan kunci ke GitHub Secrets.

## Privasi

Semua data tetap di HP. Tidak ada akun, iklan, analitik, atau pengiriman data.
