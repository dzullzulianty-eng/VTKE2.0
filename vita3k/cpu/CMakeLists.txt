set(SOURCE_LIST
include/cpu/arm.h
include/cpu/state.h
include/cpu/common.h
include/cpu/impl/dynarmic_cpu.h
include/cpu/disasm/functions.h
include/cpu/disasm/state.h

src/arm.cpp
src/disasm.cpp
src/cpu.cpp
src/dynarmic_cpu.cpp
)

add_library(
cpu
STATIC
${SOURCE_LIST}
)

source_group(TREE ${CMAKE_CURRENT_SOURCE_DIR} FILES ${SOURCE_LIST})

target_include_directories(cpu PUBLIC include)
target_link_libraries(cpu PUBLIC mem util)
target_link_libraries(cpu PRIVATE dynarmic capstone merry::mcl)

# Exercise the small instruction encoders independently of the JIT backend.
if(NOT ANDROID)
    add_executable(cpu-arm-tests
        tests/arm_tests.cpp
    )
    target_include_directories(cpu-arm-tests PRIVATE include)
    target_link_libraries(cpu-arm-tests PRIVATE cpu googletest)
    add_test(NAME cpu-arm COMMAND cpu-arm-tests)
endif()
