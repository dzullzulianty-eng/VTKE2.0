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

// Kept separate from the full IME ABI structures so guest-language resources
// can use language identifiers without pulling in memory/ABI implementation types.
enum SceImeLanguage {
    SCE_IME_LANGUAGE_DANISH = 0x00000001ULL,
    SCE_IME_LANGUAGE_GERMAN = 0x00000002ULL,
    SCE_IME_LANGUAGE_ENGLISH_US = 0x00000004ULL,
    SCE_IME_LANGUAGE_SPANISH = 0x00000008ULL,
    SCE_IME_LANGUAGE_FRENCH = 0x00000010ULL,
    SCE_IME_LANGUAGE_ITALIAN = 0x00000020ULL,
    SCE_IME_LANGUAGE_DUTCH = 0x00000040ULL,
    SCE_IME_LANGUAGE_NORWEGIAN = 0x00000080ULL,
    SCE_IME_LANGUAGE_POLISH = 0x00000100ULL,
    SCE_IME_LANGUAGE_PORTUGUESE_PT = 0x00000200ULL,
    SCE_IME_LANGUAGE_RUSSIAN = 0x00000400ULL,
    SCE_IME_LANGUAGE_FINNISH = 0x00000800ULL,
    SCE_IME_LANGUAGE_SWEDISH = 0x00001000ULL,
    SCE_IME_LANGUAGE_JAPANESE = 0x00002000ULL,
    SCE_IME_LANGUAGE_KOREAN = 0x00004000ULL,
    SCE_IME_LANGUAGE_SIMPLIFIED_CHINESE = 0x00008000ULL,
    SCE_IME_LANGUAGE_TRADITIONAL_CHINESE = 0x00010000ULL,
    SCE_IME_LANGUAGE_PORTUGUESE_BR = 0x00020000ULL,
    SCE_IME_LANGUAGE_ENGLISH_GB = 0x00040000ULL,
    SCE_IME_LANGUAGE_TURKISH = 0x00080000ULL
};
