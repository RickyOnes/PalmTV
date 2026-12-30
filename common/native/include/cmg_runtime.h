
#ifndef CMG_RUNTIME_H
#define CMG_RUNTIME_H

#include <stddef.h>
#include <stdint.h>

#ifdef __cplusplus
extern "C" {
#endif

typedef struct cmg_rt cmg_rt;

typedef struct {
  unsigned long frames;       
  unsigned long last_ma_pcs;  
  unsigned long unchanged;    
  unsigned long reseeds;      
  unsigned long restarts;     
  unsigned long retries;      
  unsigned long short_nalus;  
  unsigned long bad_nalus;    
  int           first_pending;
} cmg_rt_stat;










int  cmg_rt_init(cmg_rt** out, const char* tag, const char* url, const char* assets_dir);


void cmg_rt_uninit(cmg_rt* rt);







long cmg_rt_decrypt_nalu(cmg_rt* rt, uint8_t* nalu, size_t len);





long cmg_rt_decrypt_ts(cmg_rt* rt, uint8_t* ts, size_t len);


void cmg_rt_get_stat(cmg_rt* rt, cmg_rt_stat* st);





void cmg_rt_set_capture(const char* dir, int ring);







void cmg_rt_set_clock_real(int real);





void cmg_rt_set_server_time(double server_ms);






void cmg_rt_reseed(cmg_rt* rt);


const char* cmg_rt_last_error(void);


const char* cmg_rt_version(void);

#ifdef __cplusplus
}
#endif
#endif 
