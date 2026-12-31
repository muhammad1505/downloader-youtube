<h1 align="center">
  <img src="docs/brand/tubeflow-logo.svg" alt="TubeFlow" width="640">
</h1>

<p align="center">
  Pengunduh, pemutar, dan pengelola audio/video multi-platform untuk Android.<br>
  Diproses langsung di ponsel, tanpa server aplikasi dan tanpa akun TubeFlow.
</p>

<p align="center">
  <a href="https://github.com/muhammad1505/downloader-youtube/actions/workflows/android.yml"><img alt="Android tests" src="https://github.com/muhammad1505/downloader-youtube/actions/workflows/android.yml/badge.svg?branch=main"></a>
  <a href="https://github.com/muhammad1505/downloader-youtube/releases/latest"><img alt="Rilis terbaru" src="https://img.shields.io/github/v/release/muhammad1505/downloader-youtube?label=rilis&color=0B7A42"></a>
  <img alt="Android 10 atau lebih baru" src="https://img.shields.io/badge/Android-10%2B-0B7A42">
  <a href="LICENSE"><img alt="Lisensi GPL-3.0" src="https://img.shields.io/badge/lisensi-GPL--3.0-0B7A42"></a>
</p>

<p align="center">
  <a href="#unduh-dan-pasang">Unduh</a> ·
  <a href="#fitur">Fitur</a> ·
  <a href="#privasi-dan-batasan">Privasi</a> ·
  <a href="#build-dari-source">Build</a> ·
  <a href="#dokumentasi">Dokumentasi</a>
</p>

## Unduh dan pasang

1. Ambil `TubeFlow-<versi>-arm64-v8a-release.apk` beserta berkas `.sha256`-nya dari [Releases](https://github.com/muhammad1505/downloader-youtube/releases/latest).
2. Cocokkan checksum: `sha256sum -c TubeFlow-<versi>-arm64-v8a-release.apk.sha256`
3. Pasang di ponsel ARM64 dengan Android 10 (API 29) atau lebih baru. Soal peringatan Play Protect, baca [catatannya](docs/PLAY_PROTECT.md).

Aplikasi memeriksa rilis baru paling sering dua kali sehari dan memverifikasi SHA-256 sebelum menyerahkan APK ke pemasang Android. Tidak ada pemasangan senyap.

## Fitur

### Unduh

- **Format:** video Auto, MP4, MKV, WebM, MOV, AVI hingga 4320p; audio Auto, MP3, M4A, AAC, Opus, OGG Vorbis, FLAC, WAV.
- **Preset cepat:** 4K, 1080p, 720p, MP3 320/128, M4A, FLAC, plus pilihan lanjutan resolusi, format, dan bitrate.
- **Playlist dan Mix:** pilih semua atau per item, dengan pencarian judul. Mix hanya memuat antrean awal.
- **Pelengkap:** subtitle/CC (soft-sub) untuk video; sampul tersemat dan lirik tersinkron `.lrc` untuk audio; penamaan dan tag otomatis.
- **Antrean:** tersimpan permanen, bisa dijeda, dilanjutkan dari file parsial, dibatalkan, dan dicoba lagi; 1–4 unduhan bersamaan; opsi hanya WiFi atau hanya saat mengisi daya.
- **Anti-duplikat:** memeriksa ID video beserta seluruh opsi keluaran.

Bitrate tinggi dan format lossless tidak menaikkan kualitas sumber. Pilihan resolusi adalah batas maksimum.

### Cari dan streaming

- Cari di YouTube, YouTube Music, SoundCloud, Bilibili, Dailymotion, dan NicoNico.
- Ketuk hasil untuk memutar tanpa menyimpan file; menu ⋮ untuk unduh video, unduh audio, atau pilih format.
- Playlist dan Mix diputar berurutan, atau diunduh semua setelah konfirmasi jumlah.
- Pilihan resolusi dan subtitle bila sumber menyediakan, serta autoplay rekomendasi berikutnya.

### Pemutar

- **Video:** Media3 ExoPlayer dengan gestur seek dan volume, pengaturan kecerahan, kecepatan 0,25–2×, empat mode rasio, pilihan track audio/subtitle, Picture-in-Picture, lanjut tonton, dan dekoder software cadangan.
- **Audio:** mini player, lirik dengan editor dan koreksi waktu, equalizer (otomatis per genre), antrean, acak/ulangi, timer tidur, kontrol notifikasi, dan auto-play headset.
- File lokal bisa dibuka lewat menu **Buka dengan** Android.

### Koleksi dan alat

- Katalog musik/video dengan filter folder, artis, dan album; Favorit, playlist pribadi, serta ringkasan penyimpanan dan aktivitas.
- Cari dan sunting lirik, ganti nama massal, isi tag, dan karaoke di perangkat (model sekitar 67 MB diunduh terpisah).
- Klip Status: potong bagian video, lalu bagikan.
- Cadangan JSON untuk pengaturan, Favorit, playlist, metadata, dan pilihan lirik (file media tidak ikut).
- Log aplikasi dengan penyamaran URL/token, serta pembaruan mesin yt-dlp yang diverifikasi dan bisa dikembalikan.
- Tema terang, gelap, Material You (Android 12+), Cyberpunk, dan Transformers.

### Sumber yang dikenali

YouTube, YouTube Music, TikTok, Instagram, Facebook, X, Threads, Vimeo, Dailymotion, NicoNico, Twitch, Reddit, Pinterest, SoundCloud, Bandcamp, Bilibili, Bstation/Bilibili TV, Likee, dan Snapchat. Keberhasilan bergantung pada extractor dan pembatasan tiap platform.

- **Spotify:** hanya membaca metadata publik lagu, album, dan playlist (maksimal 100 lagu). Audio diambil dari video YouTube yang dicocokkan, bukan dari Spotify.
- **Bstation:** pemilih episode per season; episode Premium memerlukan login dan langganan aktif.

## Privasi dan batasan

- Tidak ada server TubeFlow, analitik, atau pengiriman laporan crash otomatis.
- Permintaan berjalan langsung dari ponsel ke penyedia konten. LRCLIB menerima judul, artis, dan durasi untuk mencari lirik; GitHub dipakai untuk cek pembaruan dan unduhan model karaoke.
- Login YouTube dan Bstation opsional, sesinya disimpan terenkripsi dengan Android Keystore. Login YouTube berisiko membuat akun diblokir, jadi pakai akun cadangan.
- Konten DRM tidak didukung. Siaran langsung belum bisa diunduh.
- Cakupan uji perangkat masih terbatas; lihat [matriks perangkat](docs/DEVICE_TEST_MATRIX.md).

Rincian ada di [kebijakan privasi](docs/PRIVACY.md). Unduh hanya konten milik sendiri atau yang diizinkan. TubeFlow tidak berafiliasi dengan YouTube, Spotify, atau platform lain.

## Build dari source

Kebutuhan: JDK 17, Android SDK 37 (Command-line Tools 23.0+), Build Tools 36.0.0, NDK 27.1.12297006, dan CMake 3.22.1.

```sh
sdkmanager "platforms;android-37.0" "build-tools;36.0.0" "ndk;27.1.12297006" "cmake;3.22.1"
bash scripts/build_slim_ffmpeg.sh    # AAR FFmpeg tidak disimpan di Git
./gradlew testDebugUnitTest lintDebug assembleDebug
```

Jika Google Maven tidak terjangkau, tambahkan `-PuseGoogleMirror=true`.

Untuk **release bertanda tangan**, sediakan `TUBEFLOW_KEYSTORE_PATH`, `TUBEFLOW_KEYSTORE_PASSWORD`, `TUBEFLOW_KEY_ALIAS`, dan `TUBEFLOW_KEY_PASSWORD`, lalu jalankan `bash scripts/build_release.sh`. Jangan simpan keystore atau password di Git. Lihat [panduan signing](docs/PRODUCTION_SIGNING.md).

## Pengembangan

Kotlin · Jetpack Compose (Material 3) · Room · WorkManager · Media3 · NewPipeExtractor · yt-dlp · FFmpeg · ONNX Runtime

```text
app/src/main/java/id/local/tubeflow/
├── core/    mesin, database, pengaturan, worker, pemutar
└── ui/      layar dan komponen Compose
app/src/test/    unit test Kotlin
scripts/         tes host Python, build, dan audit
docs/            laporan, privasi, dan rilis
```

- **Android tests** (CI): unit test, `lintRelease`, verifikasi engine, tes host Python, dan detekt.
- **Release APK arm64** (tag `v*`): build bertanda tangan, audit native/ZIP, zipalign 16 KB, dan verifikasi signature.
- Aturan kerja ada di [AGENTS.md](AGENTS.md), sistem tampilan di [DESIGN.md](DESIGN.md), dan skill Codex di [tubeflow-dev](.agents/skills/tubeflow-dev/SKILL.md).
- Untuk identitas lagu, pakai `DownloadJob.withMetadata`/`songIdentity` dan `MetadataTags`; uploader tidak otomatis menjadi artis.

## Dokumentasi

| Dokumen | Isi |
|---|---|
| [Changelog](app/src/main/assets/changelog.json) | Catatan perubahan per versi |
| [Riwayat rilis](docs/RELEASE_HISTORY.md) | Bukti rilis, validasi, dan laporan fitur lama |
| [Temuan bug](docs/BUG_FINDINGS.md) | Daftar bug dan status perbaikan |
| [Roadmap](docs/DEVELOPMENT_ROADMAP.md) | Rencana fitur dan optimasi |
| [Matriks perangkat](docs/DEVICE_TEST_MATRIX.md) | Hasil dan celah uji di perangkat |
| [Dependensi](docs/DEPENDENCIES.md) | Pustaka yang dipakai |

## Status rilis

Rilis **30 Desember 2026 — 1.1.117 (132)**: playlist dan Mix di layar Cari diputar berurutan di pemutar TubeFlow, dan barisnya mendapat menu ⋮ (putar semua, unduh semua video/audio dengan konfirmasi jumlah, pilih video dan format). Tautan tiap video disiapkan saat gilirannya; Mix hanya memuat antrean awal dari YouTube. **Android tests** hijau untuk commit kode `b3e3438`. Build APK rilis dan uji di perangkat belum dijalankan saat commit rilis ini dibuat.

Rilis sebelumnya ada di [riwayat rilis](docs/RELEASE_HISTORY.md).

## Lisensi

TubeFlow dilisensikan di bawah [GNU GPL versi 3](LICENSE). Komponen pihak ketiga tercantum di [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md). Siapa pun yang menerima APK berhak atas source code versi yang sama.
