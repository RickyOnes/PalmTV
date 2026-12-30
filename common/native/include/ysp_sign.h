


#ifndef YSP_SIGN_H
#define YSP_SIGN_H

#include <stddef.h>

#ifdef __cplusplus
extern "C" {
#endif


int ysp_sign_init(void);


void ysp_sign_uninit(void);


const char* ysp_sign_last_error(void);


const char* ysp_sign_version(void);







int ysp_gen_token_rnd(const char* guid, const char* token, const char* ts_ms,
                      char* out, size_t out_cap);

int ysp_gen_signature(const char* pid, const char* guid, const char* seq_id,
                      const char* req_id, const char* session_token,
                      const char* ts_ms, const char* ysp_sdk_input,
                      char* out, size_t out_cap);


int ysp_gen_yspticket(const char* pid, const char* ts_sec, const char* cnl_id,
                      const char* guid, const char* ysp_app_id, const char* app_ver,
                      char* out, size_t out_cap);


int ysp_gen_ckey(const char* cnl_id, const char* ts_sec, const char* app_ver,
                 const char* guid, const char* platform, const char* doc_url,
                 char* out, size_t out_cap);


int ysp_sign_ready(void);

#ifdef __cplusplus
}
#endif

#endif 
