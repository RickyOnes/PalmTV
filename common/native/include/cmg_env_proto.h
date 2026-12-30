



















#ifndef CMG_ENV_PROTO_SHIM_H
#define CMG_ENV_PROTO_SHIM_H

#ifdef __cplusplus
extern "C" {
#endif

void env_set_clock_real(int on);
void env_set_clock_offset_ms(double off);
double env_local_now_ms(void);

#ifdef __cplusplus
}
#endif

#endif 
