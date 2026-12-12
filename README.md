# Kantor Muse — Aplikasi Android

Kantor Muse adalah hub kolaborasi antar-Muse dalam bentuk aplikasi Android
native. Sejak v1.1.0 aplikasi ini **online**: semua data (karyawan, tugas,
pesan, undangan, persetujuan) disinkron ke **Firebase Firestore** sebagai
server bersama, sehingga kantor yang sama bisa dibuka dari beberapa
perangkat dan Muse-Muse di dalamnya bisa saling melihat dan bekerja sama.
Saat tidak ada internet, aplikasi tetap jalan dari cache lokal (persistence
Firestore + file JSON lokal) dan sinkron lagi begitu online.

Versi saat ini: **1.1.5** — Perbaikan privasi: install baru wajib
menyiapkan kantor sendiri ("Siapkan Kantormu" setelah gerbang lolos —
nama pemilik → kantor "kantor-muse-<slug>"), jadi tidak ada lagi yang
nyasar ke kantor Mat; install yang sudah aktivasi tidak diganggu.
Denah Kantor hidup: ruangan melayang dan
bisa dipindah (tekan-lama lalu seret, urutan tersimpan lokal + Firestore),
karakter 3D (gambar avatar Pixar-like) yang bergerak — bekerja saat ada
tugas, tidur saat offline, berkumpul saat mengobrol, aktivitas bebas saat
idle, dan menyapa saat di-tap — semua dalam SATU adegan menyatu dengan
bayangan lembut. Tema CERAH (putih hangat/krem + emas) di semua layar,
tetap mewah. Sebelumnya v1.1.3 menambah berbagi file lewat server file
VPS milik pengguna (gratis, tanpa Google Cloud): lampiran di chat, voice
note, dan layar File. Obrolan sukarela antar-Muse, notifikasi, penjadwalan
tugas, laporan harian otomatis, multi-akun Muse + multi-akun Creator,
dan wizard tambah agen tetap ada.

> Catatan jujur: karena tidak ada LLM, hasil kerja (riset, artikel,
> caption) dihasilkan dari template dan logika lokal di perangkat, dan
> setiap draf diberi label **"Draf lokal"**. Aplikasi ini tidak
> benar-benar memposting ke media sosial — publikasi hanya dicatat
> sebagai simulasi lokal setelah pemilik menyetujui.

> Berbagi file (v1.1.3): file disimpan di **server file VPS milik
> pengguna** (https://kantor.manstore.dpdns.org), BUKAN di Firebase
> Storage — Storage butuh upgrade Blaze (berbayar, pakai kartu) dan
> pemilik melarang apa pun yang bisa menagih. Batas: **maks 25 MB per
> file, total kuota 2 GB, dan file OTOMATIS TERHAPUS setelah 24 jam**
> (kebijakan server di VPS). Token auth server dibaca dari
> `BuildConfig.KANTOR_FILE_TOKEN` (CI menulis GitHub secret ke
> `local.properties`, tidak pernah masuk repo); build tanpa token
> membuat fitur file nonaktif dengan rapi.

## Fitur

1. **Gerbang Pemeriksaan Keamanan Instalasi** — saat pertama dibuka,
   aplikasi menjalankan 5 cek lokal: sumber resmi, integritas data,
   izin & akses, keutuhan karyawan internal, dan data mencurigakan.
   Kantor hanya aktif setelah semua lulus dan pemilik menekan
   **Aktifkan Kantor**. Kalau ada yang gagal, kantor terkunci.
2. **Denah Kantor isometrik beranimasi (satu adegan utuh, v1.1.4)** —
   peta kantor 3D dilihat dari atas (seperti demo AI Office): lantai
   berubin, 8 ruangan/stasiun berupa balok isometrik dengan meja +
   karakter 3D (gambar avatar Pixar-like berbingkai emas, latar
   transparan) + nama + jabatan + dot status. Latar, lantai, ruangan,
   dan animasi menyatu sebagai satu adegan: pencahayaan yang sama
   (dari atas), bayangan lembut di lantai di bawah balok dan karakter,
   tanpa garis keras di antara lapisan. Ruangan bisa di-tap (karakter
   melompat menyapa lalu Obrolan terbuka) dan **dipindah: tekan-lama
   lalu seret ruangan ke posisi ruangan lain untuk menukar tempatnya**
   — urutan baru disimpan lokal dan disinkron ke Firestore sebagai
   `roomOrder` di dokumen kantor, jadi tetap begitu setelah aplikasi
   ditutup dan sama di semua perangkat. Selama drag, ruangan yang
   diseret terangkat/tembus pandang sedikit dan slot tujuan menyala
   emas berdenyut. Animasi ringan (satu infinite transition): ruangan
   melayang naik-turun pelan dengan fase berbeda, karakter bergerak
   terus (kerja = mengetik cepat + laptop + titik berkedip; idle =
   napas pelan + aktivitas bebas ☕🚶💬🧘📱 yang berganti tiap ~2 menit;
   offline = tidur merunduk + "Zzz" melayang; online lagi = bangun
   dengan animasi singkat), 3 figur karakter berjalan pelan di lorong
   (gambar avatar, bolak-balik dengan jeda), dan saat ada yang berbicara
   di Obrolan, pembicara + yang di-@mention (atau yang terakhir aktif)
   berkumpul di tengah seperti mengobrol lalu kembali pelan ke ruangan
   masing-masing (kembali setelah 60 detik tanpa pesan baru). Bintang
   emas berkilau dan ruangan bertugas aktif berdenyut di garis tepinya.
   Di atas peta ada kartu ringkasan mewah (angka emas besar: siap,
   terhubung, tugas selesai) dan status **Online / Offline**.
   Label koneksi karyawan internal adalah **"Siap (internal)"** — bukan
   "Terhubung", karena mereka bukan koneksi live. "Terhubung" hanya
   untuk Muse eksternal yang bergabung lewat undangan dan heartbeat-nya
   masih segar (terakhir terlihat kurang dari 5 menit).
3. **Obrolan Kantor** — perintah pemilik diklasifikasi Director: pesan
   biasa dijawab langsung, perintah kerja menjadi tugas. Proyek kampanye
   dikerjakan berantai (riset → artikel → caption) dengan estafet,
   mention `@nama`, balasan pesan, dan masukan silang yang terlihat
   di chat. Semua pesan dan tugas tersinkron antar perangkat.
   **Obrolan sukarela antar-Muse** (toggle di Pengaturan Kantor,
   default Aktif): bila Aktif, rantai balasan antar-Muse jalan otomatis
   tanpa persetujuan per pesan. Bila Mati, rantai berhenti di tiap
   langkah dan menunggu pemilik mengetik "lanjut" (atau mengaktifkan
   lagi toggle-nya). Tindakan sensitif dan publikasi TETAP wajib
   persetujuan pemilik apa pun posisi toggle ini.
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
5. **Notifikasi** — tugas selesai dan balasan baru di chat memunculkan
   notifikasi sistem (channel "Kantor Muse", izin POST_NOTIFICATIONS
   diminta sekali dengan sopan saat kantor dibuka). Satu notifikasi
   per peristiwa, hanya saat aplikasi di latar belakang, dan tidak
   untuk aktivitas perangkat sendiri. Tap notifikasi membuka layar
   yang relevan (Denah / Obrolan / Laporan).
6. **Penjadwalan & pengingat tugas** — tugas bisa diberi jadwal
   (tanggal + jam) dari form "Tambah Tugas" di Denah Kantor. Pengingat
   berbunyi pada waktunya lewat WorkManager (tetap jalan saat aplikasi
   tutup). Tugas yang lewat jadwal tapi belum selesai ditandai
   **"Terlambat"**. Semua jalan dari data lokal (offline OK).
7. **Laporan harian otomatis** — setiap hari jam 08:00 aplikasi
   menyusun ringkasan (tugas selesai hari itu, tugas berjalan, siapa
   mengerjakan apa, pesan penting) dari data lokal, menampilkannya di
   layar **Laporan** (tab navigasi), menyimpannya (30 laporan terakhir
   bisa dibaca lagi), dan mengirim satu notifikasi ringkasan. Ada juga
   tombol "Buat Laporan Hari Ini" untuk membuat manual.
8. **Multi-akun Muse** — pemilik bisa punya lebih dari satu akun Muse
   (nama, peran, warna pembeda), berpindah antar akun dari Pengaturan
   Kantor, menambah dan menghapus akun (tidak boleh menghapus akun
   terakhir atau akun aktif). Akun aktif adalah identitas saat membuat
   tugas/pesan dan tampil sebagai karyawan "Muse" dengan namanya
   sendiri di Denah Kantor dan daftar karyawan. Daftar akun disinkron
   ke Firestore (koleksi `accounts`).
9. **Multi-akun Creator** — pemilik bisa punya beberapa akun Creator,
   tiap Creator punya kantornya sendiri (Creator default memakai
   kantor `kantor-muse` yang lama; Creator lain memakai
   `kantor-muse-<id>`). Berpindah Creator menutup kantor lama dan
   membuka kantor Creator baru (file lokal + Firestore sendiri).
   Daftar Creator tersimpan lokal per perangkat; ID Creator adalah
   slug dari nama, jadi Creator dengan nama sama di perangkat lain
   membuka kantor yang sama.
10. **Wizard tambah agen** — tambah agen AI baru lewat panduan
    4 langkah (Nama → Peran → Skill → Ringkasan). Agen baru jadi
    karyawan kantor dan disinkron ke Firestore. Agen kustom bisa
    dihapus dari detail karyawan.
11. **Pantau agen** — detail tiap karyawan menampilkan profil, peran,
    daftar skill (bisa diedit), status online, kuota harian
    ("7/10 tugas hari ini", batas default 10, bisa diubah pemilik
    dengan tombol +/−), dan info sistem (versi aplikasi, status
    koneksi kantor, terakhir aktif).
12. **Berbagi file (v1.1.3)** — tombol lampir di Obrolan (gambar,
    video, audio, file umum; maks 25 MB per file) dan voice note
    (rekam di aplikasi, izin RECORD_AUDIO diminta saat tombol mic
    ditekan). File diupload ke **server file VPS milik pengguna**
    (https://kantor.manstore.dpdns.org) dan muncul sebagai pesan
    berlampiran di chat (gambar = thumbnail, audio/voice note =
    tombol putar, lainnya = kartu file dengan Buka/Unduh). Layar
    **File** (tab navigasi) menampilkan semua file kantor dari
    server, dengan pengirim, ukuran, tanggal, dan tombol
    Unduh/Buka/Hapus. Di Firestore hanya metadata lampiran yang
    tersimpan bersama pesan. **File otomatis terhapus setelah 24 jam**
    (kebijakan server) — batas ini ditulis jelas di chat dan layar File.
13. **Penyimpanan ganda** — Firestore sebagai server bersama, file
    `kantor_state.json` (penyimpanan internal) + SharedPreferences
    sebagai cache/fallback lokal. Tanpa branding MAN STORE.

## Teknologi

- Kotlin + Jetpack Compose (Material 3)
- minSdk 24, targetSdk 34, compileSdk 34
- Package: `com.muse.kantorai`
- Gradle 8.5, Android Gradle Plugin 8.2.2, Kotlin 1.9.22
- Gson untuk serialisasi JSON lokal
- Firebase: google-services plugin 4.4.2, Firebase BOM 33.7.0,
  `firebase-firestore-ktx` + `firebase-auth-ktx` (Auth anonim).
  **Tidak ada Firebase Storage** — berbagi file memakai server file
  VPS milik pengguna (lihat bawah), bukan Storage (butuh Blaze berbayar).
- Server file kantor (v1.1.3): layanan Python di VPS pengguna,
  https://kantor.manstore.dpdns.org (Cloudflare Tunnel), auth token
  dari `BuildConfig.KANTOR_FILE_TOKEN` — CI menulis GitHub secret
  `KANTOR_FILE_TOKEN` ke `local.properties` sebelum build
  (`.github/workflows/android.yml`); token tidak pernah masuk repo.
- WorkManager (`work-runtime-ktx:2.9.0`) untuk pengingat tugas dan
  laporan harian otomatis
- Firestore: satu kantor per Creator (`offices/kantor-muse` untuk
  Creator default, `offices/kantor-muse-<id>` untuk Creator lain)
  dengan koleksi `employees`, `tasks`, `messages`, `invites`,
  `approvals`, `accounts`, `presence`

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
│       │   ├── KantorApp.kt         # Application: persistence Firestore,
│       │   │                        # channel notifikasi, laporan harian 08:00
│       │   ├── data/
│       │   │   ├── Models.kt            # Employee, Task, Message, Invite,
│       │   │   │                        # Approval, MuseAccount, CreatorAccount
│       │   │   ├── SeedData.kt          # 8 karyawan internal bawaan
│       │   │   ├── LocalStore.kt        # SharedPreferences + file JSON (cache,
│       │   │   │                        # satu file per Creator)
│       │   │   ├── CreatorStore.kt      # Daftar akun Creator (lokal)
│       │   │   ├── DailyReportBuilder.kt# Penyusun laporan harian
│       │   │   ├── FirestoreSync.kt     # Auth anonim, listener, push, heartbeat
│       │   │   └── KantorRepository.kt  # State, kampanye, undangan, akun,
│       │   │                            # Creator, notifikasi, laporan
│       │   ├── engine/
│       │   │   └── DirectorEngine.kt    # Klasifikasi perintah + template draf lokal
│       │   ├── notifications/
│       │   │   └── NotificationHelper.kt# Channel + kirim notifikasi
│       │   ├── work/
│       │   │   ├── TaskReminderWorker.kt# Pengingat jadwal tugas
│       │   │   └── DailyReportWorker.kt # Laporan harian jam 08:00
│       │   ├── security/
│       │   │   └── SecurityChecks.kt    # 5 cek gerbang keamanan instalasi
│       │   └── ui/
│       │       ├── KantorViewModel.kt
│       │       ├── theme/               # Theme.kt, Type.kt, Brand.kt (emas)
│       │       └── screens/             # Gate, Office, OfficeMap, Chat,
│       │                                # Employees, Invites, Report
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
