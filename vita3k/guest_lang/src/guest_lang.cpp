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

#include <guest_lang/functions.h>

#include <algorithm>
#include <iterator>
#include <map>
#include <string>
#include <utility>

#include <pugixml.hpp>

namespace guest_lang {
namespace {

void set_lang_string(std::map<std::string, std::string> &destination, const pugi::xml_node source) {
    if (source.empty())
        return;

    for (auto &entry : destination) {
        if (entry.first == "title") {
            if (!source.attribute("name").empty())
                entry.second = source.attribute("name").as_string();
        } else {
            const auto id = entry.first.c_str();
            const auto child = source.child(id);
            if (!child.empty())
                entry.second = child.text().as_string();
        }
    }
}

} // namespace

bool load(DialogLangState &dialog, ImeLangState &ime, const std::uint8_t *xml_data, const std::size_t xml_size) {
    // Always start from valid defaults, including when the XML cannot be parsed.
    dialog = {};
    ime = {};

    if (xml_data == nullptr || xml_size == 0)
        return false;

    pugi::xml_document document;
    const auto parse_result = document.load_buffer(xml_data, xml_size, pugi::parse_default, pugi::encoding_utf8);
    if (!parse_result)
        return false;

    const auto lang = document.child("lang");
    if (lang.empty())
        return false;

    // Common labels are shared by guest-visible common dialogs and their host presentation.
    set_lang_string(dialog.common, lang.child("common"));

    // Guest-visible Trophy and Save Data dialog strings.
    const auto dialog_node = lang.child("dialog");
    if (!dialog_node.empty()) {
        set_lang_string(dialog.trophy, dialog_node.child("trophy"));

        const auto save_data = dialog_node.child("save_data");
        if (!save_data.empty()) {
            set_lang_string(dialog.save_data.deleting, save_data.child("delete"));
            set_lang_string(dialog.save_data.info, save_data.child("info"));
            set_lang_string(dialog.save_data.load, save_data.child("load"));
            set_lang_string(dialog.save_data.save, save_data.child("save"));
        }
    }

    // Guest Common Dialog message strings.
    set_lang_string(dialog.message, lang.child("message"));

    // The IME language list is consumed by the host keyboard presentation,
    // but its selected language values are part of the guest IME state.
    const auto keyboards = lang.child("settings").child("language").child("input_language").child("keyboards");
    const auto ime_languages = keyboards.child("ime_languages");
    if (!ime_languages.empty()) {
        ime.ime_keyboards.clear();
        for (const auto language : ime_languages) {
            ime.ime_keyboards.emplace_back(
                static_cast<SceImeLanguage>(language.attribute("id").as_ullong()),
                language.text().as_string());
        }
    }

    return true;
}

} // namespace guest_lang
