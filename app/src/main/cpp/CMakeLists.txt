cmake_minimum_required(VERSION 3.22.1)
project(lutraw C CXX)

set(CMAKE_CXX_STANDARD 11)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

# ---- libjpeg-turbo 3.0.4（静态库：只编 8bit 基线编解码器本体，关闭 SIMD / 工具 / 共享库）----
# libjpeg-turbo 官方 CMake 不允许 add_subdirectory，这里直接列出 8bit 源码；
# jconfig.h / jconfigint.h / jversion.h 为按 Android 平台预生成后随仓库提交的配置头。
set(JPEG_SOURCES
        jaricom.c jcapimin.c jcapistd.c jcarith.c jccoefct.c jccolor.c jcdctmgr.c
        jcdiffct.c jchuff.c jcicc.c jcinit.c jclhuff.c jclossls.c jcmainct.c
        jcmarker.c jcmaster.c jcomapi.c jcparam.c jcphuff.c jcprepct.c jcsample.c
        jctrans.c jdapimin.c jdapistd.c jdarith.c jdatadst.c jdatasrc.c jdcoefct.c
        jdcolor.c jddctmgr.c jddiffct.c jdhuff.c jdicc.c jdinput.c jdlhuff.c
        jdlossls.c jdmainct.c jdmarker.c jdmaster.c jdmerge.c jdphuff.c jdpostct.c
        jdsample.c jdtrans.c jerror.c jfdctflt.c jfdctfst.c jfdctint.c jidctflt.c
        jidctfst.c jidctint.c jidctred.c jmemmgr.c jmemnobs.c jpeg_nbits.c jquant1.c
        jquant2.c jutils.c)
set(JPEG_ABS_SOURCES "")
foreach(src ${JPEG_SOURCES})
    list(APPEND JPEG_ABS_SOURCES "${CMAKE_CURRENT_SOURCE_DIR}/jpeg/${src}")
endforeach()
# 12bit / 16bit 精度的同源文件（core 里会按精度分派到 j12init_* / j16init_*，必须一起编进来）
set(JPEG16_SOURCES jcapistd.c jccolor.c jcdiffct.c jclossls.c jcmainct.c
        jcprepct.c jcsample.c jdapistd.c jdcolor.c jddiffct.c jdlossls.c
        jdmainct.c jdpostct.c jdsample.c jutils.c)
set(JPEG12_SOURCES ${JPEG16_SOURCES} jccoefct.c jcdctmgr.c jdcoefct.c
        jddctmgr.c jdmerge.c jfdctfst.c jfdctint.c jidctflt.c jidctfst.c
        jidctint.c jidctred.c jquant1.c jquant2.c)
set(JPEG12_ABS "") 
set(JPEG16_ABS "")
foreach(src ${JPEG12_SOURCES})
    list(APPEND JPEG12_ABS "${CMAKE_CURRENT_SOURCE_DIR}/jpeg/${src}")
endforeach()
foreach(src ${JPEG16_SOURCES})
    list(APPEND JPEG16_ABS "${CMAKE_CURRENT_SOURCE_DIR}/jpeg/${src}")
endforeach()
add_library(jpeg12-static OBJECT ${JPEG12_ABS})
target_include_directories(jpeg12-static PRIVATE "${CMAKE_CURRENT_SOURCE_DIR}/jpeg")
target_compile_definitions(jpeg12-static PRIVATE BITS_IN_JSAMPLE=12)
target_compile_options(jpeg12-static PRIVATE -O2 -w)
set_property(TARGET jpeg12-static PROPERTY POSITION_INDEPENDENT_CODE 1)
add_library(jpeg16-static OBJECT ${JPEG16_ABS})
target_include_directories(jpeg16-static PRIVATE "${CMAKE_CURRENT_SOURCE_DIR}/jpeg")
target_compile_definitions(jpeg16-static PRIVATE BITS_IN_JSAMPLE=16)
target_compile_options(jpeg16-static PRIVATE -O2 -w)
set_property(TARGET jpeg16-static PROPERTY POSITION_INDEPENDENT_CODE 1)

add_library(jpeg-static STATIC ${JPEG_ABS_SOURCES}
        $<TARGET_OBJECTS:jpeg12-static> $<TARGET_OBJECTS:jpeg16-static>)
target_include_directories(jpeg-static PUBLIC "${CMAKE_CURRENT_SOURCE_DIR}/jpeg")
target_compile_options(jpeg-static PRIVATE -O2 -w)
set_property(TARGET jpeg-static PROPERTY POSITION_INDEPENDENT_CODE 1)

# ---- LibRaw 0.23.0 源码（已裁剪掉文档/示例/编解码器插件，仅保留库本体）----
file(GLOB_RECURSE LIBRAW_SOURCES
        "${CMAKE_CURRENT_SOURCE_DIR}/libraw/src/*.cpp")
# *_ph.cpp 是「不含后处理」的占位实现，与正式实现符号冲突，必须排除
list(FILTER LIBRAW_SOURCES EXCLUDE REGEX "_ph\\.cpp$")

add_library(lutraw SHARED
        native_raw.cpp
        native_jpeg.cpp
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
        jpeg-static
        jnigraphics)
