# LessAddiction 1.5

*Less distraction. More life.* Aplikasi Android untuk mengurangi distraksi HP
(penerus **Pengingat Sosmed**). Bahasa Indonesia & English, mode gelap/terang.

## Fitur

| Fitur | Cara kerja |
|---|---|
| Blokir aplikasi | Layanan Aksesibilitas hanya membaca nama aplikasi yang dibuka, lalu menampilkan layar blokir |
| Blokir situs | VPN lokal yang hanya menyaring DNS; domain diblokir dijawab "tidak ditemukan" |
| Jadwal | Jam & hari, lintas tengah malam, aman setelah restart; bisa dijeda (riwayat tersimpan) |
| Blokir Cepat & sesi fokus | 15 mnt–2 jam atau durasi sendiri, hitung mundur di Beranda & notifikasi |
| Mode Ketat | Sesi terkunci; akhiri darurat setelah menunggu 30 detik |
| Daftar diizinkan | Mode "semua kecuali daftar" untuk sesi dan jadwal |
| Pengingat sosmed | Kartu di atas aplikasi (overlay) tiap 5/10/15/30 mnt atau sendiri; cadangan notifikasi |
| Statistik | Hari ini / 7 hari / 30 hari, aplikasi terbanyak, waktu fokus, riwayat blokir |
| Short blocker | YouTube Shorts & Instagram Reels dikenali dari ID elemen pemutar → tombol Kembali; TikTok ditutup. Reels dari chat tetap bisa dibuka |
| Pengingat tugas | Tulis tugas atau rekam pesan suara (maks. 5 menit); tampil di pop-up pengingat, layar blokir, Beranda, dan widget. File suara dihapus otomatis saat tugas selesai atau dihapus |
| Tab Disiplin: Tanya niat | Sebelum aplikasi sosmed terbuka: jeda napas, lalu "mau ngapain?". Bila cuma bosan, perasaan dicatat dan ditawari hal lain. Bila tetap dibuka, pilih 5–30 menit; setelah habis ditanya lagi |
| Tab Disiplin: Rutinitas harian | Kebiasaan dengan centang harian, rangkaian hari berturut-turut, dan widget Rutinitas |
| Tab Disiplin: Rencana + refleksi | Rencana hari ini dan besok (maks. 3), refleksi malam, notifikasi malam opsional |
| Tab Disiplin: Jurnal dorongan | Catat perasaan saat ingin scroll; ringkasan 7 hari (perasaan dan jam tersering) |
| Tab Disiplin: Pesan untuk diri sendiri | Muncul di layar tanya niat, layar blokir, dan pop-up pengingat |
| Widget | Batang 7 aplikasi terbanyak hari ini + ikon, ketuk untuk waktu per aplikasi; tanpa latar |
| Cadangkan & pulihkan | JSON tervalidasi; cadangan lokal (5 terakhir) dan ekspor/impor file |

Telepon, panggilan darurat, pengaturan sistem, dan layar utama tidak pernah diblokir.

## Struktur

```
app/src/main/java/id/asjelita/lessaddiction/
  ui/        tema, komponen, navigasi, layar (Compose, MVVM)
  domain/    aturan murni: BlockPolicy (blokir), UsageAccumulator (hitung pemakaian)
  data/      Room (db/, versi 3 + migrasi), DataStore, repository, cadangan
  engine/    blocking/ (Aksesibilitas), vpn/ (DNS), reminder/ (pengingat + overlay), analytics/
app/src/test/  tes unit (aturan blokir, DNS, pemakaian, format cadangan) + tes migrasi database (Robolectric)
```

## Build

Setiap push menjalankan tes unit, lint, lalu membuat APK rilis
(`.github/workflows/build-apk.yml`). Unduh `LessAddiction.apk` dari **Releases**.
APK ditandatangani dengan kunci tetap di `keystore/` (pemakaian pribadi; untuk
distribusi, pindahkan kunci ke GitHub Secrets).

## Privasi

Semua data tetap di HP. Tanpa akun, iklan, atau analitik. Hanya saat Blokir situs
menyala, pencarian domain diteruskan ke DNS publik (1.1.1.1 / 8.8.8.8).
Data aplikasi tidak ikut cadangan cloud Google.

## Batasan yang diketahui

- Play Protect (Enhanced Fraud Protection) memblokir pemasangan aplikasi luar Play Store yang memakai Aksesibilitas; matikan sementara saat memasang/memperbarui.
- Blokir situs: tidak bisa bersama VPN lain; per domain; bisa lolos lewat Secure DNS / Private DNS.
- Overlay bisa disembunyikan Android di beberapa layar sistem; muncul ≤20 detik setelah tepat interval.
- Android hanya menyimpan event rinci ±1 minggu; grafik 30 hari lengkap setelah aplikasi dipakai ±1 bulan.
