














cmake_minimum_required(VERSION 3.5.0)
project(cmg_napi C)

set(NATIVE_DIR ${CMAKE_CURRENT_SOURCE_DIR})
set(HMNATIVE_DIR ${NATIVE_DIR}/..)

set(CMG_SOURCES
  ${NATIVE_DIR}/src/cmg_napi.c
  ${NATIVE_DIR}/src/cmg_runtime.c
  ${NATIVE_DIR}/src/ts_demux.c
  ${NATIVE_DIR}/src/cmg_env.c
  ${NATIVE_DIR}/src/cmg_debug_stubs.c
  
  ${NATIVE_DIR}/src/ysp_napi.c
  ${NATIVE_DIR}/src/ysp_sign.c
  ${NATIVE_DIR}/src/ysp_keygen.c
  ${NATIVE_DIR}/src/ysp_rjq.c
  ${NATIVE_DIR}/src/ysp_aes.c
  
  ${NATIVE_DIR}/src/jstv_sign.c
  ${NATIVE_DIR}/src/jstv_napi.c
  ${HMNATIVE_DIR}/thirdparty/cmg/cmg_c.c
  ${HMNATIVE_DIR}/thirdparty/ysp/keygen_c.c
  
  
  
  
  ${HMNATIVE_DIR}/thirdparty/wasm-rt/wasm-rt-impl.c
  ${HMNATIVE_DIR}/thirdparty/wasm-rt/wasm-rt-mem-impl.c
)

add_library(cmg_napi SHARED ${CMG_SOURCES})

target_include_directories(cmg_napi PRIVATE
  ${NATIVE_DIR}/include
  ${NATIVE_DIR}/src
  ${HMNATIVE_DIR}/thirdparty/cmg
  ${HMNATIVE_DIR}/thirdparty/ysp
  ${HMNATIVE_DIR}/thirdparty/wasm-rt
)


target_compile_definitions(cmg_napi PRIVATE CMG_WITH_NAPI=1 PALMTV_WITH_NAPI=1)


target_compile_options(cmg_napi PRIVATE -O2 -std=c11 -Wno-unused -Wno-implicit-fallthrough)



