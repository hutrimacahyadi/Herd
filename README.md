# Herd

680 egzersiz 3D, model pria dan wanita. Semua data ada di dalam APK, jadi berjalan offline.
Butuh Android 12 ke atas dan OpenGL ES 3.

## Build APK di GitHub

1. Push isi folder ini ke repository (branch `main`), termasuk folder `.github`.
2. Buka tab **Actions** > **Build APK**. Workflow berjalan otomatis, atau klik **Run workflow**.
3. Setelah selesai, unduh artifact **apk**, ekstrak, lalu pasang `app-release.apk`.

APK ditandatangani dengan debug key yang dibuat ulang di setiap build. Untuk memasang versi baru,
hapus dulu versi lama. Sebelum dirilis, gunakan keystore sendiri.

## Build lokal (opsional)

```bash
./gradlew :app:assembleRelease
```

## Struktur

```
app/      aplikasi Android
player/   pemutar 3D (OpenGL ES)
data/     egzersiz, model, dan peralatan
motions/  generator gerakan (Python), tidak ikut ke APK
docs/     format data
```

## Lisensi

[MIT](LICENSE). Proyek asli: TalktoFit 3D Exercises oleh Cihat. Nama dan logo TalktoFit tidak termasuk dalam lisensi.

Mesin gym (`data/equipment/gym-*`) berasal dari [gym3d](https://github.com/devteamdrew/gym3d) (MIT).
[Teks lisensinya](data/equipment/gym3d-LICENSE.txt) harus ikut disertakan jika aplikasi dibagikan.
