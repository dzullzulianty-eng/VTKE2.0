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

#pragma once

#include <compat/state.h>
#include <emuenv/state.h>

#include <cstddef>
#include <cstdint>
#include <string>

namespace compat {

enum class UpdateMessage {
    None,
    CheckFailed,
    DownloadFailed,
    LoadFailed,
    NewAppsListed,
    AppsListed,
    DatabaseDownloaded,
};

// Result data for a host/UI layer to present. The compatibility engine itself
// never writes GUI state, translated strings, or ImGui notification widgets.
struct UpdateResult {
    UpdateMessage message = UpdateMessage::None;
    bool database_changed = false;
    std::string updated_at;
    std::string previous_updated_at;
    std::int32_t issue_count_delta = 0;
    std::size_t app_count = 0;
};

bool load_app_compat_db(CompatState &state, EmuEnvState &emuenv);
UpdateResult update_app_compat_db(CompatState &state, EmuEnvState &emuenv);

} // namespace compat
