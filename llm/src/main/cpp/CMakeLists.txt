cmake_minimum_required(VERSION 3.22)

# A model computes for seconds over a sentence even when it is built for speed, so it always is.
set(CMAKE_BUILD_TYPE Release CACHE STRING "" FORCE)

project(airmesh_llm LANGUAGES C CXX)

if(NOT LLAMA_DIR OR NOT EXISTS "${LLAMA_DIR}/include/llama.h")
    message(FATAL_ERROR "LLAMA_DIR has to be where the sources of llama.cpp are, see llm/build.gradle.kts")
endif()

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)
set(CMAKE_C_VISIBILITY_PRESET hidden)
set(CMAKE_CXX_VISIBILITY_PRESET hidden)
set(CMAKE_VISIBILITY_INLINES_HIDDEN ON)
add_compile_options(-ffunction-sections -fdata-sections)

# Only the part that computes, as one library with nothing to load at run time.
set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_COMMON OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_TOOLS OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_SERVER OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_APP OFF CACHE BOOL "" FORCE)
set(LLAMA_OPENSSL OFF CACHE BOOL "" FORCE)
set(LLAMA_ALL_WARNINGS OFF CACHE BOOL "" FORCE)
set(GGML_ALL_WARNINGS OFF CACHE BOOL "" FORCE)
set(GGML_OPENMP OFF CACHE BOOL "" FORCE)
set(GGML_CCACHE OFF CACHE BOOL "" FORCE)
if(ANDROID)
    # A phone must never meet an instruction that its processor does not have, so only what every
    # phone of its kind is certain to have is used.
    set(GGML_NATIVE OFF CACHE BOOL "" FORCE)
    if(ANDROID_ABI STREQUAL "armeabi-v7a")
        # Its fast matrix code needs half-precision arithmetic that 32-bit ARM does not have.
        set(GGML_LLAMAFILE OFF CACHE BOOL "" FORCE)
    endif()
endif()

add_subdirectory("${LLAMA_DIR}" llama EXCLUDE_FROM_ALL)

add_library(airmesh_llm SHARED airmesh_llm.cpp)
target_link_libraries(airmesh_llm PRIVATE llama)
target_link_options(airmesh_llm PRIVATE -Wl,--gc-sections -Wl,--exclude-libs,ALL)

if(ANDROID)
    target_link_libraries(airmesh_llm PRIVATE log)
    # Newer phones load libraries in pages of 16 KB.
    target_link_options(airmesh_llm PRIVATE -Wl,-z,max-page-size=16384)
else()
    find_package(JNI REQUIRED)
    target_include_directories(airmesh_llm PRIVATE ${JNI_INCLUDE_DIRS})
endif()
