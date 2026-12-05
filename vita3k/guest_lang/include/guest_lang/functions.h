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

#include <guest_lang/state.h>

#include <cstddef>
#include <cstdint>

namespace guest_lang {

// Reset guest-visible localized strings to their English defaults and apply the
// guest dialog / IME strings found in the supplied Vita3K language XML document.
// Returns false for an empty or malformed document; defaults remain available.
bool load(DialogLangState &dialog, ImeLangState &ime, const std::uint8_t *xml_data, std::size_t xml_size);

} // namespace guest_lang
