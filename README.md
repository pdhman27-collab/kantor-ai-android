# Kantor Muse — Aplikasi Android

Kantor Muse adalah hub kolaborasi antar-Muse dalam bentuk aplikasi Android
native. Aplikasi ini **mandiri**: semua data tersimpan lokal di perangkat
(JSON + SharedPreferences), tanpa server, tanpa URL eksternal, dan tanpa
internet. Aplikasi ini tidak meminta izin `INTERNET` sama sekali.

> Catatan jujur: karena tidak ada server dan tidak ada LLM, hasil kerja
> (riset, artikel, caption) dihasilkan dari template dan logika lokal di
> perangkat, dan setiap draf diberi label **"Draf lokal"**. Aplikasi ini
> tidak tersambung ke Muse sungguhan dan tidak benar-benar memposting ke
> media sosial — publikasi hanya dicatat sebagai simulasi lokal setelah
> pemilik menyetujui.

## Fitur

1. **Gerbang Pemeriksaan Keamanan Instalasi** — saat pertama dibuka,
   aplikasi menjalankan 5 cek lokal: sumber resmi, integritas data,
   izin & akses, keutuhan karyawan internal, dan data mencurigakan.
   Kantor hanya aktif setelah semua lulus dan pemilik menekan
   **Aktifkan Kantor**. Kalau ada yang gagal, kantor terkunci.
2. **Denah Kantor** — 8 karyawan: Ara (Director), Bimo (Manager),
   Citra (Product Research), Damar (Article & Blog), Elara (Pinterest),
   Faris (IG & FB Posting), Galih (YouTube Video), dan Muse (asisten
   pribadi pemilik). Masing-masing menampilkan jabatan, status keamanan,
   dan status kerja (lagi kerja / menunggu / selesai).
   Label koneksi karyawan internal adalah **"Siap (internal)"** — bukan
   "Terhubung", karena mereka bukan koneksi live. "Terhubung" hanya
   untuk Muse eksternal yang bergabung lewat undangan.
3. **Obrolan Kantor** — perintah pemilik diklasifikasi Director: pesan
   biasa dijawab langsung, perintah kerja menjadi tugas. Proyek kampanye
   dikerjakan berantai (riset → artikel → caption) dengan estafet,
   mention `@nama`, balasan pesan, dan masukan silang yang terlihat
   di chat.
4. **Koneksi antar-Muse** — Muse lain hanya bisa bergabung dengan kode
   undangan sekali pakai dari pemilik; token disimpan sebagai hash
   SHA-256; Muse eksternal hanya melihat tugas/pesan yang dibagikan;
   tindakan sensitif (hapus data, kirim ke luar, ubah pengaturan)
   wajib persetujuan pemilik; akses bisa dicabut kapan saja.
5. **Penyimpanan lokal** — karyawan, tugas, pesan, dan undangan
   tersimpan di `kantor_state.json` (penyimpanan internal) dan status
   aktivasi di SharedPreferences. Tanpa branding MAN STORE.

## Teknologi

- Kotlin + Jetpack Compose (Material 3)
- minSdk 24, targetSdk 34, compileSdk 34
- Package: `com.muse.kantorai`
- Gradle 8.5, Android Gradle Plugin 8.2.2, Kotlin 1.9.22
- Gson untuk serialisasi JSON lokal
- Tanpa dependensi jaringan

## Struktur proyek

```
kantor-ai-android/
├── app/
│   ├── build.gradle.kts
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── java/com/muse/kantorai/
│       │   ├── MainActivity.kt
│       │   ├── data/
│       │   │   ├── Models.kt            # Employee, Task, Message, Invite, Approval
│       │   │   ├── SeedData.kt          # 8 karyawan internal bawaan
│       │   │   ├── LocalStore.kt        # SharedPreferences + file JSON
│       │   │   └── KantorRepository.kt  # State, kampanye berantai, undangan
│       │   ├── engine/
│       │   │   └── DirectorEngine.kt    # Klasifikasi perintah + template draf lokal
│       │   ├── security/
│       │   │   └── SecurityChecks.kt    # 5 cek gerbang keamanan instalasi
│       │   └── ui/
│       │       ├── KantorViewModel.kt
│       │       ├── theme/               # Theme.kt, Type.kt
│       │       └── screens/             # Gate, Office, Chat, Employees, Invites
│       └── res/                         # strings, tema, ikon launcher
├── app/src/test/                        # Unit test DirectorEngine
└── .github/workflows/android.yml        # CI: build debug APK
```

## Build lokal (Android Studio)

1. Buka Android Studio → **Open** → pilih folder `kantor-ai-android`.
2. Tunggu Gradle sync selesai (butuh internet sekali untuk mengunduh
   dependensi).
3. Jalankan di emulator atau HP via **Run ▶**,
   atau bangun APK lewat **Build → Build App Bundle(s) / APK(s) →
   Build APK(s)**.

Build lewat terminal (butuh JDK 17 + Android SDK):

```bash
gradle assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
```

## Build lewat GitHub Actions (tanpa Android Studio)

1. Push proyek ini ke repo GitHub (branch `main`).
2. Buka tab **Actions** → jalankan workflow **Android CI**
   (berjalan otomatis setiap push ke `main`).
3. Setelah selesai, unduh artifact **`kantor-ai-debug-apk`** —
   di dalamnya ada `app-debug.apk`.
4. Di HP Android: buka file APK-nya dan izinkan
   **"Instal dari sumber tidak dikenal"** bila diminta, lalu instal.
   Aplikasi tidak butuh internet untuk berjalan.

## Keamanan

- Tidak ada secret, token, atau kunci apa pun di dalam repo ini.
- Tidak ada izin internet dan tidak ada panggilan jaringan.
- Kode undangan disimpan sebagai hash SHA-256, bukan kode aslinya.
- Tindakan sensitif selalu lewat persetujuan pemilik.
