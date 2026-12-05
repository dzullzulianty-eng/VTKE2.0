add_library(
	emuenv
	STATIC
	src/emuenv.cpp)

target_include_directories(emuenv INTERFACE include)
target_link_libraries(emuenv PUBLIC mem)
# EmuEnvState owns runtime state types. App bootstrap and frontend localization are
# host responsibilities and must not be part of this runtime-state target's link closure.
target_link_libraries(emuenv PRIVATE audio config ctrl dialog display ime io kernel miniz motion net ngs nids np regmgr renderer touch gdbstub codec sfo http)
