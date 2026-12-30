



























cmake_minimum_required(VERSION 3.5.0)
project(palmtv_napi C)

set(CMAKE_C_STANDARD 11)


if(NOT DEFINED PALMTV_NATIVE_DIR)
  set(PALMTV_NATIVE_DIR ${CMAKE_CURRENT_SOURCE_DIR}/../../../../../common/native)
endif()
if(NOT EXISTS ${PALMTV_NATIVE_DIR}/src/ysp_ckey_self.c)
  message(FATAL_ERROR
    "找不到公共核: ${PALMTV_NATIVE_DIR}\n"
    "请确认 common/native/ 存在，或用 -DPALMTV_NATIVE_DIR=<绝对路径> 指定。")
endif()
get_filename_component(PALMTV_NATIVE_DIR ${PALMTV_NATIVE_DIR} ABSOLUTE)

message(STATUS "PALMTV_NATIVE_DIR = ${PALMTV_NATIVE_DIR}")


set(PALMTV_SOURCES
  
  ${PALMTV_NATIVE_DIR}/src/palmtv_napi.c
  
  ${PALMTV_NATIVE_DIR}/src/ysp_ckey_self.c
  
  ${PALMTV_NATIVE_DIR}/src/jstv_sign.c
  ${PALMTV_NATIVE_DIR}/src/jstv_napi.c
  
  ${PALMTV_NATIVE_DIR}/src/sm4c.c
)


add_library(palmtv_napi SHARED ${PALMTV_SOURCES})

target_include_directories(palmtv_napi PRIVATE
  ${PALMTV_NATIVE_DIR}/include
  ${PALMTV_NATIVE_DIR}/src
)




target_compile_definitions(palmtv_napi PRIVATE
  PALMTV_WITH_NAPI=1
  NDEBUG=1
  _GNU_SOURCE=1
)


target_compile_options(palmtv_napi PRIVATE
  -std=gnu11
  -fvisibility=hidden
  -Wno-unused -Wno-int-conversion
)




set_source_files_properties(
  ${PALMTV_NATIVE_DIR}/src/ysp_ckey_self.c
  ${PALMTV_NATIVE_DIR}/src/sm4c.c
  PROPERTIES COMPILE_OPTIONS "-O2"
)


find_library(ace_napi_lib ace_napi.z)
if(NOT ace_napi_lib)
  message(FATAL_ERROR "找不到 libace_napi.z.so —— 请在 DevEco 里配置好 HarmonyOS SDK")
endif()
target_link_libraries(palmtv_napi PUBLIC ${ace_napi_lib})
