cmake_minimum_required(VERSION 3.22.1)
project(mfqjs C)
include(FetchContent)
# QuickJS-ng (MIT): se compila desde el código fuente, sin binarios ajenos.
FetchContent_Declare(quickjs GIT_REPOSITORY https://github.com/quickjs-ng/quickjs.git GIT_TAG v0.14.0 GIT_SHALLOW TRUE)
FetchContent_MakeAvailable(quickjs)
# Android solo extrae archivos lib*.so: el ejecutable se llama libqjs.so
set_target_properties(qjs_exe PROPERTIES PREFIX "lib" OUTPUT_NAME "qjs" SUFFIX ".so"
    RUNTIME_OUTPUT_DIRECTORY "${CMAKE_LIBRARY_OUTPUT_DIRECTORY}")
