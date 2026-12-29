cmake_minimum_required(VERSION 3.22)

# A model computes for seconds over a sentence even when it is built for speed, so it always is.
set(CMAKE_BUILD_TYPE Release CACHE STRING "" FORCE)

project(airmesh_llm LANGUAGES C CXX)

if(NOT LLAMA_DIR OR NOT EXISTS "${LLAMA_DIR}/include/llama.h")
    message(FATAL_ERROR "LLAMA_DIR has to be where the sources of llama.cpp are, see llm/build.gradle.kts")
endif()

# The steps that ARM processors with 64 bits have taken since the first of them, and what the compiler
# is told for each. A library that is built for one of them has its name at the end of its own, and only
# a processor that has got that far may load it. The names and what they stand for are those of
# Processor.kt, where a phone is asked how far its processor has got.
set(AIRMESH_STEPS dot mm)
set(AIRMESH_ARM_dot "armv8.2-a+dotprod+fp16")
set(AIRMESH_ARM_mm "armv8.2-a+dotprod+fp16+i8mm")
set(AIRMESH_STEP "" CACHE STRING "The step of ARM processors that the library is for. None for all of them")
if(AIRMESH_STEP AND NOT AIRMESH_STEP IN_LIST AIRMESH_STEPS)
    message(FATAL_ERROR "AIRMESH_STEP is one of ${AIRMESH_STEPS} and not ${AIRMESH_STEP}")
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
    # phone of its kind is certain to have is used, unless AIRMESH_STEP says what more there is.
    set(GGML_NATIVE OFF CACHE BOOL "" FORCE)
    if(ANDROID_ABI STREQUAL "armeabi-v7a")
        # Its fast matrix code needs half-precision arithmetic that 32-bit ARM does not have.
        set(GGML_LLAMAFILE OFF CACHE BOOL "" FORCE)
    endif()
endif()
if(AIRMESH_STEP)
    set(GGML_NATIVE OFF CACHE BOOL "" FORCE)
    set(GGML_CPU_ARM_ARCH "${AIRMESH_ARM_${AIRMESH_STEP}}" CACHE STRING "" FORCE)
endif()

add_subdirectory("${LLAMA_DIR}" llama EXCLUDE_FROM_ALL)

add_library(airmesh_llm SHARED airmesh_llm.cpp)
if(AIRMESH_STEP)
    set_target_properties(airmesh_llm PROPERTIES OUTPUT_NAME "airmesh_llm_${AIRMESH_STEP}")
endif()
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

# The same as a program, to try what was built where there is no Android. Nothing asks for it but
# whoever wants to try.
add_executable(airmesh_try EXCLUDE_FROM_ALL airmesh_try.cpp)
target_link_libraries(airmesh_try PRIVATE llama)
target_link_options(airmesh_try PRIVATE -Wl,--gc-sections)
set_target_properties(airmesh_try PROPERTIES RUNTIME_OUTPUT_DIRECTORY "${CMAKE_CURRENT_BINARY_DIR}")
if(AIRMESH_STEP)
    set_target_properties(airmesh_try PROPERTIES OUTPUT_NAME "airmesh_try_${AIRMESH_STEP}")
endif()
if(ANDROID)
    # Without Android around it there is nothing to find other libraries in.
    target_link_options(airmesh_try PRIVATE -static -s)
endif()

# Phones with 64 bits get the library more than once: the one above, which runs on all of them, and one
# for each step, with which a model is computed in a fraction of the time. Each of those is this whole
# project again and lands next to the one above.
if(ANDROID AND ANDROID_ABI STREQUAL "arm64-v8a" AND NOT AIRMESH_STEP)
    include(ExternalProject)
    foreach(step IN LISTS AIRMESH_STEPS)
        ExternalProject_Add(airmesh_llm_${step}
            SOURCE_DIR "${CMAKE_CURRENT_SOURCE_DIR}"
            BINARY_DIR "${CMAKE_CURRENT_BINARY_DIR}/${step}"
            CMAKE_GENERATOR "${CMAKE_GENERATOR}"
            CMAKE_ARGS
                "-DCMAKE_TOOLCHAIN_FILE=${CMAKE_TOOLCHAIN_FILE}"
                "-DCMAKE_MAKE_PROGRAM=${CMAKE_MAKE_PROGRAM}"
                "-DANDROID_ABI=${ANDROID_ABI}"
                "-DANDROID_PLATFORM=${ANDROID_PLATFORM}"
                "-DANDROID_STL=${ANDROID_STL}"
                "-DCMAKE_LIBRARY_OUTPUT_DIRECTORY=${CMAKE_LIBRARY_OUTPUT_DIRECTORY}"
                "-DLLAMA_DIR=${LLAMA_DIR}"
                "-DAIRMESH_STEP=${step}"
            BUILD_COMMAND "${CMAKE_COMMAND}" --build <BINARY_DIR> --target airmesh_llm
            BUILD_ALWAYS ON
            # One after the other, each with all the cores.
            USES_TERMINAL_BUILD ON
            INSTALL_COMMAND ""
            BUILD_BYPRODUCTS "${CMAKE_LIBRARY_OUTPUT_DIRECTORY}/libairmesh_llm_${step}.so")
        add_dependencies(airmesh_llm airmesh_llm_${step})
    endforeach()
endif()
