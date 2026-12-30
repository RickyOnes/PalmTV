
#ifndef JSTV_SIGN_H
#define JSTV_SIGN_H

#include <stddef.h>

#ifdef __cplusplus
extern "C" {
#endif


int jstv_sign_query(const char* stream_id, long long unix_sec, char* out, size_t cap);


int jstv_tx_time(long long unix_sec, char* out, size_t cap);


int jstv_md5_hex(const char* s, char* out, size_t cap);


const char* jstv_sign_version(void);


const char* jstv_sign_last_error(void);

#ifdef __cplusplus
}
#endif

#endif 
