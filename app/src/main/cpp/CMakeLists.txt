cmake_minimum_required(VERSION 3.22.1)

project("vocalcore_dsp" LANGUAGES CXX)

find_package(oboe REQUIRED CONFIG)

add_library(
    vocalcore_dsp
    SHARED
    VocalDspModules.cpp
    OboeAudioEngine.cpp
    JniBridge.cpp
)

target_include_directories(
    vocalcore_dsp
    PRIVATE
    ${CMAKE_CURRENT_SOURCE_DIR}
)

target_compile_options(
    vocalcore_dsp
    PRIVATE
    -std=c++17
    -O3
    -ffast-math
    -fno-exceptions
    -fno-rtti
    -Wall
    -Wextra
    -Wno-unused-parameter
)

target_link_libraries(
    vocalcore_dsp
    oboe::oboe
    log
    android
)
