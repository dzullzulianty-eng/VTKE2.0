add_library(compat_types INTERFACE)
target_include_directories(compat_types INTERFACE include)

add_library(
    compat
    STATIC
    include/compat/types.h
    include/compat/state.h
    include/compat/functions.h
    src/compat.cpp
)

target_include_directories(compat PUBLIC include)
target_link_libraries(compat PUBLIC compat_types emuenv)
target_link_libraries(compat PRIVATE config pugixml::pugixml util)
