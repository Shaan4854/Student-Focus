// QA process only: freeze its calendar clock at 2026-12-30T00:00:00Z.
// CLOCK_MONOTONIC and all other clocks continue normally; no host/system clock changes.
#define _GNU_SOURCE
#include <dlfcn.h>
#include <time.h>
#include <sys/time.h>
enum { midnight = 1798588800 };
int clock_gettime(clockid_t id,struct timespec *out) {
  if(id==CLOCK_REALTIME || id==CLOCK_REALTIME_COARSE) {out->tv_sec=midnight;out->tv_nsec=0;return 0;}
  static int (*real)(clockid_t,struct timespec*);
  if(!real) real=dlsym(RTLD_NEXT,"clock_gettime");
  return real(id,out);
}
int gettimeofday(struct timeval *out,void *tz) {
  static int (*real)(struct timeval*,void*);
  if(!real) real=dlsym(RTLD_NEXT,"gettimeofday");
  int rc=real(out,tz);
  if(!rc) {out->tv_sec=midnight;out->tv_usec=0;}
  return rc;
}
