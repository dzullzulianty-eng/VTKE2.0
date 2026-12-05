// Vita3K emulator project
// Copyright (C) 2024 Vita3K team
//
// This program is free software; you can redistribute it and/or modify
// it under the terms of the GNU General Public License as published by
// the Free Software Foundation; either version 2 of the License, or
// (at your option) any later version.
//
// This program is distributed in the hope that it will be useful,
// but WITHOUT ANY WARRANTY; without even the implied warranty of
// MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
// GNU General Public License for more details.
//
// You should have received a copy of the GNU General Public License along
// with this program; if not, write to the Free Software Foundation, Inc.,
// 51 Franklin Street, Fifth Floor, Boston, MA 02110-1301 USA.

/**
 * @file pup.cpp
 * @brief PlayStation Update Package (`.pup`) handling
 *
 * On the PlayStation Vita and just like any other PlayStation console, PUP packages
 * contain firmware updates
 */

#include <openssl/evp.h>
#include <host/dialog/filesystem.h>
#include <packages/sce_types.h>
#include <util/fs.h>
#include <util/string_utils.h>

#include <algorithm>
#include <array>
#include <fstream>
#include <map>
#include <memory>
#include <limits>
#include <vector>

// Credits to TeamMolecule for their original work on this https://github.com/TeamMolecule/sceutils

static const std::map<uint64_t, std::string> PUP_TYPES = {
    { 0x100, "version.txt" },
    { 0x101, "license.xml" },
    { 0x200, "psp2swu.self" },
    { 0x204, "cui_setupper.self" },
    { 0x400, "package_scewm.wm" },
    { 0x401, "package_sceas.as" },
    { 0x2005, "UpdaterES1.CpUp" },
    { 0x2006, "UpdaterES2.CpUp" },
};

static const char *FSTYPE[] = {
    "unknown0",
    "os0",
    "unknown2",
    "unknown3",
    "vs0_chmod",
    "unknown5",
    "unknown6",
    "unknown7",
    "pervasive8",
    "boot_slb2",
    "vs0",
    "devkit_cp",
    "motionC",
    "bbmc",
    "unknownE",
    "motionF",
    "touch10",
    "touch11",
    "syscon12",
    "syscon13",
    "pervasive14",
    "unknown15",
    "vs0_tarpatch",
    "sa0",
    "pd0",
    "pervasive19",
    "unknown1A",
    "psp_emulist",
};

static uint16_t read_le16(const unsigned char *data) {
    return static_cast<uint16_t>(data[0])
        | (static_cast<uint16_t>(data[1]) << 8);
}

static uint32_t read_le32(const unsigned char *data) {
    return static_cast<uint32_t>(data[0])
        | (static_cast<uint32_t>(data[1]) << 8)
        | (static_cast<uint32_t>(data[2]) << 16)
        | (static_cast<uint32_t>(data[3]) << 24);
}

static uint64_t read_le64(const unsigned char *data) {
    return static_cast<uint64_t>(read_le32(data))
        | (static_cast<uint64_t>(read_le32(data + 4)) << 32);
}

static bool read_file_at(FILE *file, uint64_t offset, void *buffer, size_t size) {
    if (offset > static_cast<uint64_t>(std::numeric_limits<long>::max()))
        return false;
    if (fseek(file, static_cast<long>(offset), SEEK_SET) != 0)
        return false;
    return fread(buffer, 1, size, file) == size;
}

static bool extract_pup_files(const fs::path &pup, const fs::path &output, std::string *failure_reason = nullptr) {
    const auto fail = [&](const std::string &reason) {
        if (failure_reason)
            *failure_reason = reason;
        LOG_ERROR("PUP extraction failed: {}", reason);
        return false;
    };
    if (failure_reason)
        failure_reason->clear();

    constexpr uint64_t SCEUF_HEADER_SIZE = 0x80;
    constexpr uint64_t SCEUF_FILEREC_SIZE = 0x20;
    constexpr uint64_t SCEUF_DIGEST_SIZE = 0x40;
    constexpr uint64_t SCEUF_HEADER_DIGEST_SIZE = 0x20;
    constexpr size_t COPY_BUFFER_SIZE = 1024 * 1024;
    constexpr uint64_t SCE_HEADER_SIZE = 0x20;
    constexpr uint64_t SPKG_HEADER_SIZE = 0x80;
    constexpr uint64_t SCE_METADATA_PREFIX_SIZE = 48;
    constexpr uint64_t SCE_METADATA_INFO_SIZE = 64;
    constexpr uint64_t SCE_METADATA_HEADER_SIZE = 32;

    FILE *raw_file = host::dialog::filesystem::resolve_host_handle(pup);
    if (!raw_file)
        return fail("Tidak dapat membuka file PUP dari penyimpanan aplikasi.");

    std::unique_ptr<FILE, decltype(&fclose)> file(raw_file, &fclose);
    FILE *infile = file.get();

    if (fseek(infile, 0, SEEK_END) != 0)
        return fail("Tidak dapat membaca ukuran file PUP.");

    const long end_position = ftell(infile);
    if (end_position < 0 || static_cast<uint64_t>(end_position) < SCEUF_HEADER_SIZE)
        return fail("Ukuran file PUP lebih kecil daripada header minimum.");

    const uint64_t file_size = static_cast<uint64_t>(end_position);
    unsigned char header[SCEUF_HEADER_SIZE]{};
    if (!read_file_at(infile, 0, header, sizeof(header)))
        return fail("Header PUP tidak dapat dibaca lengkap.");

    // Vita PUP format v2 uses the complete seven-byte SCEUF magic.
    static constexpr unsigned char PUP_MAGIC[7] = { 'S', 'C', 'E', 'U', 'F', 0, 0 };
    if (memcmp(header, PUP_MAGIC, sizeof(PUP_MAGIC)) != 0)
        return fail("Header tidak memiliki magic SCEUF lengkap; file bukan PUP Vita yang valid.");

    const uint8_t format_flag = header[7];
    const uint64_t pup_format_version = read_le64(header + 0x08);
    const uint32_t firmware_version = read_le32(header + 0x10);
    const uint32_t build_number = read_le32(header + 0x14);
    const uint64_t segment_count = read_le64(header + 0x18);
    const uint64_t header_length = read_le64(header + 0x20);
    const uint64_t data_length = read_le64(header + 0x28);

    if (pup_format_version != 2) {
        return fail(fmt::format(
            "Format PUP tidak didukung: versi {}, sedangkan parser Vita ini memerlukan format 2.",
            pup_format_version));
    }

    if (header_length < SCEUF_HEADER_SIZE || header_length > file_size)
        return fail(fmt::format("Header Length PUP tidak valid: 0x{:X}, ukuran file 0x{:X}.",
            header_length, file_size));

    if (data_length != file_size - header_length) {
        return fail(fmt::format(
            "Data Length PUP tidak cocok: header menyatakan 0x{:X}, ukuran aktual setelah header 0x{:X}.",
            data_length, file_size - header_length));
    }

    if (segment_count == 0)
        return fail("PUP tidak memiliki entri segmen.");

    // Vita PUP v2 contains one 0x20-byte segment record and one 0x40-byte
    // digest record per segment, followed by a 0x20-byte header digest.
    const uint64_t minimum_header_size = SCEUF_HEADER_SIZE + SCEUF_HEADER_DIGEST_SIZE;
    if (header_length < minimum_header_size
            || segment_count > (header_length - minimum_header_size)
                / (SCEUF_FILEREC_SIZE + SCEUF_DIGEST_SIZE)) {
        return fail(fmt::format(
            "Tabel PUP tidak muat di Header Length: {} entri, Header Length 0x{:X}.",
            segment_count, header_length));
    }

    const uint64_t required_header_size = minimum_header_size
        + segment_count * (SCEUF_FILEREC_SIZE + SCEUF_DIGEST_SIZE);
    if (required_header_size > header_length)
        return fail("Tabel dan digest PUP melewati batas header.");

    LOG_INFO("PUP format version: {}", pup_format_version);
    LOG_INFO("PUP format flag: 0x{:02X}", format_flag);
    LOG_INFO("Firmware Version: 0x{:X}", firmware_version);
    LOG_INFO("Build Number: {}", build_number);
    LOG_INFO("Number Of Files: {}", segment_count);
    LOG_INFO("PUP Header Length: 0x{:X}", header_length);
    LOG_INFO("PUP Data Length: 0x{:X}", data_length);

    std::vector<char> copy_buffer(COPY_BUFFER_SIZE);
    std::map<uint32_t, uint32_t> type_counts;

    for (uint64_t x = 0; x < segment_count; ++x) {
        const uint64_t record_offset = SCEUF_HEADER_SIZE + x * SCEUF_FILEREC_SIZE;
        unsigned char record[SCEUF_FILEREC_SIZE]{};
        if (!read_file_at(infile, record_offset, record, sizeof(record))) {
            return fail(fmt::format("Record tabel PUP nomor {} tidak dapat dibaca lengkap.", x));
        }

        const uint64_t filetype = read_le64(record);
        const uint64_t offset = read_le64(record + 0x08);
        const uint64_t length = read_le64(record + 0x10);
        const uint32_t signature_algorithm = read_le32(record + 0x18);

        if (length == 0 || offset < header_length || offset > file_size || length > file_size - offset) {
            return fail(fmt::format(
                "Rentang data entri PUP nomor {} tidak valid: offset 0x{:X}, panjang 0x{:X}, ukuran file 0x{:X}.",
                x, offset, length, file_size));
        }

        std::string filename;
        const auto known_type = PUP_TYPES.find(filetype);
        if (known_type != PUP_TYPES.end()) {
            filename = known_type->second;
        } else {
            bool identified_spkg = false;

            // SCE headers are 0x20 bytes. Do not use HEADER_LENGTH (0x1000)
            // as a minimum package size: that constant is not the size of
            // the SCE header, and valid SPKG entries can be shorter than it.
            if (length >= SCE_HEADER_SIZE) {
                unsigned char sce_header[SCE_HEADER_SIZE]{};
                if (!read_file_at(infile, offset, sce_header, sizeof(sce_header))) {
                    return fail(fmt::format("Header SCE pada entri PUP nomor {} tidak dapat dibaca.", x));
                }

                const uint32_t sce_magic = read_le32(sce_header);
                const uint32_t sce_version = read_le32(sce_header + 0x04);
                const uint8_t sce_platform = sce_header[0x08];
                const uint16_t sce_type = read_le16(sce_header + 0x0A);
                const uint32_t metadata_offset = read_le32(sce_header + 0x0C);
                const uint64_t sce_header_length = read_le64(sce_header + 0x10);

                const bool is_vita_spkg = sce_magic == SCE_MAGIC
                    && sce_version == 3
                    && sce_platform == 0x40
                    && sce_type == 3;

                if (is_vita_spkg) {
                    if (sce_header_length < SCE_HEADER_SIZE
                            || sce_header_length > length
                            || length - sce_header_length < SPKG_HEADER_SIZE) {
                        return fail(fmt::format(
                            "Header SPKG pada entri PUP nomor {} berada di luar batas entri (header 0x{:X}, entri 0x{:X}).",
                            x, sce_header_length, length));
                    }

                    const uint64_t minimum_metadata_size = SCE_METADATA_PREFIX_SIZE
                        + SCE_METADATA_INFO_SIZE + SCE_METADATA_HEADER_SIZE;
                    if (metadata_offset > sce_header_length
                            || sce_header_length - metadata_offset < minimum_metadata_size) {
                        return fail(fmt::format(
                            "Metadata SCE pada entri PUP nomor {} terlalu pendek atau offset-nya tidak valid.",
                            x));
                    }

                    unsigned char spkg_header[SPKG_HEADER_SIZE]{};
                    if (!read_file_at(infile, offset + sce_header_length,
                            spkg_header, sizeof(spkg_header))) {
                        return fail(fmt::format(
                            "Header SPKG pada entri PUP nomor {} tidak dapat dibaca lengkap.", x));
                    }

                    const uint32_t spkg_version = read_le32(spkg_header);
                    const uint32_t spkg_type = read_le32(spkg_header + 0x04);
                    if (spkg_version != 4) {
                        return fail(fmt::format(
                            "Versi header SPKG entri PUP nomor {} tidak valid: 0x{:X}.",
                            x, spkg_version));
                    }

                    const uint32_t type_index = type_counts[spkg_type]++;
                    if (spkg_type < sizeof(FSTYPE) / sizeof(FSTYPE[0])) {
                        filename = fmt::format("{}-{:02}.pkg", FSTYPE[spkg_type], type_index);
                    } else {
                        filename = fmt::format("spkg-0x{:X}-{:02}.pkg", spkg_type, type_index);
                        LOG_WARN("PUP entry {} uses an unlisted SPKG type 0x{:X}; preserving it as a package",
                            x, spkg_type);
                    }
                    identified_spkg = true;
                    LOG_INFO("PUP entry {}: SPKG type 0x{:X}, {} bytes, signature algorithm {} -> {}",
                        x, spkg_type, length, signature_algorithm, filename);
                }
            }

            if (!identified_spkg) {
                filename = fmt::format("aux-entry-{:02}-0x{:X}.bin", x, filetype);
                LOG_WARN("PUP entry {} (ID 0x{:X}, {} bytes) is auxiliary data, not a Vita SPKG package",
                    x, filetype, length);
            }
        }

        const fs::path output_path = output / filename;
        fs::ofstream outfile(output_path, std::ios::binary | std::ios::trunc);
        if (!outfile.is_open()) {
            return fail(fmt::format("Tidak dapat membuat file hasil ekstraksi: {}.",
                fs_utils::path_to_utf8(output_path)));
        }

        if (offset > static_cast<uint64_t>(std::numeric_limits<long>::max())
                || fseek(infile, static_cast<long>(offset), SEEK_SET) != 0) {
            return fail(fmt::format("Tidak dapat menuju data entri PUP nomor {}.", x));
        }

        uint64_t remaining = length;
        while (remaining > 0) {
            const size_t chunk = static_cast<size_t>(
                std::min<uint64_t>(remaining, copy_buffer.size()));
            if (fread(copy_buffer.data(), 1, chunk, infile) != chunk) {
                return fail(fmt::format("Data entri PUP nomor {} terpotong sebelum selesai dibaca.", x));
            }
            outfile.write(copy_buffer.data(), static_cast<std::streamsize>(chunk));
            if (!outfile) {
                return fail(fmt::format(
                    "Gagal menulis hasil ekstraksi entri PUP nomor {}; periksa ruang dan izin penyimpanan.",
                    x));
            }
            remaining -= chunk;
        }

        outfile.close();
        if (!outfile) {
            return fail(fmt::format("Gagal menyelesaikan file hasil ekstraksi entri PUP nomor {}.", x));
        }
    }

    return true;
}

static bool decrypt_segments(std::ifstream &infile, const fs::path &outdir, const fs::path &filename, KeyStore &SCE_KEYS) {
    if (!infile.is_open()) {
        LOG_ERROR("Unable to open extracted firmware package: {}", filename);
        return false;
    }

    char sceheaderbuffer[SceHeader::Size]{};
    infile.read(sceheaderbuffer, SceHeader::Size);
    if (infile.gcount() != static_cast<std::streamsize>(SceHeader::Size)) {
        LOG_ERROR("Unable to read SCE header from firmware package: {}", filename);
        return false;
    }

    const SceHeader sce_hdr(sceheaderbuffer);
    const auto [sysver, selftype] = get_key_type(infile, sce_hdr);

    std::unique_ptr<EVP_CIPHER_CTX, decltype(&EVP_CIPHER_CTX_free)> cipher_ctx(
        EVP_CIPHER_CTX_new(), EVP_CIPHER_CTX_free);
    std::unique_ptr<EVP_CIPHER, decltype(&EVP_CIPHER_free)> cipher(
        EVP_CIPHER_fetch(nullptr, "AES-128-CTR", nullptr), EVP_CIPHER_free);
    if (!cipher_ctx || !cipher) {
        LOG_ERROR("Unable to initialize AES-128-CTR for firmware package: {}", filename);
        return false;
    }

    const auto scesegs = get_segments(infile, sce_hdr, SCE_KEYS, sysver, selftype);
    if (scesegs.empty()) {
        // PUP files may include auxiliary or unsupported packages that do not
        // contribute a decryptable filesystem segment. Ignore those here;
        // required os0/vs0 images are validated after all packages are processed.
        LOG_WARN("Skipping firmware package without decryptable segments: {}", filename);
        return true;
    }

    infile.clear();
    infile.seekg(0, std::ios::end);
    const std::streamoff end_position = infile.tellg();
    if (end_position < 0) {
        LOG_ERROR("Unable to determine firmware package size: {}", filename);
        return false;
    }
    const uint64_t input_size = static_cast<uint64_t>(end_position);

    // Open the output exactly once. Reopening it for every SCE segment with
    // ios::out would truncate earlier segments and corrupt the combined image.
    const fs::path output_path = outdir / fs_utils::path_concat(filename, ".seg02");
    fs::ofstream outfile(output_path, std::ios::binary | std::ios::trunc);
    if (!outfile.is_open()) {
        LOG_ERROR("Unable to create decrypted firmware segment file: {}", output_path);
        return false;
    }

    for (const auto &sceseg : scesegs) {
        if (sceseg.size == 0
                || sceseg.size > static_cast<uint64_t>(std::numeric_limits<int>::max())
                || sceseg.size > static_cast<uint64_t>(std::numeric_limits<size_t>::max())
                || sceseg.offset > input_size
                || sceseg.size > input_size - sceseg.offset) {
            LOG_ERROR("Invalid firmware segment bounds in {} (offset {}, size {})",
                filename, sceseg.offset, sceseg.size);
            return false;
        }

        std::vector<unsigned char> segment(static_cast<size_t>(sceseg.size));
        infile.clear();
        infile.seekg(static_cast<std::streamoff>(sceseg.offset), std::ios::beg);
        if (!infile) {
            LOG_ERROR("Unable to seek to firmware segment in {}", filename);
            return false;
        }
        infile.read(reinterpret_cast<char *>(segment.data()), static_cast<std::streamsize>(segment.size()));
        if (infile.gcount() != static_cast<std::streamsize>(segment.size())) {
            LOG_ERROR("Unable to read complete firmware segment from {}", filename);
            return false;
        }

        int decrypted_length = 0;
        int final_length = 0;
        if (EVP_DecryptInit_ex(cipher_ctx.get(), cipher.get(), nullptr,
                reinterpret_cast<const unsigned char *>(sceseg.key.c_str()),
                reinterpret_cast<const unsigned char *>(sceseg.iv.c_str())) != 1
                || EVP_CIPHER_CTX_set_padding(cipher_ctx.get(), 0) != 1
                // AES-CTR supports in-place decryption; one buffer avoids holding
                // a second full-size copy of each firmware segment in RAM.
                || EVP_DecryptUpdate(cipher_ctx.get(), segment.data(), &decrypted_length,
                    segment.data(), static_cast<int>(segment.size())) != 1
                || EVP_DecryptFinal_ex(cipher_ctx.get(), segment.data() + decrypted_length, &final_length) != 1) {
            LOG_ERROR("Unable to decrypt firmware segment in {}", filename);
            return false;
        }

        const size_t output_length = static_cast<size_t>(decrypted_length + final_length);
        if (output_length > segment.size()) {
            LOG_ERROR("Decrypted firmware segment size is invalid in {}", filename);
            return false;
        }

        if (sceseg.compressed) {
            const std::string decompressed_data = decompress_segments(segment, output_length);
            if (decompressed_data.empty()) {
                LOG_ERROR("Unable to decompress firmware segment in {}", filename);
                return false;
            }
            outfile.write(decompressed_data.data(), static_cast<std::streamsize>(decompressed_data.size()));
        } else {
            outfile.write(reinterpret_cast<const char *>(segment.data()),
                static_cast<std::streamsize>(output_length));
        }

        if (!outfile) {
            LOG_ERROR("Failed writing decrypted firmware segment to {}", output_path);
            return false;
        }
    }

    outfile.close();
    if (!outfile) {
        LOG_ERROR("Failed to close decrypted firmware segment file: {}", output_path);
        return false;
    }
    return true;
}

static bool join_files(const fs::path &path, const std::string &filename, const fs::path &output) {
    std::vector<fs::path> files;
    for (const auto &entry : fs::directory_iterator(path)) {
        const std::string entry_name = entry.path().filename().string();
        if (entry_name.size() >= filename.size() && entry_name.compare(0, filename.size(), filename) == 0)
            files.push_back(entry.path());
    }
    std::sort(files.begin(), files.end());

    fs::ofstream fileout(output, std::ios::binary | std::ios::trunc);
    if (!fileout.is_open()) {
        LOG_ERROR("Unable to create combined firmware image: {}", output);
        return false;
    }

    std::array<char, 1024 * 1024> buffer{};
    for (const auto &source : files) {
        fs::ifstream filein(source, std::ios::binary);
        if (!filein.is_open()) {
            LOG_ERROR("Unable to open decrypted firmware segment: {}", source);
            return false;
        }

        while (filein) {
            filein.read(buffer.data(), static_cast<std::streamsize>(buffer.size()));
            const std::streamsize bytes_read = filein.gcount();
            if (bytes_read > 0) {
                fileout.write(buffer.data(), bytes_read);
                if (!fileout) {
                    LOG_ERROR("Failed appending firmware segment {} to {}", source, output);
                    return false;
                }
            }
        }
        if (!filein.eof()) {
            LOG_ERROR("Failed reading decrypted firmware segment: {}", source);
            return false;
        }

        filein.close();
        if (!filein) {
            LOG_ERROR("Failed closing decrypted firmware segment: {}", source);
            return false;
        }
        boost::system::error_code remove_error;
        fs::remove(source, remove_error);
        if (remove_error) {
            LOG_WARN("Unable to remove temporary firmware segment {}: {}", source, remove_error.message());
        }
    }

    fileout.close();
    if (!fileout) {
        LOG_ERROR("Failed closing combined firmware image: {}", output);
        return false;
    }
    return !files.empty();
}

static bool decrypt_pup_packages(const fs::path &src, const fs::path &dest, KeyStore &SCE_KEYS) {
    std::vector<fs::path> pkgfiles;

    for (const auto &entry : fs::directory_iterator(src)) {
        if (entry.path().extension() == ".pkg")
            pkgfiles.push_back(entry.path());
    }
    std::sort(pkgfiles.begin(), pkgfiles.end());

    if (pkgfiles.empty()) {
        LOG_ERROR("Firmware update contains no package files");
        return false;
    }

    for (const auto &filepath : pkgfiles) {
        fs::ifstream infile(filepath, std::ios::binary);
        if (!infile.is_open() || !decrypt_segments(infile, dest, filepath.filename(), SCE_KEYS)) {
            LOG_ERROR("Failed to decrypt firmware package: {}", filepath);
            return false;
        }
    }

    if (!join_files(dest, "os0-", dest / "os0.img"))
        return false;
    if (!join_files(dest, "vs0-", dest / "vs0.img"))
        return false;
    // sa0 is optional in some firmware packages.
    const bool has_sa0 = std::any_of(pkgfiles.begin(), pkgfiles.end(), [](const fs::path &path) {
        return path.filename().string().rfind("sa0-", 0) == 0;
    });
    if (has_sa0 && !join_files(dest, "sa0-", dest / "sa0.img"))
        return false;

    return true;
}

bool install_pup(const fs::path &pref_path, const fs::path &pup_path,
    const std::function<void(uint32_t)> &progress_callback, std::string *failure_reason) {
    const fs::path pup_dec_root = pref_path / "PUP_DEC";
    const fs::path pup_dest = pup_dec_root / "PUP";
    const fs::path pup_dec = pup_dec_root / "PUP_dec";
    const fs::path stage_path = pup_dec_root / "install_stage";
    const fs::path backup_path = pup_dec_root / "previous";
    if (failure_reason)
        failure_reason->clear();
    const auto set_failure = [&](const std::string &message) {
        if (failure_reason)
            *failure_reason = message;
    };
    const auto report_progress = [&](uint32_t value) {
        if (progress_callback) progress_callback(value);
    };

    std::array<bool, 3> old_moved{false, false, false};
    std::array<bool, 3> new_moved{false, false, false};
    const std::array<std::string, 3> partitions{"os0", "vs0", "sa0"};

    try {
        if (!fs::is_regular_file(pup_path)) {
            LOG_ERROR("Firmware package does not exist or is not a regular file: {}", pup_path);
            set_failure("File PUP tidak ditemukan atau tidak dapat dibaca.");
            return false;
        }
        if (fs::exists(pup_dec_root))
            fs::remove_all(pup_dec_root);
        fs::create_directories(pup_dest);
        report_progress(5);

        LOG_INFO("Extracting {} to {}", pup_path, pup_dec_root);
        std::string extraction_failure;
        if (!extract_pup_files(pup_path, pup_dest, &extraction_failure)) {
            set_failure(extraction_failure.empty()
                ? "Ekstraksi PUP gagal tanpa rincian tambahan."
                : extraction_failure);
            fs::remove_all(pup_dec_root);
            return false;
        }

        fs::create_directories(pup_dec);
        KeyStore SCE_KEYS;
        register_keys(SCE_KEYS, 0);
        report_progress(30);
        if (!decrypt_pup_packages(pup_dest, pup_dec, SCE_KEYS)) {
            set_failure("Dekripsi paket firmware gagal. Periksa kecocokan dan keutuhan file PUP.");
            fs::remove_all(pup_dec_root);
            return false;
        }
        report_progress(65);

        const auto has_image = [&](const std::string &name) {
            const fs::path image = pup_dec / (name + ".img");
            return fs::is_regular_file(image) && fs::file_size(image) > 0;
        };
        if (!has_image("os0") || !has_image("vs0")) {
            LOG_ERROR("Firmware package did not produce both os0.img and vs0.img");
            set_failure("Partisi os0 atau vs0 tidak berhasil dibentuk dari PUP.");
            fs::remove_all(pup_dec_root);
            return false;
        }

        fs::create_directories(stage_path);
        extract_fat(pup_dec, "os0.img", stage_path);
        if (has_image("sa0"))
            extract_fat(pup_dec, "sa0.img", stage_path);
        extract_fat(pup_dec, "vs0.img", stage_path);

        for (const auto &partition : {std::string("os0"), std::string("vs0")}) {
            const fs::path partition_root = stage_path / partition;
            if (!fs::is_directory(partition_root) || fs::is_empty(partition_root)) {
                LOG_ERROR("Firmware partition {} extracted as empty", partition);
                set_failure("Ekstraksi partisi " + partition + " kosong atau gagal.");
                fs::remove_all(pup_dec_root);
                return false;
            }
            for (const auto &entry : fs::recursive_directory_iterator(partition_root)) {
                if (fs::is_regular_file(entry.path()) && is_self(entry.path())) {
                    if (partition == "os0")
                        decrypt_fself(entry.path(), SCE_KEYS, 0);
                    else
                        decrypt_fself(entry.path(), SCE_KEYS, nullptr);
                }
            }
        }
        report_progress(82);

        fs::create_directories(backup_path);
        for (size_t i = 0; i < partitions.size(); ++i) {
            const std::string &partition = partitions[i];
            const fs::path staged = stage_path / partition;
            const fs::path destination = pref_path / partition;
            const fs::path backup = backup_path / partition;

            if (!fs::exists(staged))
                continue;
            if (fs::exists(destination)) {
                if (fs::exists(backup)) fs::remove_all(backup);
                fs::rename(destination, backup);
                old_moved[i] = true;
            }
            fs::rename(staged, destination);
            new_moved[i] = true;
        }
        report_progress(100);
        return true;
    } catch (const std::exception &error) {
        set_failure(std::string("Kesalahan filesystem atau ekstraksi: ") + error.what());
        LOG_ERROR("Firmware installation failed: {}", error.what());
    } catch (...) {
        set_failure("Kesalahan yang tidak diketahui saat memasang firmware.");
        LOG_ERROR("Firmware installation failed with an unknown error");
    }

    // Restore the previous partitions if the staging-to-live rename failed.
    for (size_t reverse = partitions.size(); reverse > 0; --reverse) {
        const size_t i = reverse - 1;
        const fs::path destination = pref_path / partitions[i];
        const fs::path backup = backup_path / partitions[i];
        try {
            if (new_moved[i] && fs::exists(destination)) fs::remove_all(destination);
            if (old_moved[i] && fs::exists(backup)) fs::rename(backup, destination);
        } catch (const std::exception &rollback_error) {
            LOG_ERROR("Unable to restore previous firmware partition {}: {}", partitions[i], rollback_error.what());
        }
    }
    try {
        if (fs::exists(pup_dec_root)) fs::remove_all(pup_dec_root);
    } catch (...) {
        LOG_WARN("Unable to clean up temporary firmware installation files");
    }
    return false;
}

