add_library(
    ime
    INTERFACE
)

target_include_directories(ime INTERFACE include)
target_link_libraries(ime INTERFACE guest_lang)
