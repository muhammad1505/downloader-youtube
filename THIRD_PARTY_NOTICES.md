# Komponen pihak ketiga

Daftar dependensi langsung. Dependensi transitif belum diinventarisasi.

| Komponen | Lisensi | Sumber |
|---|---|---|
| youtubedl-android (beserta runtime Python dan QuickJS) | GPL-3.0; Python: PSF; QuickJS: MIT | https://github.com/yausername/youtubedl-android |
| NewPipeExtractor | GPL-3.0-or-later | https://github.com/TeamNewPipe/NewPipeExtractor |
| nextlib-media3ext | GPL-3.0 | https://github.com/anilbeesetti/nextlib |
| FFmpeg (build ramping, `--enable-gpl`) | GPL-2.0-or-later | https://ffmpeg.org, `scripts/build_slim_ffmpeg.sh` |
| x264 | GPL-2.0-or-later | https://code.videolan.org/videolan/x264 |
| LAME | LGPL-2.0-or-later | https://lame.sourceforge.io |
| Opus, Ogg, Vorbis | BSD-3-Clause | https://xiph.org |
| yt-dlp (zipimport) | Unlicense; memuat kode ISC dan MIT | https://github.com/yt-dlp/yt-dlp |
| ONNX Runtime | MIT | https://github.com/microsoft/onnxruntime |
| AndroidX, Jetpack Compose, Media3, Room, WorkManager | Apache-2.0 | https://developer.android.com/jetpack |
| Coil | Apache-2.0 | https://github.com/coil-kt/coil |
| desugar_jdk_libs | GPL-2.0 dengan Classpath Exception | https://github.com/google/desugar_jdk_libs |

Teks lisensi dan catatan yang ikut dibundel di APK ada di `app/src/main/assets/notices/`,
termasuk untuk model UVR dan ekstraktor Threads.

Source FFmpeg dan pustaka codec diunduh dengan versi dan SHA-256 terpaku oleh
`scripts/build_slim_ffmpeg.sh`.
