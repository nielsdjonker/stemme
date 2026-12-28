cmake_minimum_required(VERSION 3.22.1)
project(stemme)

set(WHISPER_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
set(WHISPER_BUILD_TESTS    OFF CACHE BOOL "" FORCE)
set(WHISPER_BUILD_SERVER   OFF CACHE BOOL "" FORCE)
set(GGML_OPENMP           OFF CACHE BOOL "" FORCE)

add_subdirectory(../../../../whisper.cpp ${CMAKE_CURRENT_BINARY_DIR}/whisper.cpp EXCLUDE_FROM_ALL)

add_library(stemme_jni SHARED whisper_jni.cpp)
target_link_libraries(stemme_jni whisper android log)
target_compile_options(stemme_jni PRIVATE -O3)
