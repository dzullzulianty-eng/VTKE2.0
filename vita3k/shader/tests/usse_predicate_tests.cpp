// Vita3K emulator project
// Copyright (C) 2026 Vita3K team
//
// This program is free software; you can redistribute it and/or modify
// it under the terms of the GNU General Public License as published by
// the Free Software Foundation; either version 2 of the License, or
// (at your option) any later version.

#include <shader/usse_disasm.h>
#include <shader/usse_types.h>

#include <gtest/gtest.h>

using namespace shader::usse;

TEST(USSEPredicate, negativeP2SurvivesVectorPredicateConversion) {
    EXPECT_EQ(ext_vec_predicate_to_ext(ExtVecPredicate::NEGP2), ExtPredicate::NEGP2);
    EXPECT_STREQ(disasm::e_predicate_str(ExtPredicate::NEGP2), "!p2 ");
}

TEST(USSEPredicate, reservedThreeBitPNEncodingIsUnchanged) {
    EXPECT_EQ(static_cast<uint8_t>(ExtPredicate::PN), 7U);
    EXPECT_EQ(static_cast<uint8_t>(ExtPredicate::NEGP2), 8U);
    EXPECT_EQ(ext_vec_predicate_to_ext(ExtVecPredicate::PN), ExtPredicate::PN);
}

TEST(USSEPredicate, negativeP0AndP1MappingsRemainStable) {
    EXPECT_EQ(ext_vec_predicate_to_ext(ExtVecPredicate::NEGP0), ExtPredicate::NEGP0);
    EXPECT_EQ(ext_vec_predicate_to_ext(ExtVecPredicate::NEGP1), ExtPredicate::NEGP1);
    EXPECT_STREQ(disasm::e_predicate_str(ExtPredicate::NEGP0), "!p0 ");
    EXPECT_STREQ(disasm::e_predicate_str(ExtPredicate::NEGP1), "!p1 ");
}
