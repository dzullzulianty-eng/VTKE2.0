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

#include <config/state.h>

#include <compat/functions.h>

#include <emuenv/state.h>
#include <util/fs.h>
#include <util/log.h>
#include <util/net_utils.h>

#include <pugixml.hpp>

#include <utility>

namespace {

enum class LabelIdState : std::uint32_t {
    Nothing = 1260231569, // 0x4b1d9b91
    Bootable = 1344750319, // 0x502742ef
    Intro = 1260231381, // 0x4B9F5E5D
    Menu = 1344751053, // 0x4F1B9135
    Ingame_Less = 1344752299, // 0x4F7B6B3B
    Ingame_More = 1260231985, // 0x4B2A9819
    Playable = 920344019, // 0x36db55d3
};

constexpr std::uint32_t COMPAT_DB_VERSION = 1;
const std::string LATEST_LINK = "https://api.github.com/repos/Vita3K/compatibility/releases/latest";
const std::string APP_COMPAT_DB_LINK = "https://github.com/Vita3K/compatibility/releases/download/compat_db/app_compat_db.xml";

compat::CompatibilityState get_compatibility_state(const pugi::xml_node labels) {
    auto state = compat::CompatibilityState::UNKNOWN;
    for (const auto &label : labels) {
        switch (static_cast<LabelIdState>(label.text().as_uint())) {
        case LabelIdState::Nothing: state = compat::CompatibilityState::NOTHING; break;
        case LabelIdState::Bootable: state = compat::CompatibilityState::BOOTABLE; break;
        case LabelIdState::Intro: state = compat::CompatibilityState::INTRO; break;
        case LabelIdState::Menu: state = compat::CompatibilityState::MENU; break;
        case LabelIdState::Ingame_Less: state = compat::CompatibilityState::INGAME_LESS; break;
        case LabelIdState::Ingame_More: state = compat::CompatibilityState::INGAME_MORE; break;
        case LabelIdState::Playable: state = compat::CompatibilityState::PLAYABLE; break;
        default: break;
        }
    }
    return state;
}

} // namespace

namespace compat {

bool load_app_compat_db(CompatState &state, EmuEnvState &emuenv) {
    const auto app_compat_db_path = emuenv.cache_path / "app_compat_db.xml";
    if (!fs::exists(app_compat_db_path)) {
        LOG_WARN("Compatibility database not found at {}.", app_compat_db_path);
        state.compat_db_loaded = false;
        return false;
    }

    pugi::xml_document doc;
    const pugi::xml_parse_result result = doc.load_file(app_compat_db_path.c_str());
    if (!result) {
        LOG_ERROR("Compatibility database {} could not be loaded: {}", app_compat_db_path, result.description());
        state.compat_db_loaded = false;
        return false;
    }

    const auto compatibility = doc.child("compatibility");
    const auto version = compatibility.attribute("version").as_uint();
    if (COMPAT_DB_VERSION != version) {
        LOG_WARN("Compatibility database version {} is outdated, download it again.", version);
        state.compat_db_loaded = false;
        return false;
    }

    // Parse into a temporary map. A malformed or empty database must not destroy
    // the last known-good map already used by the host UI.
    std::map<std::string, Compatibility> parsed_database;
    const auto parsed_issue_count = compatibility.attribute("issue_count").as_uint();
    const auto parsed_updated_at = compatibility.attribute("db_updated_at").as_string();

    for (const auto &app : compatibility) {
        const std::string title_id = app.attribute("title_id").as_string();
        const auto issue_id = app.child("issue_id").text().as_uint();

        if ((title_id.find("PCS") == std::string::npos) && (title_id != "NPXS10007")) {
            LOG_WARN_IF(emuenv.cfg.log_compat_warn, "Title ID {} is invalid. Please check GitHub issue {} and verify it!", title_id, issue_id);
            continue;
        }

        const auto app_state = get_compatibility_state(app.child("labels"));
        const auto updated_at = static_cast<std::time_t>(app.child("updated_at").text().as_llong());

        if (app_state == CompatibilityState::UNKNOWN)
            LOG_WARN_IF(emuenv.cfg.log_compat_warn, "App with Title ID {} has an issue but no status label. Please check GitHub issue {} and request a status label be added.", title_id, issue_id);

        const auto existing = parsed_database.find(title_id);
        if (existing != parsed_database.end()) {
            LOG_WARN_IF(emuenv.cfg.log_compat_warn, "App with Title ID {} already exists in compatibility database. Please check and close GitHub issue {}.", title_id, existing->second.issue_id);
        }

        parsed_database[title_id] = { issue_id, app_state, updated_at };
    }

    if (parsed_database.empty()) {
        LOG_WARN("Compatibility database {} contains no valid application entries.", app_compat_db_path);
        state.compat_db_loaded = false;
        return false;
    }

    state.app_compat_db = std::move(parsed_database);
    state.db_issue_count = parsed_issue_count;
    state.db_updated_at = parsed_updated_at;
    state.compat_db_loaded = true;
    return true;
}

UpdateResult update_app_compat_db(CompatState &state, EmuEnvState &emuenv) {
    UpdateResult update_result;
    const auto app_compat_db_path = emuenv.cache_path / "app_compat_db.xml";

    const auto updated_at = net_utils::get_web_regex_result(
        LATEST_LINK,
        std::regex(R"(Updated at: (\d{2}-\d{2}-\d{4} \d{2}:\d{2}:\d{2}))"));
    if (updated_at.empty()) {
        update_result.message = UpdateMessage::CheckFailed;
        return update_result;
    }

    if (state.db_updated_at == updated_at)
        return update_result;

    const bool compat_db_exist = fs::exists(app_compat_db_path);
    LOG_INFO("Applications compatibility database is {}, attempting to download latest updated at: {}", compat_db_exist ? "outdated" : "missing", updated_at);

    const auto new_app_compat_db_path = emuenv.cache_path / "new_app_compat_db.xml";
    if (!net_utils::download_file(APP_COMPAT_DB_LINK, new_app_compat_db_path.string())) {
        update_result.message = UpdateMessage::DownloadFailed;
        update_result.updated_at = updated_at;
        fs::remove(new_app_compat_db_path);
        return update_result;
    }

    // Keep the same update location/format as the original implementation.
    fs::rename(new_app_compat_db_path, app_compat_db_path);

    const auto old_db_updated_at = state.db_updated_at;
    const auto old_db_issue_count = state.db_issue_count;
    if (!load_app_compat_db(state, emuenv)) {
        update_result.message = UpdateMessage::LoadFailed;
        update_result.updated_at = updated_at;
        state.db_updated_at = old_db_updated_at;
        state.db_issue_count = old_db_issue_count;
        return update_result;
    }

    update_result.database_changed = true;
    update_result.updated_at = state.db_updated_at;
    update_result.previous_updated_at = old_db_updated_at;
    update_result.issue_count_delta = static_cast<std::int32_t>(state.db_issue_count - old_db_issue_count);
    update_result.app_count = state.app_compat_db.size();

    if (compat_db_exist) {
        if (!old_db_updated_at.empty() && update_result.issue_count_delta > 0)
            update_result.message = UpdateMessage::NewAppsListed;
        else
            update_result.message = UpdateMessage::AppsListed;
    } else {
        update_result.message = UpdateMessage::DatabaseDownloaded;
    }

    return update_result;
}

} // namespace compat
