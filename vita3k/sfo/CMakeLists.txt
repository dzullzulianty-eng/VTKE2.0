# PlayStation SFO metadata parser shared by the guest runtime and host tools.
# Keep this target independent from package installers and host file dialogs.
add_library(
    sfo
    STATIC
    ../packages/src/sfo.cpp
    ../packages/include/packages/sfo.h
)

target_include_directories(sfo PUBLIC
    ${CMAKE_CURRENT_SOURCE_DIR}/../packages/include
    ${CMAKE_CURRENT_SOURCE_DIR}/../io/include
    ${CMAKE_CURRENT_SOURCE_DIR}/../util/include
    ${Boost_INCLUDE_DIRS}
)

target_link_libraries(sfo PUBLIC fmt)
