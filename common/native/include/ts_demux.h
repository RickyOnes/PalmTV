









#ifndef TS_DEMUX_H
#define TS_DEMUX_H

#include <stddef.h>
#include <stdint.h>

#ifdef __cplusplus
extern "C" {
#endif

typedef struct {
  uint8_t* data;   
  size_t   len;    
  int      pid;    
  int      nal_type;
} ts_nalu_t;


typedef int (*ts_nalu_cb)(void* user, ts_nalu_t* nalu);






int ts_demux_foreach_nalu(uint8_t* ts, size_t len, ts_nalu_cb cb, void* user);


int ts_demux_is_pat(uint8_t* ts, size_t len);

#ifdef __cplusplus
}
#endif
#endif 
