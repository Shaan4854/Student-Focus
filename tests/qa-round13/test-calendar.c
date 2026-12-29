// JVM wall time only for two reproducible civil dates. No clock/permission changes.
#define _GNU_SOURCE
#include <dlfcn.h>
#include <time.h>
#include <sys/time.h>
#include <sys/mman.h>
#include <fcntl.h>
#include <stdlib.h>
#include <unistd.h>
static volatile char *state;
__attribute__((constructor)) static void setup(void){
  const char *p=getenv("PLANNER_CLOCK_FILE"); if (!p) return;
  int fd=open(p,O_RDONLY); if(fd<0) return;
  void *m=mmap(NULL,1,PROT_READ,MAP_SHARED,fd,0);close(fd);
  if(m!=MAP_FAILED)state=m;
}
static long seconds(void){
  // Dec 29 23:59 UTC (0), Dec 30 00:01 UTC (1), Jan 2 00:01 UTC (2).
  const long base=1798588740;
  char s=state?*state:'0';
  return base+(s=='2'?3*86400+120:s=='1'?120:0);
}
int clock_gettime(clockid_t id,struct timespec *v){
  if(id==CLOCK_REALTIME||id==CLOCK_REALTIME_COARSE){v->tv_sec=seconds();v->tv_nsec=0;return 0;}
  static int(*next)(clockid_t,struct timespec*);if(!next)next=dlsym(RTLD_NEXT,"clock_gettime");return next(id,v);
}
int gettimeofday(struct timeval *v,void *tz){
  static int(*next)(struct timeval*,void*);if(!next)next=dlsym(RTLD_NEXT,"gettimeofday");
  int r=next(v,tz);if(!r){v->tv_sec=seconds();v->tv_usec=0;}return r;
}
