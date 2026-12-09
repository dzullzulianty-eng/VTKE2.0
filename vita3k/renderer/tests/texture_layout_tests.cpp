// Vita3K emulator project
// Copyright (C) 2026 Vita3K team
//
// This program is free software; you can redistribute it and/or modify
// it under the terms of the GNU General Public License as published by
// the Free Software Foundation; either version 2 of the License, or
// (at your option) any later version.

#include <renderer/functions.h>

#include <gtest/gtest.h>

#include <cstdint>
#include <vector>

namespace {
void write_nibble(std::vector<uint8_t> &bytes, uint32_t index, uint8_t value) {
    const uint8_t shift = static_cast<uint8_t>((index & 1U) * 4U);
    uint8_t &packed = bytes[index >> 1];
    packed = static_cast<uint8_t>((packed & ~(0xFU << shift)) | ((value & 0xFU) << shift));
}

uint8_t read_nibble(const std::vector<uint8_t> &bytes, uint32_t index) {
    return static_cast<uint8_t>((bytes[index >> 1] >> ((index & 1U) * 4U)) & 0xFU);
}
} // namespace

TEST(TextureLayout, swizzledFourBitTextureUnscramblesMortonOrder) {
    constexpr uint16_t width = 4;
    constexpr uint16_t height = 4;
    constexpr uint32_t count = width * height;
    std::vector<uint8_t> source((count + 1) / 2);
    std::vector<uint8_t> destination((count + 1) / 2);

    for (uint16_t y = 0; y < height; y++) {
        for (uint16_t x = 0; x < width; x++) {
            const uint32_t source_index = renderer::texture::encode_morton(x, y, width, height);
            write_nibble(source, source_index, static_cast<uint8_t>((y * width + x) & 0xFU));
        }
    }

    renderer::texture::swizzled_texture_to_linear_texture(destination.data(), source.data(), width, height, 4);

    for (uint32_t i = 0; i < count; i++)
        EXPECT_EQ(read_nibble(destination, i), (i & 0xFU));
}

TEST(TextureLayout, tiledFourBitTextureUnscramblesAcrossTileBoundary) {
    constexpr uint16_t width = 33;
    constexpr uint16_t height = 2;
    constexpr uint32_t tile_storage_pixels = 2 * 1024;
    std::vector<uint8_t> source(tile_storage_pixels / 2);
    std::vector<uint8_t> destination((static_cast<uint32_t>(width) * height + 1) / 2);

    for (uint16_t y = 0; y < height; y++) {
        for (uint16_t x = 0; x < width; x++) {
            const uint32_t tile_index = (x >> 5) + 2U * (y >> 5);
            const uint32_t in_tile = (x & 31U) | ((y & 31U) << 5);
            const uint32_t source_index = (tile_index << 10) | in_tile;
            write_nibble(source, source_index, static_cast<uint8_t>((y * width + x) & 0xFU));
        }
    }

    renderer::texture::tiled_texture_to_linear_texture(destination.data(), source.data(), width, height, 4);

    for (uint32_t i = 0; i < static_cast<uint32_t>(width) * height; i++)
        EXPECT_EQ(read_nibble(destination, i), (i & 0xFU));
}
