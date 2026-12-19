# SPDX-License-Identifier: GPL-3.0-only
cmake_minimum_required(VERSION 3.18)
project(tecladowhisper CXX C)
# WHISPER_DIR points at the pinned whisper.cpp checkout (see upstream.json).
add_subdirectory(${WHISPER_DIR} whisper-build EXCLUDE_FROM_ALL)
add_library(tecladowhisper SHARED jni.cpp)
target_link_libraries(tecladowhisper PRIVATE whisper)
