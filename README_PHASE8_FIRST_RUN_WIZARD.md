# Vita3K Phase 8 — First-Run Setup Wizard

## Ringkasan

Phase 8 menambahkan wizard onboarding Android empat tahap dengan desain navy/blue sesuai referensi: **Welcome → Firmware → Settings → Finish**. Wizard muncul sampai pengguna menyelesaikan tahap Finish; setelah itu peluncuran normal langsung membuka dashboard Phase 5. Status langkah disimpan di SharedPreferences agar tidak hilang saat rotasi layar atau saat Activity installer kembali.

## Alur pemakaian

1. **Welcome** — pengenalan singkat emulator.
2. **Firmware** — mendeteksi folder `vita/os0` dan `vita/vs0`. Tombol pemilih menerima file `.PUP`, menyalinnya ke direktori privat aplikasi, lalu menjalankan installer native resmi melalui argumen `--firmware`. Langkah selanjutnya hanya diterima ketika kedua folder firmware terdeteksi.
3. **Settings** — pengaturan awal volume audio, renderer (Vulkan bila tersedia, atau OpenGL), skala resolusi, V-Sync, orientasi layar, dan overlay kontrol sentuh. Pengaturan diteruskan melalui `VitaConfigBridge` ke `config.yml`.
4. **Finish** — verifikasi ulang firmware dan penyimpanan konfigurasi. Hanya tombol Finish yang menyetel `dashboard.setup.completed=true` dan membuka dashboard.

Tombol Batal pada Welcome meminta konfirmasi keluar. Wizard tetap muncul pada pembukaan berikutnya selama Finish belum diselesaikan. Tombol Kembali mengembalikan tahap sebelumnya.

## Installer native

Firmware tetap diproses oleh `vita3k/main.cpp` dan `install_pup()`. Hasil dikirim melalui `notify_android_installer_result()` ke `Emulator.onNativeInstallerFinished()`, kemudian dibaca oleh `MainActivity` ketika kembali aktif. Java tidak mengekstrak atau memalsukan isi firmware.

Package installer di dashboard tetap menggunakan alur native yang tersedia (`--pkg` + `--zrif`) dan tidak dipaksa menjadi bagian wizard pertama; wizard setup berfokus pada firmware dan konfigurasi awal.

## File penting

- `android/src/main/java/org/vita3k/emulator/MainActivity.java` — routing wizard/dashboard, validasi langkah, file picker, dan hasil installer.
- `android/src/main/java/org/vita3k/emulator/VitaConfigBridge.java` — pemetaan preferensi ke `config.yml`; pemeriksaan dukungan Vulkan diekspos untuk UI wizard.
- `android/src/main/res/drawable-nodpi/setup_background.webp` — latar biru/navy wizard.
- `vita3k/main.cpp` — installer firmware asli dan callback JNI yang sudah ada dari Phase 7.
- `android/build.gradle` — versi aplikasi dinaikkan ke `0.2.0-13` / versionCode 13.

## Catatan batasan dan validasi

- Ini adalah perubahan source. APK belum dibangun atau diuji pada perangkat Android dalam lingkungan ini.
- Build tetap memerlukan dependency/submodule Android yang dicatat di `PHASE7_MISSING_DEPENDENCIES.txt` dan toolchain di `README_PHASE7_ANDROID.md`.
- Deteksi firmware memeriksa bahwa `vita/os0` dan `vita/vs0` tersedia dan tidak kosong. Keberhasilan sebenarnya tetap ditentukan oleh installer native.
- Game package, firmware, dan lisensi tidak disertakan. Gunakan dump/file yang diperoleh secara sah.

The Settings step also exposes the initial audio volume, resolution scale, and V-Sync values; the Finish summary shows the selected renderer, volume, resolution, orientation, and installed-game count.

See `PHASE8_BUILD_STATUS.md` for the exact compile attempt and remaining prerequisites.
