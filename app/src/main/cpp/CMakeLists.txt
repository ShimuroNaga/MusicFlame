cmake_minimum_required(VERSION 3.22.1)
project(mfqjs C)
include(FetchContent)
# QuickJS-ng (MIT): se compila desde el código fuente, sin binarios ajenos.
FetchContent_Declare(quickjs GIT_REPOSITORY https://github.com/quickjs-ng/quickjs.git GIT_TAG v0.14.0 GIT_SHALLOW TRUE)
FetchContent_MakeAvailable(quickjs)
# Android solo extrae archivos lib*.so: el ejecutable se llama libqjs.so
set_target_properties(qjs_exe PROPERTIES PREFIX "lib" OUTPUT_NAME "qjs" SUFFIX ".so"
    RUNTIME_OUTPUT_DIRECTORY "${CMAKE_LIBRARY_OUTPUT_DIRECTORY}")

# MP3: LAME 3.100 (LGPL, código en lame/) en su propia librería compartida.
file(GLOB LAME_SOURCES "${CMAKE_CURRENT_SOURCE_DIR}/lame/*.c")
add_library(mfmp3 SHARED mp3_jni.c ${LAME_SOURCES})
target_include_directories(mfmp3 PRIVATE lame)
target_compile_definitions(mfmp3 PRIVATE HAVE_CONFIG_H)
target_compile_options(mfmp3 PRIVATE -O2 -w)
target_link_libraries(mfmp3 m)
target_link_options(mfmp3 PRIVATE -Wl,-z,max-page-size=16384)
