
cmake_minimum_required(VERSION 3.22.1)
project(abesrgan LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

# Select NCNN package according to Android ABI
if(NOT DEFINED ncnn_DIR)
    if(ANDROID_ABI)
        set(NCNN_ABI_DIR "${ANDROID_ABI}")
    else()
        set(NCNN_ABI_DIR "arm64-v8a")
    endif()

    set(ncnn_DIR
        "${CMAKE_SOURCE_DIR}/../../../../ncnn-sdk/ncnn-20240820-android-vulkan/${NCNN_ABI_DIR}/lib/cmake/ncnn"
    )
endif()

# Verify the NCNN package exists
if(NOT EXISTS "${ncnn_DIR}/ncnnConfig.cmake")
    message(FATAL_ERROR
        "NCNN package not found for ABI ${ANDROID_ABI}: ${ncnn_DIR}"
    )
endif()

find_package(ncnn REQUIRED)

# Allow exceptions and RTTI in JNI code
set_property(TARGET ncnn PROPERTY INTERFACE_COMPILE_OPTIONS "")

add_library(abesrgan SHARED
    abesrgan_jni.cpp
)

target_compile_options(abesrgan PRIVATE
    -fexceptions
    -frtti
)

target_link_libraries(abesrgan
    ncnn
    jnigraphics
    android
    log
    vulkan
)
