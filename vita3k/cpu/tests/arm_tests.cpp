// Vita3K emulator project
// Copyright (C) 2026 Vita3K team
//
// This program is free software; you can redistribute it and/or modify
// it under the terms of the GNU General Public License as published by
// the Free Software Foundation; either version 2 of the License, or
// (at your option) any later version.

#include <cpu/arm.h>

#include <gtest/gtest.h>

TEST(ThumbBlxEncoding, zeroDisplacementSetsBothJBits) {
    EXPECT_EQ(arm::encode_thumb_inst(arm::Instruction::BLX, 0, 0), 0xF000E800U);
}

TEST(ThumbBlxEncoding, positiveDisplacementPreservesLowImmediateBits) {
    EXPECT_EQ(arm::encode_thumb_inst(arm::Instruction::BLX, 4, 0), 0xF000E802U);
}

TEST(ThumbBlxEncoding, negativeDisplacementIsSignExtended) {
    EXPECT_EQ(arm::encode_thumb_inst(arm::Instruction::BLX, 0xFFFFFFFCU, 0), 0xF7FFEFFEU);
}

TEST(ThumbBlxEncoding, reconstructsI1AndI2AsSingleBits) {
    EXPECT_EQ(arm::encode_thumb_inst(arm::Instruction::BLX, 0x00400000U, 0), 0xF000E000U);
    EXPECT_EQ(arm::encode_thumb_inst(arm::Instruction::BLX, 0x00800000U, 0), 0xF000C800U);
}

TEST(ThumbBlxEncoding, encodesSignBitInFirstHalfword) {
    EXPECT_EQ(arm::encode_thumb_inst(arm::Instruction::BLX, 0x01000000U, 0), 0xF400C000U);
}

TEST(ThumbReturnTrampoline, onlyTheSyntheticWfiReturnsFromKernelCalls) {
    constexpr uint32_t return_pc = 0x1001U;
    EXPECT_TRUE(arm::is_thumb_return_trampoline_wfi(0x1002U, return_pc, true));
    EXPECT_FALSE(arm::is_thumb_return_trampoline_wfi(0x2002U, return_pc, true));
    EXPECT_FALSE(arm::is_thumb_return_trampoline_wfi(0x1002U, return_pc, false));
    EXPECT_FALSE(arm::is_thumb_return_trampoline_wfi(0x1002U, 0x1000U, true));
}
