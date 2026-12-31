cmake_minimum_required(VERSION 3.22.1)
project(lutraw CXX)

set(CMAKE_CXX_STANDARD 11)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

# LibRaw 0.21.4 源码（已裁剪掉文档/示例/编解码器插件，仅保留库本体）
file(GLOB_RECURSE LIBRAW_SOURCES
        "${CMAKE_CURRENT_SOURCE_DIR}/libraw/src/*.cpp")
# *_ph.cpp 是「不含后处理」的占位实现，与正式实现符号冲突，必须排除
list(FILTER LIBRAW_SOURCES EXCLUDE REGEX "_ph\\.cpp$")

add_library(lutraw SHARED
        native_raw.cpp
        ${LIBRAW_SOURCES})

target_include_directories(lutraw PRIVATE
        "${CMAKE_CURRENT_SOURCE_DIR}"
        "${CMAKE_CURRENT_SOURCE_DIR}/libraw")

target_compile_definitions(lutraw PRIVATE
        LIBRAW_NOTHREADS
        USE_ZLIB)

target_compile_options(lutraw PRIVATE
        -O2
        -w
        -fexceptions)

find_library(ZLIB_LIB z)
target_link_libraries(lutraw
        ${ZLIB_LIB}
        jnigraphics)
