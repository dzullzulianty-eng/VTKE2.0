package org.vita3k.emulator

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.vita3k.emulator.data.InstallRepository
import org.vita3k.emulator.ui.viewmodel.DeleteSourceOption
import org.vita3k.emulator.ui.viewmodel.InstallResult
import org.vita3k.emulator.ui.viewmodel.InstallResultStatus
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.nio.ByteBuffer
import java.nio.ByteOrder

class InstallForegroundService : Service() {
    private data class BundledFirmwareAsset(
        val downloadUrl: String,
        val fileName: String,
        val label: String,
        val componentMask: Int,
        val expectedSize: Long,
        val expectedSha256: String,
        val allowedHost: String
    )

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var wakeLock: PowerManager.WakeLock? = null
    private var activeOperationId: Long = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val operationId = intent?.getLongExtra(InstallServiceController.EXTRA_OPERATION_ID, 0L) ?: 0L
        val operationTypeName = intent?.getStringExtra(InstallServiceController.EXTRA_OPERATION_TYPE)
        val operationType = operationTypeName?.let(InstallOperationType::valueOf)
        if (operationId == 0L || operationType == null) {
            stopSelfResult(startId)
            return START_NOT_STICKY
        }

        if (activeOperationId != 0L && activeOperationId != operationId) {
            stopSelfResult(startId)
            return START_NOT_STICKY
        }

        activeOperationId = operationId
        ensureNotificationChannel()
        startForeground(
            NOTIFICATION_ID,
            buildNotification(
                InstallServiceController.state.value.statusMessage.ifBlank {
                    getString(R.string.install_progress_title)
                }
            )
        )
        acquireWakeLock()
        NativeLib.prepareFrontend()

        serviceScope.launch {
            val result = runOperation(operationId, operationType, intent)
            InstallServiceController.finish(operationId, result)
            updateNotification(result.message)
            releaseWakeLock()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelfResult(startId)
            activeOperationId = 0L
        }

        return START_NOT_STICKY
    }

    override fun onDestroy() {
        releaseWakeLock()
        serviceScope.cancel()
        super.onDestroy()
    }

    private suspend fun runOperation(
        operationId: Long,
        operationType: InstallOperationType,
        intent: Intent
    ): InstallResult = try {
        when (operationType) {
            InstallOperationType.BUNDLED_FIRMWARE -> installBundledFirmware(operationId)
            InstallOperationType.FIRMWARE -> installFirmware(
                operationId = operationId,
                path = intent.getStringExtra(InstallServiceController.EXTRA_PATH).orEmpty()
            )
            InstallOperationType.PKG -> installPkg(
                operationId = operationId,
                path = intent.getStringExtra(InstallServiceController.EXTRA_PATH).orEmpty(),
                zrif = intent.getStringExtra(InstallServiceController.EXTRA_ZRIF).orEmpty(),
                licensePath = intent.getStringExtra(InstallServiceController.EXTRA_LICENSE_PATH)
            )
            InstallOperationType.ARCHIVE -> installArchive(
                operationId = operationId,
                path = intent.getStringExtra(InstallServiceController.EXTRA_PATH).orEmpty()
            )
            InstallOperationType.ARCHIVE_FOLDER -> installArchiveFolder(
                operationId = operationId,
                paths = intent.getStringArrayListExtra(InstallServiceController.EXTRA_PATHS).orEmpty()
            )
            InstallOperationType.LICENSE_FILE -> installLicense(
                path = intent.getStringExtra(InstallServiceController.EXTRA_PATH).orEmpty()
            )
            InstallOperationType.LICENSE_ZRIF -> installLicenseFromZrif(
                zrif = intent.getStringExtra(InstallServiceController.EXTRA_ZRIF).orEmpty()
            )
        }
    } catch (e: Exception) {
        InstallResult(
            status = InstallResultStatus.ERROR,
            message = getString(R.string.install_error_generic, e.message ?: "")
        )
    }

    /**
     * Installs missing firmware components from verified APK assets when this is a
     * private embedded-firmware build, otherwise uses the legacy official downloader.
     * The native Vita3K state mask is authoritative; preferences are never used as
     * proof of installation.
     */
    private suspend fun installBundledFirmware(operationId: Long): InstallResult {
        if (!BuildConfig.PRIVATE_FIRMWARE_BUNDLE_ENABLED) {
            return InstallResult(
                status = InstallResultStatus.ERROR,
                message = getString(R.string.private_firmware_bundle_not_enabled)
            )
        }
        if (!NativeLib.isInitialized()) {
            return InstallResult(
                status = InstallResultStatus.ERROR,
                message = getString(R.string.private_firmware_core_not_initialized)
            )
        }

        // Main firmware and font are required. The pre-installed data package is
        // optional according to FirmwareInstallState and must not block first launch.
        val packages = listOf(
            BundledFirmwareAsset(
                "http://dsa01.psv.update.playstation.net/update/psv/image/2022_0209/rel_f2c7b12fe85496ec88a0391b514d6e3b/PSVUPDAT.PUP",
                "PSVUPDAT.PUP",
                getString(R.string.private_firmware_name_main),
                1 shl 1,
                133_834_240L,
                "6ef6dc8da6db026f28647713e473486d770087a605c52a8d751bfca7478386cf",
                "dsa01.psv.update.playstation.net"
            ),
            BundledFirmwareAsset(
                "http://dus01.psp2.update.playstation.net/update/psp2/image/2019_0924/sd_8b5f60b56c3da8365b973dba570c53a5/PSP2UPDAT.PUP?dest=us",
                "PSP2UPDAT_FONT.PUP",
                getString(R.string.private_firmware_name_font),
                1 shl 2,
                56_768_512L,
                "f372d306a7f2711125bea29aa75cbcb1eb19724e9648478fba07b8d655b37344",
                "dus01.psp2.update.playstation.net"
            ),
            BundledFirmwareAsset(
                "http://dus01.psp2.update.playstation.net/update/psp2/image/2022_0209/pre_efd1ef6c1cc2fe92e72e9e783e421237/PSP2UPDAT.PUP?dest=us",
                "PSP2UPDAT_PREINST.PUP",
                getString(R.string.private_firmware_name_preinstall),
                1 shl 0,
                128_798_720L,
                "339d1439eb329cfbd1a936f0a1563458e0555ef52975486b2844e24b6049e33e",
                "dus01.psp2.update.playstation.net"
            )
        )
        val requiredMask = (1 shl 1) or (1 shl 2)
        val total = packages.size

        return try {
            var installedMask = NativeLib.getFirmwareInstallStateMask()

            for ((index, asset) in packages.withIndex()) {
                val stageBase = index * 100f / total
                val stageSpan = 100f / total

                if (installedMask and asset.componentMask != 0) {
                    onProgress(
                        operationId,
                        ((index + 1) * 100) / total,
                        getString(R.string.private_firmware_already_present, asset.label)
                    )
                    continue
                }

                val optionalPackage = asset.componentMask == (1 shl 0)
                try {
                    val firmwarePup = if (BuildConfig.PRIVATE_FIRMWARE_ASSETS_EMBEDDED) {
                        copyEmbeddedFirmwarePackage(
                            operationId = operationId,
                            asset = asset,
                            stageBase = stageBase,
                            stageSpan = stageSpan
                        )
                    } else {
                        downloadOfficialFirmwarePackage(
                            operationId = operationId,
                            asset = asset,
                            stageBase = stageBase,
                            stageSpan = stageSpan
                        )
                    }

                    // Re-check the finished file immediately before the native installer.
                    // A failed or changed download must never be handed to Vita3K.
                    if (!isVerifiedFirmwareFile(firmwarePup, asset)) {
                        throw IOException(
                            "The firmware file changed or failed integrity verification before installation."
                        )
                    }

                    // Keep verified PUPs in app-private persistent storage. Reuse them
                    // on retry; never delete firmware packages automatically.
                    InstallRepository.installFirmware(firmwarePup.absolutePath) { percent, _ ->
                        val fraction = 0.12f + percent.coerceIn(0, 100) / 100f * 0.88f
                        val overall = (stageBase + fraction * stageSpan).toInt()
                        onProgress(
                            operationId,
                            overall,
                            getString(R.string.private_firmware_installing, asset.label)
                        )
                    }

                    installedMask = NativeLib.getFirmwareInstallStateMask()
                    if (installedMask and asset.componentMask == 0) {
                        if (optionalPackage) {
                            android.util.Log.w(TAG, "Optional pre-installed firmware package was not verified.")
                            continue
                        }
                        return InstallResult(
                            status = InstallResultStatus.ERROR,
                            message = getString(R.string.private_firmware_verify_failed, asset.label)
                        )
                    }
                } catch (error: Exception) {
                    if (!optionalPackage) {
                        throw error
                    }
                    android.util.Log.w(
                        TAG,
                        "Optional pre-installed firmware package failed; continuing with required components.",
                        error
                    )
                }
            }

            val finalMask = NativeLib.getFirmwareInstallStateMask()
            if ((finalMask and requiredMask) != requiredMask) {
                val missing = packages
                    .filter {
                        (it.componentMask and requiredMask) != 0 &&
                            (finalMask and it.componentMask) == 0
                    }
                    .joinToString { it.label }
                InstallResult(
                    status = InstallResultStatus.ERROR,
                    message = getString(R.string.private_firmware_verify_all_failed, missing)
                )
            } else {
                val allPackagesInstalled = finalMask and (1 shl 0) != 0
                InstallResult(
                    status = InstallResultStatus.SUCCESS,
                    message = getString(
                        if (allPackagesInstalled) R.string.private_firmware_all_complete
                        else R.string.private_firmware_required_complete
                    )
                )
            }
        } catch (error: Exception) {
            InstallResult(
                status = InstallResultStatus.ERROR,
                message = getString(
                    R.string.private_firmware_install_failed,
                    getString(R.string.private_firmware_name_bundle),
                    error.message ?: error.javaClass.simpleName
                )
            )
        }
    }

    /**
     * Copies a PUP embedded by the private/local Gradle build into app-private storage.
     * The APK asset is read-only; the persistent copy is retained for retries and is
     * never overwritten or deleted automatically.
     */
    private fun copyEmbeddedFirmwarePackage(
        operationId: Long,
        asset: BundledFirmwareAsset,
        stageBase: Float,
        stageSpan: Float
    ): File {
        val directory = File(filesDir, "private-firmware")
        if (!directory.exists() && !directory.mkdirs()) {
            throw IOException("Could not create the persistent firmware directory.")
        }

        val primaryPup = File(directory, asset.fileName)
        val alternatePup = File(
            directory,
            asset.fileName.removeSuffix(".PUP") + "_VERIFIED.PUP"
        )
        val embeddedPup = File(
            directory,
            asset.fileName.removeSuffix(".PUP") + "_FROM_APK.PUP"
        )
        val cachedPup = when {
            isVerifiedFirmwareFile(primaryPup, asset) -> primaryPup
            isVerifiedFirmwareFile(alternatePup, asset) -> alternatePup
            isVerifiedFirmwareFile(embeddedPup, asset) -> embeddedPup
            else -> null
        }
        if (cachedPup != null) {
            onProgress(
                operationId,
                (stageBase + 0.12f * stageSpan).toInt(),
                getString(R.string.private_firmware_download_cached, asset.label)
            )
            return cachedPup
        }

        // Preserve both existing destinations, even if invalid. Never replace a user's PUP.
        val destination = when {
            !primaryPup.exists() -> primaryPup
            !alternatePup.exists() -> alternatePup
            !embeddedPup.exists() -> embeddedPup
            else -> throw IOException(
                "Existing PUP files were preserved, but no safe destination remains for the APK copy."
            )
        }
        val temporary = File(directory, destination.name + ".embedded.partial")
        if (temporary.exists() && !temporary.delete()) {
            throw IOException("Could not clear an incomplete embedded-PUP copy.")
        }

        val assetPath = "private-firmware/${asset.fileName}"
        val digest = MessageDigest.getInstance("SHA-256")
        try {
            assets.open(assetPath).use { input ->
                FileOutputStream(temporary).use { output ->
                    val buffer = ByteArray(COPY_BUFFER_SIZE)
                    var copied = 0L
                    var previousPercent = -1
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        copied += count
                        if (copied > asset.expectedSize) {
                            throw IOException("Embedded ${asset.fileName} exceeds its expected size.")
                        }
                        digest.update(buffer, 0, count)
                        output.write(buffer, 0, count)

                        val percent = (copied * 100L / asset.expectedSize).toInt().coerceIn(0, 100)
                        if (percent != previousPercent) {
                            previousPercent = percent
                            onProgress(
                                operationId,
                                (stageBase + percent / 100f * 0.12f * stageSpan).toInt(),
                                getString(R.string.private_firmware_copying, asset.label)
                            )
                        }
                    }
                    output.fd.sync()
                    if (copied != asset.expectedSize) {
                        throw IOException("Embedded ${asset.fileName} has an incomplete size.")
                    }
                }
            }

            val actualHash = digest.digest().joinToString("") {
                "%02x".format(it.toInt() and 0xff)
            }
            if (!actualHash.equals(asset.expectedSha256, ignoreCase = true)) {
                throw IOException("Embedded ${asset.fileName} failed its SHA-256 integrity check.")
            }
            validatePupStructure(temporary, asset.fileName)
            if (!temporary.renameTo(destination)) {
                throw IOException("Could not finalize the embedded PUP copy.")
            }
            return destination
        } catch (error: Exception) {
            temporary.delete()
            throw error
        }
    }

    /**
     * Downloads an original firmware package from its official PlayStation update
     * endpoint. Exact size and SHA-256 pins are checked before the native PUP parser
     * is allowed to consume the file. This path is used only when the APK was built
     * without private embedded firmware assets.
     */
    private fun downloadOfficialFirmwarePackage(
        operationId: Long,
        asset: BundledFirmwareAsset,
        stageBase: Float,
        stageSpan: Float
    ): File {
        val sourceUrl = URL(asset.downloadUrl)
        if (sourceUrl.protocol !in setOf("http", "https") ||
            sourceUrl.host != asset.allowedHost
        ) {
            throw IOException("Firmware source host is not on the approved PlayStation allowlist.")
        }

        val directory = File(filesDir, "private-firmware")
        if (!directory.exists() && !directory.mkdirs()) {
            throw IOException("Could not create the persistent firmware directory.")
        }

        val primaryPup = File(directory, asset.fileName)
        val alternatePup = File(
            directory,
            asset.fileName.removeSuffix(".PUP") + "_VERIFIED.PUP"
        )
        val cachedPup = when {
            isVerifiedFirmwareFile(primaryPup, asset) -> primaryPup
            isVerifiedFirmwareFile(alternatePup, asset) -> alternatePup
            else -> null
        }
        if (cachedPup != null) {
            onProgress(
                operationId,
                (stageBase + 0.12f * stageSpan).toInt(),
                getString(R.string.private_firmware_download_cached, asset.label)
            )
            return cachedPup
        }

        // Only this downloader creates the .partial and .checkpoint files. A
        // checkpoint is trusted only after its checksum, asset identity and byte
        // offset have all been verified. Existing final PUPs are never overwritten.
        val destination = when {
            !primaryPup.exists() -> primaryPup
            !alternatePup.exists() -> alternatePup
            else -> throw IOException("Existing firmware PUP files are preserved, but neither copy passed verification.")
        }
        val temporary = File(directory, destination.name + ".partial")
        val checkpoint = File(directory, destination.name + ".checkpoint")
        val checkpointTemp = File(directory, destination.name + ".checkpoint.tmp")

        // Recover a complete temporary file left after a process stop. It is not
        // made installable until its full pinned hash and PUP structure both pass.
        if (temporary.isFile && temporary.length() == asset.expectedSize) {
            val completePartialIsValid = runCatching {
                val hashMatches = calculateSha256(temporary)
                    .equals(asset.expectedSha256, ignoreCase = true)
                if (hashMatches) validatePupStructure(temporary, asset.fileName)
                hashMatches
            }.getOrDefault(false)
            if (completePartialIsValid) {
                if (!temporary.renameTo(destination)) {
                    throw IOException("Could not finalize the completed firmware download.")
                }
                checkpoint.delete()
                checkpointTemp.delete()
                return destination
            }
            if (!temporary.delete()) {
                throw IOException("The completed partial download failed verification and could not be reset.")
            }
            checkpoint.delete()
        }

        // Remove abandoned metadata writes. If a crash happened before the
        // checkpoint rename, the older checkpoint remains authoritative.
        checkpointTemp.delete()

        // Reuse a checkpointed partial when its metadata is valid. A legacy or
        // damaged checkpoint can still be migrated as an untrusted byte prefix:
        // fsync it, record its current length, resume, and require the full pinned
        // SHA-256 before the resulting file can ever become installable.
        var resumeOffset = if (temporary.isFile && temporary.length() > 0L) {
            readFirmwareDownloadCheckpoint(checkpoint, temporary, asset) ?: run {
                val legacyLength = temporary.length()
                RandomAccessFile(temporary, "rw").use { partial ->
                    partial.fd.sync()
                }
                writeFirmwareDownloadCheckpoint(
                    checkpoint,
                    checkpointTemp,
                    temporary,
                    asset,
                    legacyLength
                )
                legacyLength
            }
        } else {
            0L
        }

        if (temporary.exists() && temporary.length() != resumeOffset) {
            // The file can contain bytes written after its last durable checkpoint.
            // Truncate that uncommitted tail before issuing the next HTTP Range.
            RandomAccessFile(temporary, "rw").use { output ->
                if (temporary.length() < resumeOffset) {
                    throw IOException("Saved firmware checkpoint is ahead of the partial file.")
                }
                output.setLength(resumeOffset)
                output.fd.sync()
            }
        }

        val connection = openOfficialFirmwareConnection(sourceUrl, asset, resumeOffset)
        try {
            val responseCode = connection.responseCode
            val appendToPartial = when (responseCode) {
                HttpURLConnection.HTTP_PARTIAL -> {
                    val contentRange = connection.getHeaderField("Content-Range").orEmpty()
                    val match = CONTENT_RANGE_REGEX.matchEntire(contentRange)
                        ?: throw IOException("Firmware server returned an invalid Content-Range header.")
                    val rangeStart = match.groupValues[1].toLongOrNull()
                        ?: throw IOException("Firmware server returned an invalid range start.")
                    val rangeEnd = match.groupValues[2].toLongOrNull()
                        ?: throw IOException("Firmware server returned an invalid range end.")
                    val rangeTotal = match.groupValues[3].toLongOrNull()
                        ?: throw IOException("Firmware server did not report the total firmware size.")
                    if (rangeStart != resumeOffset ||
                        rangeEnd < rangeStart ||
                        rangeEnd >= rangeTotal ||
                        rangeTotal != asset.expectedSize
                    ) {
                        throw IOException("Firmware server returned a range that does not match the saved download.")
                    }
                    val reportedLength = connection.getHeaderFieldLong("Content-Length", -1L)
                    val expectedRangeLength = rangeEnd - rangeStart + 1L
                    if (reportedLength >= 0L && reportedLength != expectedRangeLength) {
                        throw IOException("Firmware server returned an unexpected resumed-download length.")
                    }
                    true
                }

                HttpURLConnection.HTTP_OK -> {
                    if (resumeOffset > 0L) {
                        throw IOException(
                            "The firmware server did not accept the resume request. " +
                                "The saved partial download was kept; this server may not support resumable downloads."
                        )
                    }
                    false
                }

                else -> throw IOException("PlayStation firmware server returned HTTP $responseCode.")
            }

            val reportedLength = connection.getHeaderFieldLong("Content-Length", -1L)
            if (!appendToPartial && reportedLength > 0L &&
                reportedLength != asset.expectedSize
            ) {
                throw IOException("The firmware server returned an unexpected file size.")
            }

            var copied = resumeOffset
            var previousPercent = -1
            var bytesSinceSync = 0L
            onProgress(
                operationId,
                (stageBase + copied.toFloat() / asset.expectedSize * 0.12f * stageSpan).toInt(),
                getString(R.string.private_firmware_downloading, asset.label) +
                    if (copied > 0L) " (resuming " + (copied / (1024L * 1024L)) + " MB)" else ""
            )

            connection.inputStream.use { input ->
                FileOutputStream(temporary, appendToPartial).use { output ->
                    val buffer = ByteArray(COPY_BUFFER_SIZE)
                    try {
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            copied += count
                            if (copied > asset.expectedSize) {
                                throw IOException("The firmware download exceeded its expected size.")
                            }

                            output.write(buffer, 0, count)
                            bytesSinceSync += count

                            // Data is made durable before its checkpoint advances.
                            // If a write/checkpoint is interrupted, the next run truncates
                            // the file to the last committed offset instead of skipping bytes.
                            if (bytesSinceSync >= DOWNLOAD_SYNC_INTERVAL_BYTES) {
                                output.fd.sync()
                                writeFirmwareDownloadCheckpoint(
                                    checkpoint,
                                    checkpointTemp,
                                    temporary,
                                    asset,
                                    copied
                                )
                                bytesSinceSync = 0L
                            }

                            val downloadPercent =
                                (copied * 100L / asset.expectedSize).toInt().coerceIn(0, 100)
                            if (downloadPercent != previousPercent) {
                                previousPercent = downloadPercent
                                val overall = (
                                    stageBase +
                                        downloadPercent / 100f * 0.12f * stageSpan
                                    ).toInt()
                                onProgress(
                                    operationId,
                                    overall,
                                    getString(R.string.private_firmware_downloading, asset.label)
                                )
                            }
                        }
                    } catch (error: IOException) {
                        // Save the successfully written prefix even when a socket
                        // read fails before the next normal 1 MiB checkpoint.
                        runCatching {
                            output.fd.sync()
                            val durableOffset = temporary.length()
                            if (durableOffset in 0L..asset.expectedSize) {
                                writeFirmwareDownloadCheckpoint(
                                    checkpoint,
                                    checkpointTemp,
                                    temporary,
                                    asset,
                                    durableOffset
                                )
                            }
                        }
                        throw error
                    }
                    output.fd.sync()
                }
            }

            // Persist even a final short range. If the server closes a valid range
            // before the whole PUP is complete, the next attempt resumes after it.
            writeFirmwareDownloadCheckpoint(
                checkpoint,
                checkpointTemp,
                temporary,
                asset,
                copied
            )

            if (copied != asset.expectedSize || temporary.length() != asset.expectedSize) {
                throw IOException(
                    "The firmware download stopped at $copied of " + asset.expectedSize + " bytes. " +
                        "The saved data was kept and will resume on retry."
                )
            }

            val actualHash = calculateSha256(temporary)
            if (!actualHash.equals(asset.expectedSha256, ignoreCase = true)) {
                temporary.delete()
                checkpoint.delete()
                throw IOException("The downloaded firmware failed its SHA-256 integrity check; the partial file was reset.")
            }

            try {
                validatePupStructure(temporary, asset.fileName)
            } catch (error: Exception) {
                temporary.delete()
                checkpoint.delete()
                throw error
            }

            // Only the verified complete PUP receives its final filename.
            if (!temporary.renameTo(destination)) {
                throw IOException("Could not finalize the verified firmware download.")
            }
            checkpoint.delete()
            checkpointTemp.delete()
            return destination
        } finally {
            connection.disconnect()
        }
    }

    private fun readFirmwareDownloadCheckpoint(
        checkpoint: File,
        partial: File,
        asset: BundledFirmwareAsset
    ): Long? = runCatching {
        if (!checkpoint.isFile || !partial.isFile) return@runCatching null
        val fields = checkpoint.readText(Charsets.US_ASCII).split('\n')
        if (fields.size != 5 || fields[0] != FIRMWARE_CHECKPOINT_VERSION) {
            return@runCatching null
        }
        if (fields[1] != asset.expectedSize.toString() ||
            !fields[2].equals(asset.expectedSha256, ignoreCase = true)
        ) {
            return@runCatching null
        }

        val offset = fields[3].toLongOrNull() ?: return@runCatching null
        if (offset < 0L || offset > asset.expectedSize || offset > partial.length()) {
            return@runCatching null
        }

        val payload = fields.take(4).joinToString("\n")
        val expectedCheckpointHash = sha256Text(payload)
        if (!fields[4].equals(expectedCheckpointHash, ignoreCase = true)) {
            return@runCatching null
        }
        offset
    }.getOrNull()

    private fun writeFirmwareDownloadCheckpoint(
        checkpoint: File,
        checkpointTemp: File,
        partial: File,
        asset: BundledFirmwareAsset,
        offset: Long
    ) {
        if (offset < 0L || offset > asset.expectedSize || !partial.isFile ||
            partial.length() != offset
        ) {
            throw IOException("Refusing to save an inconsistent firmware download checkpoint.")
        }

        val payload = listOf(
            FIRMWARE_CHECKPOINT_VERSION,
            asset.expectedSize.toString(),
            asset.expectedSha256.lowercase(),
            offset.toString()
        ).joinToString("\n")
        val contents = payload + "\n" + sha256Text(payload)

        if (checkpointTemp.exists() && !checkpointTemp.delete()) {
            throw IOException("Could not clear an incomplete firmware checkpoint write.")
        }
        FileOutputStream(checkpointTemp).use { output ->
            output.write(contents.toByteArray(Charsets.US_ASCII))
            output.fd.sync()
        }

        // A crash between delete and rename loses the checkpoint, never validates
        // an incomplete file; recovery safely restarts that partial download.
        if (checkpoint.exists() && !checkpoint.delete()) {
            throw IOException("Could not replace the previous firmware checkpoint.")
        }
        if (!checkpointTemp.renameTo(checkpoint)) {
            throw IOException("Could not commit the firmware download checkpoint.")
        }
    }

    private fun sha256Text(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray(Charsets.US_ASCII))
        return digest.joinToString("") { "%02x".format(it.toInt() and 0xff) }
    }

    /**
     * Opens the pinned PlayStation endpoint, optionally requesting the saved
     * byte range, and follows only bounded redirects on the allowlisted host.
     * HTTPS may never downgrade back to HTTP.
     */
    private fun openOfficialFirmwareConnection(
        initialUrl: URL,
        asset: BundledFirmwareAsset,
        resumeOffset: Long
    ): HttpURLConnection {
        var currentUrl = initialUrl
        var followedHttps = false
        var redirects = 0

        while (true) {
            if (currentUrl.host != asset.allowedHost ||
                currentUrl.protocol !in setOf("http", "https")
            ) {
                throw IOException("Firmware redirect left the approved PlayStation host.")
            }
            if (followedHttps && currentUrl.protocol != "https") {
                throw IOException("Refusing an insecure firmware redirect downgrade.")
            }

            val connection = currentUrl.openConnection() as HttpURLConnection
            connection.instanceFollowRedirects = false
            connection.connectTimeout = DOWNLOAD_CONNECT_TIMEOUT_MS
            connection.readTimeout = DOWNLOAD_READ_TIMEOUT_MS
            connection.useCaches = false
            connection.requestMethod = "GET"
            connection.setRequestProperty("Accept", "application/octet-stream")
            connection.setRequestProperty("Accept-Encoding", "identity")
            connection.setRequestProperty("User-Agent", "Vita3K-Android-Firmware-Setup")
            if (resumeOffset > 0L) {
                connection.setRequestProperty("Range", "bytes=$resumeOffset-")
            }

            val responseCode = connection.responseCode
            if (responseCode in 300..399) {
                val location = connection.getHeaderField("Location")
                connection.disconnect()
                if (location.isNullOrBlank()) {
                    throw IOException("PlayStation firmware server returned a redirect without a destination.")
                }
                if (redirects >= MAX_FIRMWARE_REDIRECTS) {
                    throw IOException("PlayStation firmware server redirected too many times.")
                }
                followedHttps = followedHttps || currentUrl.protocol == "https"
                currentUrl = URL(currentUrl, location)
                redirects++
                continue
            }

            if (responseCode != HttpURLConnection.HTTP_OK &&
                responseCode != HttpURLConnection.HTTP_PARTIAL
            ) {
                connection.disconnect()
                throw IOException("PlayStation firmware server returned HTTP $responseCode.")
            }
            return connection
        }
    }

    private fun isVerifiedFirmwareFile(
        file: File,
        asset: BundledFirmwareAsset
    ): Boolean = runCatching {
        if (!file.isFile || file.length() != asset.expectedSize) {
            return@runCatching false
        }
        val actualHash = calculateSha256(file)
        if (!actualHash.equals(asset.expectedSha256, ignoreCase = true)) {
            return@runCatching false
        }
        validatePupStructure(file, asset.fileName)
        true
    }.getOrDefault(false)

    private fun calculateSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buffer = ByteArray(COPY_BUFFER_SIZE)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") {
            "%02x".format(it.toInt() and 0xff)
        }
    }

    /**
     * Performs bounds checks on the SCEUF table before handing the PUP to the
     * native installer. The native installer remains responsible for decrypting
     * and installing the package contents.
     */
    private fun validatePupStructure(file: File, fileName: String) {
        fun invalidPup(): IOException =
            IOException(getString(R.string.private_firmware_asset_invalid, fileName))

        RandomAccessFile(file, "r").use { input ->
            val fileLength = input.length()
            if (fileLength < PUP_HEADER_SIZE) throw invalidPup()

            val header = ByteArray(PUP_HEADER_SIZE)
            input.readFully(header)
            if (!header.copyOfRange(0, PUP_HEADER_MAGIC.size).contentEquals(PUP_HEADER_MAGIC)) {
                throw invalidPup()
            }

            val headerBuffer = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
            val recordCount = headerBuffer.getInt(PUP_RECORD_COUNT_OFFSET)
            if (recordCount <= 0 || recordCount > MAX_PUP_FILE_RECORDS) throw invalidPup()

            val tableEnd = PUP_HEADER_SIZE.toLong() + recordCount.toLong() * PUP_RECORD_SIZE
            if (tableEnd > fileLength) throw invalidPup()

            var hasVersionRecord = false
            repeat(recordCount) { index ->
                input.seek(PUP_HEADER_SIZE.toLong() + index.toLong() * PUP_RECORD_SIZE)
                val record = ByteArray(PUP_RECORD_SIZE)
                input.readFully(record)

                val recordBuffer = ByteBuffer.wrap(record).order(ByteOrder.LITTLE_ENDIAN)
                val fileType = recordBuffer.getLong(0)
                val offset = recordBuffer.getLong(8)
                val length = recordBuffer.getLong(16)

                if (
                    offset < tableEnd ||
                    length <= 0L ||
                    length > fileLength ||
                    offset > fileLength - length
                ) {
                    throw invalidPup()
                }

                if (fileType == PUP_VERSION_RECORD_TYPE) {
                    hasVersionRecord = true
                } else if (
                    fileType !in KNOWN_PUP_FILE_TYPES &&
                    offset > fileLength - PUP_PACKAGE_HEADER_SIZE
                ) {
                    // The native installer reads a 0x1000-byte SCE header at this
                    // offset to determine the output volume for unknown file types.
                    throw invalidPup()
                }
            }

            if (!hasVersionRecord) throw invalidPup()
        }
    }

    private suspend fun installFirmware(operationId: Long, path: String): InstallResult {
        // Reject malformed/truncated manually selected firmware before it reaches
        // the native installer. Manual locale variants do not share one pinned hash,
        // so they receive structural PUP validation instead of the bundle hash pin.
        val firmwareFile = File(path)
        if (!firmwareFile.isFile || firmwareFile.length() < PUP_HEADER_SIZE) {
            throw IOException("The selected firmware file is missing or too small to be a valid PUP.")
        }
        validatePupStructure(firmwareFile, firmwareFile.name)

        // Preserve the user's original PUP after installation; firmware source files
        // are never offered for automatic cleanup.
        val version = InstallRepository.installFirmware(path) { pct, status ->
            onProgress(operationId, pct, status)
        }
        return if (version.isNotEmpty()) {
            InstallResult(
                status = InstallResultStatus.SUCCESS,
                message = getString(R.string.install_success_firmware, version)
            )
        } else {
            InstallResult(
                status = InstallResultStatus.ERROR,
                message = getString(R.string.install_failed_firmware)
            )
        }
    }

    private suspend fun installPkg(
        operationId: Long,
        path: String,
        zrif: String,
        licensePath: String?
    ): InstallResult {
        val deleteOptions = sourceDeleteOptions(
            deleteOption(R.string.install_delete_package_file, path),
            deleteOption(R.string.install_delete_license_file, licensePath)
        )
        val success = InstallRepository.installPkg(path, zrif) { pct, status ->
            onProgress(operationId, pct, status)
        }
        return if (success) {
            InstallResult(
                status = InstallResultStatus.SUCCESS,
                message = getString(R.string.install_success_package),
                deleteOptions = deleteOptions
            )
        } else {
            InstallResult(
                status = InstallResultStatus.ERROR,
                message = getString(R.string.install_failed_package),
                deleteOptions = deleteOptions
            )
        }
    }

    private suspend fun installArchive(operationId: Long, path: String): InstallResult {
        val deleteOptions = sourceDeleteOptions(
            deleteOption(R.string.install_delete_archive_files, path)
        )
        val success = InstallRepository.installArchive(path, forceReinstall = true) { pct, status ->
            onProgress(operationId, pct, status)
        }
        return if (success) {
            InstallResult(
                status = InstallResultStatus.SUCCESS,
                message = getString(R.string.install_success_archive),
                deleteOptions = deleteOptions
            )
        } else {
            InstallResult(
                status = InstallResultStatus.ERROR,
                message = getString(R.string.install_failed_archive),
                deleteOptions = deleteOptions
            )
        }
    }

    private suspend fun installArchiveFolder(operationId: Long, paths: List<String>): InstallResult {
        if (paths.isEmpty()) {
            return InstallResult(
                status = InstallResultStatus.ERROR,
                message = getString(R.string.install_error_archive_folder_empty)
            )
        }

        val deleteOptions = sourceDeleteOptions(
            deleteOption(R.string.install_delete_archive_files, paths)
        )
        val total = paths.size
        var successCount = 0

        paths.forEachIndexed { index, path ->
            val archiveName = File(path).name.ifBlank { path }
            val batchStatus = getString(
                R.string.install_status_archive_batch,
                index + 1,
                total,
                archiveName
            )
            InstallServiceController.updateProgress(operationId, ((index * 100f) / total).toInt(), batchStatus)
            val success = InstallRepository.installArchive(path, forceReinstall = true) { pct, _ ->
                val overall = ((index + (pct / 100f)) / total.toFloat()) * 100f
                onProgress(operationId, overall.toInt(), batchStatus)
            }
            if (success) {
                successCount++
            }
        }

        val failureCount = total - successCount
        return when {
            successCount == total -> InstallResult(
                status = InstallResultStatus.SUCCESS,
                message = getString(R.string.install_success_archive_batch, successCount),
                deleteOptions = deleteOptions
            )
            successCount > 0 -> InstallResult(
                status = InstallResultStatus.PARTIAL,
                message = getString(R.string.install_partial_archive_batch, successCount, failureCount),
                deleteOptions = deleteOptions
            )
            else -> InstallResult(
                status = InstallResultStatus.ERROR,
                message = getString(R.string.install_failed_archive_batch, total),
                deleteOptions = deleteOptions
            )
        }
    }

    private suspend fun installLicense(path: String): InstallResult {
        val deleteOptions = sourceDeleteOptions(
            deleteOption(R.string.install_delete_license_file, path)
        )
        val success = InstallRepository.copyLicense(path)
        return if (success) {
            InstallResult(
                status = InstallResultStatus.SUCCESS,
                message = getString(R.string.install_success_license),
                deleteOptions = deleteOptions
            )
        } else {
            InstallResult(
                status = InstallResultStatus.ERROR,
                message = getString(R.string.install_failed_license),
                deleteOptions = deleteOptions
            )
        }
    }

    private suspend fun installLicenseFromZrif(zrif: String): InstallResult {
        val success = InstallRepository.createLicense(zrif)
        return if (success) {
            InstallResult(
                status = InstallResultStatus.SUCCESS,
                message = getString(R.string.install_success_license)
            )
        } else {
            InstallResult(
                status = InstallResultStatus.ERROR,
                message = getString(R.string.install_failed_license_zrif)
            )
        }
    }

    private fun onProgress(operationId: Long, percent: Int, status: String) {
        InstallServiceController.updateProgress(operationId, percent, status)
        updateNotification(status)
    }

    private fun buildNotification(status: String) =
        NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.install_progress_title))
            .setContentText(status)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(
                PendingIntent.getActivity(
                    this,
                    0,
                    Intent(this, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
            .build()

    private fun updateNotification(status: String) {
        ensureNotificationChannel()
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIFICATION_ID, buildNotification(status))
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return
        }

        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            NOTIFICATION_CHANNEL_ID,
            getString(R.string.install_notification_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.install_notification_channel_desc)
        }
        manager.createNotificationChannel(channel)
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) {
            return
        }

        val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = powerManager.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "org.vita3k.emulator:install"
        ).apply {
            setReferenceCounted(false)
            acquire(WAKE_LOCK_TIMEOUT_MS)
        }
    }

    private fun releaseWakeLock() {
        wakeLock?.let { lock ->
            if (lock.isHeld) {
                lock.release()
            }
        }
        wakeLock = null
    }

    private fun deleteOption(labelResId: Int, path: String?): DeleteSourceOption? =
        deleteOption(labelResId, listOfNotNull(path))

    private fun deleteOption(labelResId: Int, paths: List<String>): DeleteSourceOption? {
        val normalized = paths
            .filter(String::isNotBlank)
            .distinct()
        if (normalized.isEmpty()) {
            return null
        }

        return DeleteSourceOption(
            label = getString(labelResId),
            paths = normalized
        )
    }

    private fun sourceDeleteOptions(vararg options: DeleteSourceOption?): List<DeleteSourceOption> =
        options.filterNotNull()

    companion object {
        private const val NOTIFICATION_CHANNEL_ID = "install_progress"
        private const val COPY_BUFFER_SIZE = 64 * 1024
        private const val DOWNLOAD_CONNECT_TIMEOUT_MS = 30_000
        private const val DOWNLOAD_READ_TIMEOUT_MS = 60_000
        private const val DOWNLOAD_SYNC_INTERVAL_BYTES = 1024L * 1024L
        private const val FIRMWARE_CHECKPOINT_VERSION = "VITA3K_FW_PARTIAL_V1"
        private val CONTENT_RANGE_REGEX = Regex("""bytes (\d+)-(\d+)/(\d+)""")
        private const val MAX_FIRMWARE_REDIRECTS = 5
        private const val PUP_HEADER_SIZE = 0x80
        private const val PUP_RECORD_SIZE = 0x20
        private const val PUP_RECORD_COUNT_OFFSET = 0x18
        private const val PUP_PACKAGE_HEADER_SIZE = 0x1000L
        private const val PUP_VERSION_RECORD_TYPE = 0x100L
        private const val MAX_PUP_FILE_RECORDS = 4096
        private val KNOWN_PUP_FILE_TYPES = setOf(
            0x100L, 0x101L, 0x200L, 0x204L, 0x400L, 0x401L, 0x2005L, 0x2006L
        )
        private val PUP_HEADER_MAGIC = "SCEUF".toByteArray(Charsets.US_ASCII)
        private const val TAG = "InstallForegroundService"
        private const val NOTIFICATION_ID = 0x317
        private const val WAKE_LOCK_TIMEOUT_MS = 6L * 60L * 60L * 1000L
    }
}
