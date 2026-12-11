# Pengingat Sosmed

Aplikasi Android sederhana yang menghitung berapa lama aplikasi media sosial
(Instagram, TikTok, YouTube, Facebook, X, dll.) dibuka hari ini, lalu memberi
pengingat istirahat:

- setiap 10–60 menit pemakaian sosmed **tanpa henti** (bisa diatur), dan
- saat total harian melewati batas yang ditentukan.

## Cara mendapatkan file .apk

Setiap kali folder ini diunggah ke GitHub, file APK dibuat otomatis oleh
GitHub Actions (`.github/workflows/build-apk.yml`). Ambil hasilnya dari
halaman **Releases** repo (file `PengingatSosmed.apk`).

## Izin yang dipakai

- **Akses penggunaan**: untuk membaca lama pemakaian aplikasi. Data hanya
  diproses di HP, tidak dikirim ke mana pun.
- **Notifikasi**: untuk menampilkan pengingat.
