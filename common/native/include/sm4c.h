
#ifndef PALMTV_SM4C_H
#define PALMTV_SM4C_H

#include <stdint.h>

#ifdef __cplusplus
extern "C" {
#endif









int sm4c_try_decrypt(uint8_t* data, int len, const char* pid);


const char* sm4c_last_reason(void);


int sm4c_last_slices(void);


const char* sm4c_version(void);

#ifdef __cplusplus
}
#endif

#endif 
