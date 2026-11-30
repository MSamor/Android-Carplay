cmake_minimum_required(VERSION 3.22.1)
project(andplay_adb_pairing LANGUAGES CXX)

find_package(boringssl REQUIRED CONFIG)
add_library(andplay_adb_pairing SHARED adb_pairing.cpp)
target_compile_features(andplay_adb_pairing PRIVATE cxx_std_17)
target_compile_definitions(andplay_adb_pairing PRIVATE NO_DEBUG_LOG)
target_link_libraries(andplay_adb_pairing PRIVATE boringssl::crypto_static log)
