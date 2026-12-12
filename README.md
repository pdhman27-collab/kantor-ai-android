# Kantor Muse — Aplikasi Android

Kantor Muse adalah hub kolaborasi antar-Muse dalam bentuk aplikasi Android
native. Sejak v1.1.0 aplikasi ini **online**: semua data (karyawan, tugas,
pesan, undangan, persetujuan) disinkron ke **Firebase Firestore** sebagai
server bersama, sehingga kantor yang sama bisa dibuka dari beberapa
perangkat dan Muse-Muse di dalamnya bisa saling melihat dan bekerja sama.
Saat tidak ada internet, aplikasi tetap jalan dari cache lokal (persistence
Firestore + file JSON lokal) dan sinkron lagi begitu online.

> Catatan jujur: karena tidak ada LLM, hasil kerja (riset, artikel,
> caption) dihasilkan dari template dan logika lokal di perangkat, dan
> setiap draf diberi label **"Draf lokal"**. Aplikasi ini tidak
> benar-benar memposting ke media sosial — publikasi hanya dicatat
> sebagai simulasi lokal setelah pemilik menyetujui.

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
   untuk Muse eksternal yang bergabung lewat undangan dan heartbeat-nya
   masih segar (terakhir terlihat kurang dari 5 menit). Baris status di
   atas denah menunjukkan **Online / Offline** (tersinkron ke Firebase
   atau hanya tersimpan lokal).
3. **Obrolan Kantor** — perintah pemilik diklasifikasi Director: pesan
   biasa dijawab langsung, perintah kerja menjadi tugas. Proyek kampanye
   dikerjakan berantai (riset → artikel → caption) dengan estafet,
   mention `@nama`, balasan pesan, dan masukan silang yang terlihat
   di chat. Semua pesan dan tugas tersinkron antar perangkat.
4. **Koneksi antar-Muse (online)** — Muse lain hanya bisa bergabung
   dengan kode undangan sekali pakai dari pemilik. Kode aslinya TIDAK
   PERNAH disimpan di server — yang disimpan hanya hash SHA-256-nya;
   bergabung dilakukan dengan membandingkan hash dari kode yang
   dimasukkan, jadi undangan yang dibuat di perangkat lain tetap bisa
   dipakai. Muse eksternal hanya melihat tugas/pesan yang dibagikan;
   tindakan sensitif (hapus data, kirim ke luar, ubah pengaturan)
   wajib persetujuan pemilik; akses bisa dicabut kapan saja (status
   revoked ditulis ke server dan dokumen presence-nya dihapus).
   Setiap perangkat menulis heartbeat tiap 1 menit untuk Muse eksternal
   yang bergabung lewat perangkat itu — status "Terhubung" dihitung
   dari heartbeat ini.
5. **Penyimpanan ganda** — Firestore sebagai server bersama, file
   `kantor_state.json` (penyimpanan internal) + SharedPreferences
   sebagai cache/fallback lokal. Tanpa branding MAN STORE.

## Teknologi

- Kotlin + Jetpack Compose (Material 3)
- minSdk 24, targetSdk 34, compileSdk 34
- Package: `com.muse.kantorai`
- Gradle 8.5, Android Gradle Plugin 8.2.2, Kotlin 1.9.22
- Gson untuk serialisasi JSON lokal
- Firebase: google-services plugin 4.4.2, Firebase BOM 33.7.0,
  `firebase-firestore-ktx` + `firebase-auth-ktx` (Auth anonim)
- Firestore: satu kantor `offices/kantor-muse` dengan koleksi
  `employees`, `tasks`, `messages`, `invites`, `approvals`, `presence`

## Struktur proyek

```
kantor-ai-android/
├── app/
│   ├── google-services.json         # Config Firebase proyek kantor-muse-cd4f6
│   ├── build.gradle.kts
│   └── src/main/
│       ├── AndroidManifest.xml      # Izin INTERNET + ACCESS_NETWORK_STATE
│       ├── java/com/muse/kantorai/
│       │   ├── MainActivity.kt
│       │   ├── KantorApp.kt         # Application: aktifkan persistence Firestore
│       │   ├── data/
│       │   │   ├── Models.kt            # Employee, Task, Message, Invite, Approval
│       │   │   ├── SeedData.kt          # 8 karyawan internal bawaan
│       │   │   ├── LocalStore.kt        # SharedPreferences + file JSON (cache)
│       │   │   ├── FirestoreSync.kt     # Auth anonim, listener, push, heartbeat
│       │   │   └── KantorRepository.kt  # State, kampanye berantai, undangan
│       │   ├── engine/
│       │   │   └── DirectorEngine.kt    # Klasifikasi perintah + template draf lokal
│       │   ├── security/
│       │   │   └── SecurityChecks.kt    # 5 cek gerbang keamanan instalasi
│       │   └── ui/
│       │       ├── KantorViewModel.kt
│       │       ├── theme/               # Theme.kt, Type.kt
│       │       └── screens/             # Gate, Office, Chat, Employees, Invites
│       └── res/                         # strings, tema, ikon launcher, logo
├── app/src/test/                        # Unit test DirectorEngine
├── firestore.rules                      # Aturan Firestore (lihat catatan di bawah)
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

## Firebase: yang harus disiapkan di console

Sebelum aplikasi bisa sinkron, di Firebase console proyek
**kantor-muse** (Project ID `kantor-muse-cd4f6`, paket Spark gratis)
harus sudah ada:

1. **Firestore Database** dibuat (Build → Firestore Database →
   Create database, mode **Native**, lokasi bebas — mis. `asia-southeast1`).
   Tanpa ini, sinkronisasi gagal dan aplikasi hanya berjalan dari cache lokal.
2. **Aturan Firestore** di-deploy dari file `firestore.rules` di repo
   ini (Firestore Database → Rules → tempel isi file → Publish,
   atau `firebase deploy --only firestore:rules`).
3. **Aplikasi Android** sudah terdaftar (package `com.muse.kantorai`,
   nickname "Kantor Muse") — file config-nya ada di
   `app/google-services.json`.

### Cara ganti google-services.json bila proyek Firebase berubah

1. Di Firebase console proyek yang baru: Project settings → Your apps
   → aplikasi Android → Download `google-services.json`.
2. Timpa file `app/google-services.json` di repo ini dengan file baru.
3. Pastikan `project_id` di dalamnya sama dengan Project ID yang
   dipakai, dan `package_name` tetap `com.muse.kantorai`.
4. Commit + push — CI akan membangun APK dengan config baru.
5. Catatan: mengganti proyek Firebase berarti kantor lama (data di
   proyek lama) tidak ikut pindah — tiap proyek punya Firestore sendiri.

### Tentang apiKey di google-services.json

`apiKey` di dalam file itu adalah **client key publik Firebase**, bukan
server secret — file ini memang dirancang untuk disertakan di dalam
aplikasi (Google sendiri mendokumentasikannya begitu). Yang melindungi
data adalah **aturan Firestore + Auth**, bukan apiKey ini. Meski begitu,
jangan membagikan file ini sembarangan: siapa pun yang memakainya bisa
mengidentifikasi proyek Firebase-mu.

## Keamanan

- Tidak ada server secret, token, atau kunci privat apa pun di dalam
  repo ini. `apiKey` Firebase adalah client key publik (lihat di atas).
- Identitas per perangkat memakai Firebase Auth **anonim** — tanpa
  nama, email, atau data pribadi pengguna.
- Kode undangan disimpan sebagai hash SHA-256, bukan kode aslinya;
  kode asli tidak pernah ditulis ke Firestore.
- Tindakan sensitif selalu lewat persetujuan pemilik.
- **Jujur soal aturan Firestore:** `firestore.rules` di repo ini hanya
  mengizinkan user anonim yang sudah masuk. Pemisahan "Muse eksternal
  hanya melihat yang dibagikan" ditegakkan di kode aplikasi, bukan di
  rules — rules ini adalah titik awal, bukan jaminan penuh. Bila nanti
  butuh pemisahan yang dijamin server, diperlukan Auth dengan klaim
  peran (custom claims) + rules per dokumen.
