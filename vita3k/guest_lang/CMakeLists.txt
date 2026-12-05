add_library(
    guest_lang
    STATIC
    include/guest_lang/state.h
    include/guest_lang/functions.h
    src/guest_lang.cpp
)

target_include_directories(guest_lang PUBLIC include ${CMAKE_CURRENT_SOURCE_DIR}/../ime/include)
target_link_libraries(guest_lang PRIVATE pugixml::pugixml)
