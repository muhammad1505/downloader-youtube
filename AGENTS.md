# AGENTS.md — TubeFlow

Instruksi ini berlaku untuk semua agent yang bekerja di repo ini. Baca juga
`README.md`, `app/build.gradle.kts`, `.github/workflows/android.yml`, dan
`.github/workflows/release-apk.yml` sebelum mengubah kode.

## 1. Lingkungan kerja

- Repo: `/sdcard/code/downloader-youtube`, branch utama `main`.
- Android single-module `:app`, package `id.local.tubeflow`.
- JDK 17, compileSdk/targetSdk 37, minSdk 29. Native memakai NDK
  27.1.12297006 dan CMake 3.22.1.
- Versi aplikasi hanya di `app/build.gradle.kts` (`versionCode` dan
  `versionName`).
- Changelog aplikasi: `app/src/main/assets/changelog.json`, dibaca oleh
  `AppChangelog`. Entri terbaru berada di awal (versionCode menurun); setiap
  versi yang berjalan wajib punya entri sendiri.
- Workflow: `.github/workflows/android.yml` (test) dan
  `.github/workflows/release-apk.yml` (build signed dan publikasi).
- Alat utama: `git`, `gh`, `curl`, `python3`. File sementara gunakan
  `/tmp/opencode`.
- **Jangan menjalankan Gradle, build, atau test secara lokal** kecuali diminta
  eksplisit. Validasi hanya lewat GitHub Actions.
- Jangan menyentuh atau menghapus perubahan pengguna yang tidak terkait.
- Jangan commit `local.properties`, `*.jks`, `*.keystore`, `*.p12`,
  `keystore.properties`, `build/`, `.gradle/`, `app/build/`, `app/libs/*.aar`,
  atau file secret.
- Jangan pernah menampilkan isi secret di log atau jawaban.

Struktur utama: `app/src/main/java/id/local/tubeflow/core/` berisi engine, Room,
settings, dan WorkManager; `ui/` berisi layar dan komponen Compose. Resource di
`app/src/main/res/`, aset engine di `app/src/main/assets/`, snapshot Room di
`app/schemas/`, tes Kotlin di `app/src/test/`, serta tes Python dan utilitas
audit di `scripts/`. Dokumentasi validasi, perangkat, privasi, dan rilis ada di
`docs/`; sumber pihak ketiga yang dipin ada di `third_party/libwebp/`.

## 2. Alur kerja

1. Baca file terkait, `git status`, dan `git log -5`.
2. Buat perubahan sekecil mungkin. Ikuti arsitektur, nama, dan gaya yang sudah
   ada. Jangan refactor di luar kebutuhan.
3. Cek statis: `git diff --check`, cari `TODO`/placeholder, dan pastikan tidak
   ada file yang tidak sengaja ikut berubah.
4. Commit dengan pesan bahasa Indonesia yang ringkas dan imperatif. Commit
   rilis memakai format `Rilis <versi>: <ringkasan>`.
5. Push ke `main`, lalu tunggu **Android tests** hijau pada commit itu.
6. Jangan membuat tag sebelum test di commit yang sama hijau.
7. Jika perlu validasi build signed sebelum tag, jalankan
   `gh workflow run release-apk.yml --ref main`, tunggu job selesai, lalu
   periksa artifact sementara (retensi 1 hari). Dispatch manual tidak membuat
   GitHub Release.
8. Buat tag `v<versi>` dan push.
9. Tunggu **Release APK arm64** hijau. Unduh dan verifikasi artefak.
10. Minta pengguna menguji di perangkat. Jangan klaim "sudah dites" jika belum.

Jika CI gagal: baca log lengkap dengan `gh run view <run-id> --log-failed`,
perbaiki file terkait saja, push ulang, dan ulangi. Jangan menurunkan versi atau
menghapus test hanya agar hijau.

## 3. Versi dan changelog

- Satu rilis = satu versi. Naikkan patch satu langkah setiap rilis.
- `versionCode` selalu naik dan tidak pernah dipakai ulang.
- Jangan memakai suffix `-fix`, `-patch`, atau tanggal.
- Jangan lompat ke minor/major (misalnya `1.2.x`) tanpa persetujuan eksplisit.
- `versionName` harus sama persis dengan tag tanpa prefix `v` dan dengan
  `versionName` pada entri changelog teratas.
- Setiap rilis wajib punya entri baru di `app/src/main/assets/changelog.json`
  dengan `versionCode`, `versionName`, dan `highlights`. `AppChangelogTest`
  gagal jika versi berjalan tidak punya catatan sendiri.
- Sorotan memakai bahasa Indonesia, menjelaskan dampak ke pengguna, bukan
  detail internal. Setiap baris 20–220 karakter, tidak diakhiri spasi, dan
  minimal satu baris.
- Entri disimpan urut menurun (terbaru di atas). Jangan menulis ulang catatan
  rilis lama; hanya boleh merapikan urutan atau typo.
- Perbarui paragraf rilis teratas di `README.md` bagian **Status rilis** dengan
  format `Rilis **<tanggal> — <versi> (<code>)**: ...`, termasuk bukti CI,
  ukuran byte, dan hash APK.
- Ringkasan perubahan harus jujur: jangan mengklaim fitur yang belum diuji di
  perangkat.

## 4. CI/CD dan signing

- Action GitHub di workflow di-pin ke commit SHA penuh dengan komentar tag
  major; jangan kembali ke tag major.
- **Android tests** berjalan pada push branch dan pull request non-tag. Isinya
  unit test Kotlin, `lintRelease`, verifikasi aset engine, tes host Python, dan
  ringkasan tes. Workflow ini tidak membangun APK dan tidak menyimpan artifact.
  Juga `bash scripts/detekt.sh`: temuan baru menggagalkan CI; temuan lama ada di
  `config/detekt/baseline.xml` (jangan menambah entri baseline demi meloloskan CI).
- **Release APK arm64** berjalan pada tag `v*` atau dispatch manual. Isinya
  build APK rilis bertanda tangan, audit native/ZIP, zipalign 16 KB,
  verifikasi signature, lalu publikasi.
- Tag rilis tidak memicu **Android tests** secara langsung; **Release APK arm64**
  memanggilnya sebagai job `tests`, dan build hanya jalan bila job itu lulus.
  Tetap tunggu test di `main` hijau sebelum membuat tag.
- Rilis melampirkan `TubeFlow-<versi>-mapping.txt.gz` (mapping R8) untuk membaca
  stack trace. Pembersihan aset rilis lama tidak menghapus berkas ini.
- Audit wajib lolos: `python3 scripts/audit_native.py <APK>` dan
  `python3 scripts/audit_release_zip_fields.py <APK>`.
- Rahasia signing CI: `TUBEFLOW_KEYSTORE_BASE64`,
  `TUBEFLOW_KEYSTORE_PASSWORD`, `TUBEFLOW_KEY_ALIAS`, dan
  `TUBEFLOW_KEY_PASSWORD`. Jangan menonaktifkan pemeriksaan secret.
- Signing lokal memakai `TUBEFLOW_KEYSTORE_PATH`,
  `TUBEFLOW_KEYSTORE_PASSWORD`, `TUBEFLOW_KEY_ALIAS`, dan
  `TUBEFLOW_KEY_PASSWORD`. File env privat tidak boleh di-commit.
- Artefak rilis: `TubeFlow-<versi>-arm64-v8a-release.apk` dan
  `TubeFlow-<versi>-arm64-v8a-release.apk.sha256`. Hanya ARM64 yang
  dipublikasikan; AAB dan APK ABI lain tidak.
- Jangan publikasikan APK unsigned atau bertanda tangan debug.
- Verifikasi rilis dengan `sha256sum -c`, `apksigner verify --verbose
  --print-certs`, pastikan sertifikat bukan `CN=Android Debug`, dan catat
  ukuran byte APK.
- Workflow menyimpan aset 3 rilis terbaru dan menghapus seluruh artifact
  Actions pada rilis tag. Halaman rilis lama tetap ada. Jangan mengubah
  kebijakan prune tanpa diminta.
- Guard rilis berjalan sebelum build: `python3 scripts/verify_release_tag.py
  <tag>` mencocokkan tag dengan `versionName`, entri changelog teratas, urutan
  dan keunikan `versionCode`, panjang sorotan, serta paragraf rilis di
  `README.md`. Dispatch manual memakai `--version-only` tetapi tetap memeriksa
  versi, changelog, dan README. Jangan menonaktifkan guard ini.

## 5. Build release dan ukuran APK

- Release memakai R8: `isMinifyEnabled = true` dan
  `isShrinkResources = true`.
- Jangan mengembalikan aturan ProGuard yang terlalu luas. Keep rule yang ada di
  `app/proguard-rules.pro` wajib dipertahankan:
  - `com.yausername.**` untuk engine yt-dlp.
  - `com.fasterxml.jackson.**`.
  - Class yang mengimplementasikan `ZipExtraField` beserta constructor publik.
  - Constructor `PlayerViewModel(Application)` dan
    `KaraokeViewModel(Application)`.
  - `ai.onnxruntime.**` untuk JNI ONNX Runtime.
- Jika menambah kode yang diakses lewat reflection, tambahkan keep rule
  spesifik untuk class/constructor tersebut, bukan seluruh package.
- Jangan menambah bahasa/locale baru tanpa permintaan.
- CI membangun ulang payload FFmpeg slim dengan
  `bash scripts/build_slim_ffmpeg.sh`; AAR hasilnya tidak di-commit.
- Perbarui engine yt-dlp hanya lewat `scripts/update_bundled_engine.py` dengan
  versi eksplisit dan checksum terverifikasi. Jangan mengganti aset engine
  secara manual; pertahankan notices pihak ketiga.
- Baseline v1.1.85/code100: APK signed ARM64 **77.049.117 byte**, SHA-256
  `c8db2c0b183db249c1e419ef2e9ea12588f7d2311d5a16c200428dd9b5009520`.
  Jika ukuran melonjak, periksa `classes.dex`, `resources.arsc`, `assets/`,
  dan `lib/` sebelum menambah dependency baru.
- Jangan mengorbankan kompatibilitas data pengguna demi mengecilkan APK.

## 6. Kompatibilitas data

- Snapshot skema Room ada di `app/schemas/`. Perubahan entity/DAO wajib
  disertai migrasi dan unit test; jangan memakai destructive fallback.
- Data lama (unduhan, koleksi, riwayat, playlist, pengaturan, dan berkas JSON
  internal seperti resume video) harus tetap terbaca setelah update. Jika
  format berubah, tulis migrasi dan tes untuk data versi lama.
- File media pengguna tidak boleh dihapus atau dipindahkan tanpa aksi eksplisit
  dari pengguna.
- Baris katalog hanya boleh dihapus bila berkas terbukti `MISSING`
  (`FileNotFoundException`/`NoSuchFileException`/"Missing file"). `DENIED` dan
  `UNKNOWN` wajib dipertahankan.
- Jangan mengganti nama enum atau key JSON yang disimpan tanpa migrasi.

## 7. Gaya kode dan pengujian

- Ikuti official Kotlin style (`kotlin.code.style=official`) dengan indentasi
  empat spasi untuk kode baru. Gunakan PascalCase untuk class/composable,
  camelCase untuk fungsi/properti, dan snake_case untuk resource Android.
  Python memakai empat spasi dan snake_case.
- Cocokkan gaya kode sekitarnya; jangan melakukan reformat yang tidak terkait.
  Android Lint dikonfigurasi; tidak ada formatter standalone.
- Tes Kotlin memakai JUnit 4 dengan kelas `*Test.kt` dan nama metode yang
  deskriptif. Tes Python memakai `unittest` dengan berkas `test_*.py`.
- Tidak ada ambang coverage numerik. Tambahkan regresi untuk perubahan
  perilaku, terutama migrasi database, pembatalan, validasi pilihan, dan audit
  native.
- Tes host tidak membuktikan kompatibilitas runtime perangkat. Ikuti
  `docs/RELEASE.md` dan `docs/DEVICE_TEST_MATRIX.md` untuk validasi fisik.
- CI menjalankan `./gradlew testDebugUnitTest lintRelease --no-daemon` dan
  `python3 -m unittest discover -s scripts -p "test_*.py"`. Jangan menjalankan
  perintah itu secara lokal kecuali diminta eksplisit.

## 8. Gaya komunikasi

- Bahasa Indonesia, ringkas, langsung ke hasil.
- Laporkan: apa yang berubah, bukti CI (run ID/status), hash dan ukuran APK,
  serta hal yang perlu dites di perangkat.
- Jangan mengklaim sukses tanpa bukti CI. Jika belum bisa diverifikasi,
  katakan terus terang.
- Jika ada keputusan desain yang berisiko, jelaskan pilihan dan konsekuensinya
  sebelum menerapkannya.
- PR menjelaskan perubahan, menautkan issue terkait, menyebut check yang
  dijalankan, dan menyertakan screenshot untuk perubahan UI.

## 9. Checklist rilis

- [ ] Perubahan sesuai permintaan, tanpa regresi yang diketahui.
- [ ] `git diff --check` bersih.
- [ ] Tidak ada secret atau artefak build yang ikut ter-commit.
- [ ] `versionCode` dan `versionName` dinaikkan.
- [ ] Entri `changelog.json` untuk versi baru ada, urut menurun, dan sorotan
      20–220 karakter.
- [ ] Paragraf rilis teratas di `README.md` diperbarui.
- [ ] **Android tests** hijau di `main` pada commit yang sama.
- [ ] Build signed manual hijau (disarankan sebelum tag) bila perlu.
- [ ] Tag `v<versi>` dibuat dan **Release APK arm64** hijau.
- [ ] APK dan `.apk.sha256` tersedia; hash cocok; ukuran dilaporkan.
- [ ] Aset rilis lama dan artifact Actions sudah dipangkas oleh workflow.
- [ ] Pengguna diberi checklist tes perangkat.

## 10. Perintah referensi

```bash
# Cek perubahan
git status
git diff --check
python3 scripts/verify_release_tag.py --version-only

# Push dan tunggu test
git push origin main
gh run list --workflow=android.yml --branch=main --limit 3
gh run watch <run-id> --exit-status

# Validasi build signed sebelum tag (artifact sementara 1 hari)
gh workflow run release-apk.yml --ref main
gh run watch <run-id> --exit-status

# Rilis
git tag -a v<versi> -m "Rilis <versi>: <ringkasan>"
git push origin v<versi>

# Verifikasi rilis
gh release view v<versi> --json tagName,assets
sha256sum -c TubeFlow-<versi>-arm64-v8a-release.apk.sha256
```
