


#include <jni.h>
#include <pthread.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

#include "jstv_sign.h"


extern int ysp_self_gen_ckey(char* out, int cap, long long ts_sec, const char* cnlid,
                             const char* guid);




static pthread_mutex_t g_lock = PTHREAD_MUTEX_INITIALIZER;
#define OUT_CAP 2048

static char* dup_utf8(JNIEnv* env, jstring s) {
  if (s == NULL) return NULL;
  const char* p = (*env)->GetStringUTFChars(env, s, NULL);
  if (p == NULL) return NULL;
  char* out = strdup(p);
  (*env)->ReleaseStringUTFChars(env, s, p);
  return out;
}

static jstring new_ascii(JNIEnv* env, const char* s) {
  return (*env)->NewStringUTF(env, s == NULL ? "" : s);
}





JNIEXPORT jstring JNICALL
Java_com_rickyone_palmtv_native_JstvSign_nSignQuery(JNIEnv* env, jobject thiz,
                                                    jstring streamId, jlong unixSec) {
  (void)thiz;
  char out[256];
  char* s = dup_utf8(env, streamId);
  pthread_mutex_lock(&g_lock);
  int rc = jstv_sign_query(s, (long long)unixSec, out, sizeof(out));
  pthread_mutex_unlock(&g_lock);
  free(s);
  return new_ascii(env, rc == 0 ? out : "");
}

JNIEXPORT jstring JNICALL
Java_com_rickyone_palmtv_native_JstvSign_nVersion(JNIEnv* env, jobject thiz) {
  (void)thiz;
  return new_ascii(env, jstv_sign_version());
}





JNIEXPORT jstring JNICALL
Java_com_rickyone_palmtv_native_SelfCKey_nativeGen(JNIEnv* env, jclass cls,
                                                   jlong ts_sec, jstring jcnlid,
                                                   jstring jguid) {
  char out[768];
  int n;
  (void)cls;

  char* cnlid = dup_utf8(env, jcnlid);
  char* guid = dup_utf8(env, jguid);

  pthread_mutex_lock(&g_lock);
  n = ysp_self_gen_ckey(out, (int)sizeof(out), (long long)ts_sec, cnlid, guid);
  pthread_mutex_unlock(&g_lock);

  free(cnlid);
  free(guid);

  if (n <= 0) return NULL;
  return (*env)->NewStringUTF(env, out);
}


JNIEXPORT jint JNICALL
Java_com_rickyone_palmtv_native_SelfCKey_nativeVersion(JNIEnv* env, jclass cls) {
  (void)env; (void)cls;
  return 1;
}
