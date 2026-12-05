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

#include <compat/types.h>

#include <cstdint>
#include <ctime>
#include <map>
#include <string>

namespace compat {

struct Compatibility {
    std::uint32_t issue_id = 0;
    CompatibilityState state = UNKNOWN;
    std::time_t updated_at = 0;
};

// Backend-neutral compatibility database state. ImGui colors and presentation
// details are deliberately owned by the GUI layer, not by this data model.
struct CompatState {
    bool compat_db_loaded = false;
    std::string db_updated_at;
    std::uint32_t db_issue_count = 0;
    std::map<std::string, Compatibility> app_compat_db;
};

} // namespace compat
