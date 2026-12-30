
























cmake_minimum_required(VERSION 3.22.1)
project(palmtv C)

set(CMAKE_C_STANDARD 11)


get_filename_component(REPO_ROOT ${CMAKE_CURRENT_SOURCE_DIR}/../../../../.. ABSOLUTE)
set(NATIVE_DIR ${REPO_ROOT}/common/native)

if(NOT EXISTS ${NATIVE_DIR}/src/ysp_ckey_self.c)
  message(FATAL_ERROR "找不到公共核: ${NATIVE_DIR}/src/ysp_ckey_self.c（Android/ 必须放在仓库根下）")
endif()

add_library(palmtv SHARED
  
  ${CMAKE_CURRENT_SOURCE_DIR}/palmtv_jni.c
  
  ${NATIVE_DIR}/src/ysp_ckey_self.c
  
  ${NATIVE_DIR}/src/jstv_sign.c
)

target_include_directories(palmtv PRIVATE
  ${NATIVE_DIR}/include
  ${NATIVE_DIR}/src
)

target_compile_definitions(palmtv PRIVATE
  NDEBUG=1
  _GNU_SOURCE=1
)

target_compile_options(palmtv PRIVATE
  -std=gnu11
  -fvisibility=hidden
  
  -ffunction-sections
  -fdata-sections
  
  -O2
  -fno-strict-aliasing
)

target_link_options(palmtv PRIVATE -Wl,--gc-sections)
