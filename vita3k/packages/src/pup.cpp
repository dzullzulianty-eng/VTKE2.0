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
#include <vector>

// Credits to TeamMolecule for their original work on this https://github.com/TeamMolecule/sceutils

static const std::map<int, std::string> PUP_TYPES = {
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

static std::string make_filename(unsigned char *hdr, int64_t filetype) {
    uint32_t magic = 0;
    uint32_t version = 0;
    uint32_t flags = 0;
    uint32_t moffs = 0;
    uint64_t metaoffs = 0;
    memcpy(&magic, &hdr[0], 4);
    memcpy(&version, &hdr[4], 4);
    memcpy(&flags, &hdr[8], 4);
    memcpy(&moffs, &hdr[12], 4);
    memcpy(&metaoffs, &hdr[16], 8);

    if (magic == SCE_MAGIC && version == 3 && flags == 0x30040) {
        // metaoffs comes from the untrusted PUP entry. Validate it before
        // dereferencing so malformed headers cannot read beyond this buffer.
        if (metaoffs > HEADER_LENGTH - 5)
            return fmt::format("unknown-0x{:X}.pkg", filetype);
        const unsigned char t = hdr[metaoffs + 4];

        static int typecount = 0;

        if (t < 0x1C) { // 0x1C is the file separator
            std::string name = fmt::format("{}-{:0>2}.pkg", FSTYPE[t], typecount);
            typecount++;
            return name;
        }
    }
    return fmt::format("unknown-0x{:X}.pkg", filetype);
}

static bool extract_pup_files(const fs::path &pup, const fs::path &output) {
    constexpr uint64_t SCEUF_HEADER_SIZE = 0x80;
    constexpr uint64_t SCEUF_FILEREC_SIZE = 0x20;
    constexpr size_t COPY_BUFFER_SIZE = 1024 * 1024;

    FILE *raw_file = host::dialog::filesystem::resolve_host_handle(pup);
    if (!raw_file) {
        LOG_ERROR("Unable to open firmware package: {}", pup);
        return false;
    }
    std::unique_ptr<FILE, decltype(&fclose)> file(raw_file, &fclose);
    FILE *infile = file.get();

    if (fseek(infile, 0, SEEK_END) != 0) {
        LOG_ERROR("Unable to seek firmware package");
        return false;
    }
    const long end_position = ftell(infile);
    if (end_position < 0 || static_cast<uint64_t>(end_position) < SCEUF_HEADER_SIZE) {
        LOG_ERROR("Firmware package is too small");
        return false;
    }
    const uint64_t file_size = static_cast<uint64_t>(end_position);

    char header[SCEUF_HEADER_SIZE];
    if (fseek(infile, 0, SEEK_SET) != 0 || fread(header, 1, sizeof(header), infile) != sizeof(header)) {
        LOG_ERROR("Unable to read firmware package header");
        return false;
    }
    if (strncmp(header, "SCEUF", 5) != 0) {
        LOG_ERROR("Invalid PUP header");
        return false;
    }

    uint32_t cnt = 0;
    uint32_t pup_version = 0;
    uint32_t firmware_version = 0;
    uint32_t build_number = 0;
    memcpy(&cnt, &header[0x18], sizeof(cnt));
    memcpy(&pup_version, &header[8], sizeof(pup_version));
    memcpy(&firmware_version, &header[0x10], sizeof(firmware_version));
    memcpy(&build_number, &header[0x14], sizeof(build_number));

    const uint64_t max_records = (file_size - SCEUF_HEADER_SIZE) / SCEUF_FILEREC_SIZE;
    if (cnt == 0 || cnt > max_records) {
        LOG_ERROR("Invalid PUP file table: {} entries (maximum {})", cnt, max_records);
        return false;
    }

    LOG_INFO("PUP Version: 0x{:0}", pup_version);
    LOG_INFO("Firmware Version: 0x{:X}", firmware_version);
    LOG_INFO("Build Number: {:0}", build_number);
    LOG_INFO("Number Of Files: {}", cnt);

    std::vector<char> buffer(COPY_BUFFER_SIZE);
    for (uint32_t x = 0; x < cnt; x++) {
        const uint64_t record_offset = SCEUF_HEADER_SIZE + static_cast<uint64_t>(x) * SCEUF_FILEREC_SIZE;
        char rec[SCEUF_FILEREC_SIZE];
        if (fseek(infile, static_cast<long>(record_offset), SEEK_SET) != 0
                || fread(rec, 1, sizeof(rec), infile) != sizeof(rec)) {
            LOG_ERROR("Unable to read PUP file record {}", x);
            return false;
        }

        uint64_t filetype = 0;
        uint64_t offset = 0;
        uint64_t length = 0;
        memcpy(&filetype, &rec[0], sizeof(filetype));
        memcpy(&offset, &rec[8], sizeof(offset));
        memcpy(&length, &rec[16], sizeof(length));

        if (offset > file_size || length > file_size - offset || length == 0) {
            LOG_ERROR("Invalid PUP entry bounds at record {}", x);
            return false;
        }

        std::string filename;
        if (PUP_TYPES.contains(filetype)) {
            filename = PUP_TYPES.at(filetype);
        } else {
            if (length < HEADER_LENGTH) {
                LOG_ERROR("Unknown PUP entry {} is too short to identify", x);
                return false;
            }
            char sce_header[HEADER_LENGTH];
            if (fseek(infile, static_cast<long>(offset), SEEK_SET) != 0
                    || fread(sce_header, 1, sizeof(sce_header), infile) != sizeof(sce_header)) {
                LOG_ERROR("Unable to read PUP entry header {}", x);
                return false;
            }
            filename = make_filename(reinterpret_cast<unsigned char *>(sce_header), filetype);
        }

        fs::ofstream outfile(output / filename, std::ios::binary | std::ios::trunc);
        if (!outfile.is_open()) {
            LOG_ERROR("Unable to create extracted PUP entry: {}", output / filename);
            return false;
        }
        if (fseek(infile, static_cast<long>(offset), SEEK_SET) != 0) {
            LOG_ERROR("Unable to seek to PUP entry {}", x);
            return false;
        }

        uint64_t remaining = length;
        while (remaining > 0) {
            const size_t chunk = static_cast<size_t>(std::min<uint64_t>(remaining, buffer.size()));
            if (fread(buffer.data(), 1, chunk, infile) != chunk) {
                LOG_ERROR("Unexpected end of PUP entry {}", x);
                return false;
            }
            outfile.write(buffer.data(), static_cast<std::streamsize>(chunk));
            if (!outfile) {
                LOG_ERROR("Failed writing extracted PUP entry {}", x);
                return false;
            }
            remaining -= chunk;
        }
        outfile.close();
        if (!outfile) {
            LOG_ERROR("Failed to close extracted PUP entry {}", x);
            return false;
        }
    }

    return true;
}

static void decrypt_segments(std::ifstream &infile, const fs::path &outdir, const fs::path &filename, KeyStore &SCE_KEYS) {
    char sceheaderbuffer[SceHeader::Size];
    infile.read(sceheaderbuffer, SceHeader::Size);
    const SceHeader sce_hdr = SceHeader(sceheaderbuffer);

    const auto sysver = std::get<0>(get_key_type(infile, sce_hdr));
    const SelfType selftype = std::get<1>(get_key_type(infile, sce_hdr));

    EVP_CIPHER_CTX *cipher_ctx = EVP_CIPHER_CTX_new();
    EVP_CIPHER *cipher = EVP_CIPHER_fetch(nullptr, "AES-128-CTR", nullptr);
    int dec_len = 0;

    const auto scesegs = get_segments(infile, sce_hdr, SCE_KEYS, sysver, selftype);
    for (const auto &sceseg : scesegs) {
        fs::ofstream outfile(outdir / fs_utils::path_concat(filename, ".seg02"), std::ios::binary);
        infile.seekg(sceseg.offset);
        std::vector<unsigned char> encrypted_data(sceseg.size);
        infile.read((char *)&encrypted_data[0], sceseg.size);

        std::vector<unsigned char> decrypted_data(sceseg.size);
        EVP_DecryptInit_ex(cipher_ctx, cipher, nullptr, reinterpret_cast<const unsigned char *>(sceseg.key.c_str()), reinterpret_cast<const unsigned char *>(sceseg.iv.c_str()));
        EVP_CIPHER_CTX_set_padding(cipher_ctx, 0);
        EVP_DecryptUpdate(cipher_ctx, decrypted_data.data(), &dec_len, encrypted_data.data(), sceseg.size);
        EVP_DecryptFinal_ex(cipher_ctx, decrypted_data.data() + dec_len, &dec_len);

        if (sceseg.compressed) {
            const std::string decompressed_data = decompress_segments(decrypted_data, sceseg.size);
            outfile.write(decompressed_data.c_str(), decompressed_data.size());
        } else {
            outfile.write((char *)&decrypted_data[0], sceseg.size);
        }
        outfile.close();
    }

    EVP_CIPHER_CTX_free(cipher_ctx);
    EVP_CIPHER_free(cipher);
};

static void join_files(const fs::path &path, const std::string &filename, const fs::path &output) {
    std::vector<fs::path> files;

    for (auto &p : fs::directory_iterator(path)) {
        if (p.path().filename().string().substr(0, 4) == filename) {
            files.push_back(p.path());
        }
    }

    std::sort(files.begin(), files.end());

    fs::ofstream fileout(output, std::ios::binary);
    for (const auto &file : files) {
        fs::ifstream filein(file, std::ios::binary);
        std::vector<char> buffer(fs::file_size(file));
        filein.read(&buffer[0], fs::file_size(file));
        fileout.write(&buffer[0], fs::file_size(file));
        filein.close();
        fs::remove(file);
    }
    fileout.close();
}

static void decrypt_pup_packages(const fs::path &src, const fs::path &dest, KeyStore &SCE_KEYS) {
    std::vector<fs::path> pkgfiles;

    for (const auto &p : fs::directory_iterator(src)) {
        if (p.path().filename().extension().string() == ".pkg")
            pkgfiles.push_back(p.path().filename());
    }

    for (const auto &filename : pkgfiles) {
        const fs::path &filepath = src / filename;
        fs::ifstream infile(filepath, std::ios::binary);
        decrypt_segments(infile, dest, filename, SCE_KEYS);
        infile.close();
    }

    join_files(dest, "os0-", dest / "os0.img");
    join_files(dest, "vs0-", dest / "vs0.img");
    join_files(dest, "sa0-", dest / "sa0.img");
}

bool install_pup(const fs::path &pref_path, const fs::path &pup_path, const std::function<void(uint32_t)> &progress_callback) {
    const fs::path pup_dec_root = pref_path / "PUP_DEC";
    const fs::path pup_dest = pup_dec_root / "PUP";
    const fs::path pup_dec = pup_dec_root / "PUP_dec";
    const fs::path stage_path = pup_dec_root / "install_stage";
    const fs::path backup_path = pup_dec_root / "previous";
    const auto report_progress = [&](uint32_t value) {
        if (progress_callback) progress_callback(value);
    };

    std::array<bool, 3> old_moved{false, false, false};
    std::array<bool, 3> new_moved{false, false, false};
    const std::array<std::string, 3> partitions{"os0", "vs0", "sa0"};

    try {
        if (!fs::is_regular_file(pup_path)) {
            LOG_ERROR("Firmware package does not exist or is not a regular file: {}", pup_path);
            return false;
        }
        if (fs::exists(pup_dec_root))
            fs::remove_all(pup_dec_root);
        fs::create_directories(pup_dest);
        report_progress(5);

        LOG_INFO("Extracting {} to {}", pup_path, pup_dec_root);
        if (!extract_pup_files(pup_path, pup_dest)) {
            fs::remove_all(pup_dec_root);
            return false;
        }

        fs::create_directories(pup_dec);
        KeyStore SCE_KEYS;
        register_keys(SCE_KEYS, 0);
        report_progress(30);
        decrypt_pup_packages(pup_dest, pup_dec, SCE_KEYS);
        report_progress(65);

        const auto has_image = [&](const std::string &name) {
            const fs::path image = pup_dec / (name + ".img");
            return fs::is_regular_file(image) && fs::file_size(image) > 0;
        };
        if (!has_image("os0") || !has_image("vs0")) {
            LOG_ERROR("Firmware package did not produce both os0.img and vs0.img");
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
        LOG_ERROR("Firmware installation failed: {}", error.what());
    } catch (...) {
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

