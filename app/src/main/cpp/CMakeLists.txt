cmake_minimum_required(VERSION 3.22.1)
project(abesrgan LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

# Locate ncnn SDK (passed from Gradle via -Dncnn_DIR=...)
if(NOT DEFINED ncnn_DIR)
    set(ncnn_DIR "${CMAKE_SOURCE_DIR}/../../../../ncnn-sdk/ncnn-20240820-android-vulkan/arm64-v8a/lib/cmake/ncnn")
endif()

find_package(ncnn REQUIRED)

add_library(abesrgan SHARED
    abesrgan_jni.cpp
)

target_link_libraries(abesrgan
    ncnn
    jnigraphics
    android
    log
    vulkan
)
