# Vita3K Android Phase 7 — Setup Wizard, Firmware & Package Installer

## Gambaran

Phase 7 menyatukan dashboard Android dengan jalur frontend Vita3K asli. Dashboard bukan pengganti emulator: tombol **MULAI VITA3K** membuka `Emulator` (SDLActivity), SDL memuat `libVita3K.so`, lalu `main.cpp` dan frontend asli menjalankan core Vita3K.

## Alur pertama kali dibuka

1. `MainActivity` memeriksa folder data privat aplikasi: `vita/os0` dan `vita/vs0`.
2. Jika keduanya belum terisi, dashboard menampilkan dialog **Firmware diperlukan** dan pilihan **PILIH FIRMWARE**.
3. Pengguna memilih firmware resmi `.PUP` lewat Android Document Picker.
4. File disalin ke `files/imports/firmware.pup` melalui file sementara. Penyalinan berlangsung pada thread terpisah agar UI tidak membeku; file lama dipertahankan sampai file baru selesai ditulis.
5. Dashboard menjalankan Activity SDL dengan `--firmware <path>`.
6. `main.cpp` memanggil `install_pup()` yang mengekstrak, memvalidasi partisi `os0` dan `vs0`, menyiapkannya di staging, lalu mengganti folder aktif. Jika penggantian gagal, folder firmware lama dicoba dipulihkan.
7. Native memanggil callback pada Activity SDL. Hasil disimpan ke SharedPreferences, SDL menutup Activity, lalu dashboard menampilkan hasil instalasi.
8. Setelah firmware terdeteksi, tombol **MULAI VITA3K** membuka menu home Vita3K.

## Instalasi game

- Tombol **INSTALL PACKAGE** menerima file `.PKG`.
- Untuk package yang membutuhkan lisensi zRIF, dashboard meminta kode zRIF lalu menjalankan `--pkg <path> --zrif <zrif>` melalui installer native `install_pkg()`.
- File lisensi `.BIN` / `.RIF` bukan pengganti file game `.PKG`. Alur lisensi terpisah tetap tersedia dari Package Installer pada UI native Vita3K.
- Setelah package sukses, kembali ke dashboard dan tekan **MULAI VITA3K** untuk membuka daftar game yang terpasang.

Gunakan firmware dan package yang diperoleh secara sah. File `.PUP`, `.PKG`, dan kode lisensi tidak disertakan dalam proyek.

## Dashboard dan pengaturan

- Latar belakang biru mengikuti gambar referensi yang diberikan.
- Tombol menu tiga titik berada di kanan atas.
- Panel pengaturan berkelompok: **Audio**, **Grafik**, **Kontrol**, dan **Sistem**.
- Panel menyesuaikan lebar ketika perangkat portrait atau landscape.
- Orientasi layar: sensor/otomatis, portrait, atau landscape.
- Pengaturan yang didukung ditulis ke `config.yml` sebelum SDL dimulai. Nilai lain yang tidak diubah tetap dipertahankan. Backend CPU yang ditampilkan hanya Dynarmic karena konfigurasi Android ini membangun dengan `USE_UNICORN=FALSE`; pilihan Unicorn yang tidak tersedia disembunyikan.
- Dashboard membaca kembali konfigurasi native agar nilai yang tampil tidak sekadar nilai default UI.

## Dependensi Android — status nyata pada ZIP ini

Source ZIP tidak membawa isi Git submodule. Audit lokal mendapati **27 submodule source yang dibutuhkan** untuk konfigurasi frontend Android, serta dua static library SDL ARM64 yang wajib ada:

- `external/sdl/android/lib/arm64-v8a/libSDL2.a`
- `external/sdl/android/lib/arm64-v8a/libcpufeatures.a`

Dengan demikian terdapat **29 item dependency** yang belum ada/ belum dapat diverifikasi di workspace pembuatan ZIP ini. Enam submodule lain ditandai opsional atau tidak dipakai pada profil Android ini. `nativefiledialog-extended` tetap diambil karena pemeriksaan submodule CMake pada frontend lengkap mewajibkannya, walaupun jalur pemilih file Android menggunakan Document Picker Java. Daftar commit dan URL yang dipatok berada di `PHASE5_SUBMODULE_LOCK.tsv`; skrip pengambil dependency tidak mengambil branch bergerak, tetapi meminta commit tersebut secara spesifik.

Daftar lengkap nama 27 submodule, dua pustaka SDL, enam submodule yang dilewati, dan toolchain eksternal dicatat di [`PHASE7_MISSING_DEPENDENCIES.txt`](./PHASE7_MISSING_DEPENDENCIES.txt).

Skrip `tools/prepare-phase5-android-deps.sh` / `tools/fetch-android-dependencies.py` akan mengambil dependency pada komputer yang memiliki koneksi GitHub. Jika pengambilan gagal, build dihentikan; skrip tidak membuat file library kosong atau placeholder.

### Toolchain dan paket vcpkg

| Komponen | Versi / kebutuhan |
|---|---|
| Android ABI | `arm64-v8a` |
| Android min SDK | 24 |
| Android compile SDK | 34 |
| Android NDK | `26.3.11579264` |
| CMake | `3.22.1` atau lebih baru |
| Gradle wrapper | `8.6` |
| Android Gradle Plugin | `8.4.1` |
| Java | JDK 17 |
| vcpkg triplet | `arm64-android` |
| vcpkg packages | `boost-filesystem`, `boost-system`, `openssl`, `curl` |

Vulkan dinyatakan sebagai fitur opsional pada manifest Android supaya pilihan renderer OpenGL tetap dapat digunakan pada perangkat tanpa fitur Vulkan yang terdaftar. Dashboard memeriksa deklarasi fitur Vulkan Android dan otomatis memakai OpenGL jika dukungan Vulkan 1.0 tidak dilaporkan perangkat. NDK, SDK, CMake, JDK, vcpkg, dan paket vcpkg adalah toolchain eksternal; tidak dibundel ke ZIP. Gradle dan Maven juga perlu mengunduh distribusi/plugin/dependency pada build pertama.

## Build di komputer Linux

Pasang Android Studio/Android SDK terlebih dahulu, termasuk Android SDK Platform 34, Android NDK `26.3.11579264`, dan CMake `3.22.1`. Pasang JDK 17, Git, Python 3, dan CMake.

Pasang vcpkg:

```bash
git clone https://github.com/microsoft/vcpkg.git "$HOME/vcpkg"
"$HOME/vcpkg/bootstrap-vcpkg.sh" -disableMetrics
export VCPKG_ROOT="$HOME/vcpkg"
```

Atur lokasi SDK/NDK, sesuaikan dengan lokasi Android SDK pada komputer:

```bash
export ANDROID_SDK_ROOT="$HOME/Android/Sdk"
export ANDROID_NDK_HOME="$ANDROID_SDK_ROOT/ndk/26.3.11579264"
export VCPKG_ROOT="$HOME/vcpkg"
```

Lalu dari direktori root proyek:

```bash
./tools/build-phase7-android.sh
```

Skrip akan memeriksa revision source, mengambil submodule pada commit yang dipatok, menyiapkan paket vcpkg ARM64, menjalankan pemeriksaan source/dependency, lalu memanggil `:android:assembleDebug`.

## Batas verifikasi

Pada saat ZIP Phase 7 dibuat, akses jaringan ke GitHub dan `services.gradle.org` dari lingkungan kerja tidak tersedia. Karena itu dependency yang hilang belum dapat diunduh, Gradle 8.6 tidak dapat dipasang, dan APK belum berhasil dibangun. Source audit tidak sama dengan compile test. Setelah dependency lengkap, tetap lakukan build NDK/Gradle dan uji di perangkat Android nyata untuk memverifikasi boot menu, instalasi firmware, pemasangan PKG, audio, renderer, serta pemuatan game.
