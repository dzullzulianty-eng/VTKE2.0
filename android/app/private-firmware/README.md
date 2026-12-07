# Private automatic firmware setup

This build option enables a first-launch firmware bootstrap for a personal Android
installation. The APK does **not** contain proprietary PUP binaries and this public
repository does not store them.

Build with:

    cd android
    bash ./gradlew :app:assembleRelease -PprivateFirmwareBundle=true

On first launch, the Android foreground service downloads the three PS Vita PUP
packages from the official PlayStation update endpoints used by the Vita3K setup
flow. It verifies exact file sizes, pinned SHA-256 digests, the SCEUF header, and
PUP record-table bounds before passing each package to Vita3K's existing native
installer. It then verifies pd0, vs0, and sa0 through the native firmware-state
mask. A progress notification and in-app progress UI are shown during download
and installation.

The packages are downloaded one at a time into the app-private persistent
`files/private-firmware` directory. Verified PUP files are retained after install
attempts and reused on later retries when their exact size and SHA-256 still match.
They are not deleted automatically. On later launches, installed components are
detected using Vita3K's native state mask; no PUP picker or setup wizard is shown.

The download endpoints use HTTP because the legacy Sony update CDN does not
present a hostname-valid TLS certificate for these hostnames. To protect integrity,
the APK allows cleartext only for the two exact Sony CDN hosts and requires pinned
SHA-256 hashes for each PUP before native installation. If Sony changes the files,
the integrity check fails safely rather than installing unverified bytes.

This is a personal-use firmware bootstrap. Do not package, mirror, or upload Sony
firmware binaries to the public repository or public release assets.
