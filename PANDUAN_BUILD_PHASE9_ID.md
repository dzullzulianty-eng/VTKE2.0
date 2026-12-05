# Panduan Build Vita3K Phase 9 (Bahasa Indonesia)

## Yang sudah diperbaiki

- Aturan CMake tidak lagi meminta `external/nativefiledialog-extended` pada Android. Komponen itu hanya dipakai frontend desktop; Android menggunakan pemilih dokumen bawaan.
- Jumlah dependency yang benar untuk profil Android ini adalah **26 submodule source + 2 arsip SDL ARM64**. Sebelumnya satu submodule desktop ikut dihitung sebagai wajib.
- Pengambil dependency dan pemeriksa build sekarang memakai daftar 7 submodule opsional yang sama.
- Checkout dependency diperiksa terhadap commit dan URL origin yang terkunci, serta perubahan lokal yang tidak bersih akan ditolak.
- Dua file SDL harus berupa arsip static Unix `ar` yang valid; file kosong atau placeholder tidak akan diterima.
- Gradle Wrapper 8.6 ditambah retry dan pemeriksaan SHA-256 resmi.
- Disediakan skrip diagnosis, instalasi paket Android SDK, serta workflow GitHub Actions untuk build pada runner Linux online.

## Cara yang disarankan dari HP Android: Termux + GitHub Actions

Build Vita3K ini melibatkan C++ native, Android NDK, CMake, vcpkg, dan banyak dependency. Termux dapat dipakai untuk mengunggah source, tetapi saya tidak menyarankan menjalankan seluruh proses compile langsung di HP. Gunakan GitHub Actions untuk proses build pada mesin Linux online.

### 1. Siapkan Termux

```bash
pkg update -y
pkg install -y git python unzip
termux-setup-storage
```

### 2. Ekstrak ZIP Phase 9

Pastikan ZIP sudah berada di folder Download Android, lalu jalankan:

```bash
mkdir -p "$HOME/Vita3KPhase9"
unzip /sdcard/Download/Vita3K-Core-Phase9-Dependency-Repair.zip -d "$HOME/Vita3KPhase9"
cd "$HOME/Vita3KPhase9/Vita3K-Core-Phase5"
```

Periksa bahwa file berikut ada:

```bash
ls -la .github/workflows/android-debug.yml
ls tools/prepare-phase5-android-deps.sh
ls PHASE5_SUBMODULE_LOCK.tsv
```

### 3. Upload source ke repository GitHub

Buat repository kosong di GitHub. Ganti `USERNAME` dan `NAMA-REPO` dengan milikmu:

```bash
git init -b main
git add .
git commit -m "Prepare Vita3K Android Phase 9"
git remote add origin https://github.com/USERNAME/NAMA-REPO.git
git push -u origin main
```

Kalau Git meminta autentikasi, gunakan metode login GitHub yang aman atau Personal Access Token dengan izin repository. Jangan kirim token atau password ke chat.

### 4. Jalankan build di GitHub

1. Buka repository GitHub tersebut.
2. Buka tab **Actions**.
3. Pilih workflow **Vita3K Android ARM64 Debug APK**.
4. Tekan **Run workflow**.
5. Buka proses yang berjalan dan periksa log setiap langkah.
6. Bila status berhasil, buka bagian **Artifacts**.
7. Unduh artifact bernama `Vita3K-Android-ARM64-Debug`.

Artifact itu berisi APK hasil build. Install pada perangkat ARM64, lalu uji wizard, instalasi firmware, instalasi PKG, dan boot game.

## Cara build lokal di Linux/PC

Gunakan cara ini bila tersedia komputer Linux yang memiliki internet. Dari root proyek:

```bash
export ANDROID_SDK_ROOT="$HOME/Android/Sdk"
export ANDROID_NDK_HOME="$ANDROID_SDK_ROOT/ndk/26.3.11579264"
export VCPKG_ROOT="$HOME/vcpkg"
```

Jika vcpkg belum ada:

```bash
git clone https://github.com/microsoft/vcpkg.git "$VCPKG_ROOT"
"$VCPKG_ROOT/bootstrap-vcpkg.sh" -disableMetrics
```

Kemudian:

```bash
./tools/install-android-sdk-packages.sh
./tools/prepare-phase5-android-deps.sh
./tools/diagnose-phase9-build.sh
./tools/build-phase7-android.sh
```

`install-android-sdk-packages.sh` memerlukan Android SDK Command-line Tools di `cmdline-tools/latest/bin/sdkmanager`. Paket yang dipasang: Platform 34, Build Tools 34.0.0, NDK 26.3.11579264, dan CMake 3.22.1. Paket yang sama juga dapat dipilih melalui Android Studio → Tools → SDK Manager.

## Tentang Gradle 8.6

Jangan mengganti Gradle 8.6 dengan versi terbaru secara acak. Proyek menggunakan Android Gradle Plugin 8.4.1 yang mensyaratkan Gradle 8.6. Wrapper otomatis mengunduh distribusi yang dipatok di `gradle-wrapper.properties`, lalu memverifikasi checksum-nya. Pada pemakaian pertama, koneksi ke `services.gradle.org` tetap diperlukan kecuali distribusinya sudah ada di cache Gradle.

## Hasil yang harus terlihat sebelum build

Perintah berikut:

```bash
python3 tools/check-phase6-android-execution.py --require-submodules
```

harus menampilkan:

- `Source integration: 33/33 checks passed`
- `26 required` dependency submodule terpenuhi
- kedua arsip SDL ARM64 valid
- `Result: source and dependency preflight passed`

Setelah itu barulah jalankan build Gradle. Lulus preflight belum membuktikan APK berhasil di-link atau game berhasil boot; keduanya tetap harus diuji.

## Batasan yang masih ada pada paket ini

Mesin penyusunan ZIP ini tidak dapat me-resolve `github.com`, `services.gradle.org`, atau `dl.google.com`. Karena itu 26 dependency source, dua arsip SDL, distribusi Gradle, Android SDK/NDK, dan paket vcpkg **belum diunduh ke ZIP ini**. Tidak ada file palsu yang disisipkan. Build APK dan pengujian perangkat belum dilakukan. Jalankan langkah Termux + GitHub Actions atau build lokal Linux di atas untuk mengunduh dan membangun secara nyata.
