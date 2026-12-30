// Linux test JVM only. A private 8-byte mapping supplies epoch seconds;
// monotonic clocks, Android production code and the machine clock are untouched.
#define _GNU_SOURCE
#include <stdint.h>
#include <fcntl.h>
#include <unistd.h>
#include <sys/mman.h>
#include <dlfcn.h>
#include <stdlib.h>
#include <time.h>
#include <sys/time.h>
static volatile int64_t *wall;
__attribute__((constructor)) static void init(void) {
    const char *path = getenv("QA_WALL_SECONDS"); if (!path) return;
    int fd = open(path, O_RDONLY); if (fd < 0) abort();
    void *p = mmap(0, 8, PROT_READ, MAP_SHARED, fd, 0); close(fd);
    if (p == MAP_FAILED) abort(); wall = p;
}
int clock_gettime(clockid_t id, struct timespec *out) {
    if (wall && (id == CLOCK_REALTIME || id == CLOCK_REALTIME_COARSE)) {
        out->tv_sec = *wall; out->tv_nsec = 0; return 0;
    }
    static int (*real)(clockid_t, struct timespec*);
    if (!real) real = dlsym(RTLD_NEXT,"clock_gettime");
    return real(id,out);
}
int gettimeofday(struct timeval *out, void *tz) {
    if (wall) {out->tv_sec = *wall; out->tv_usec = 0; return 0;}
    static int (*real)(struct timeval*,void*);
    if (!real) real = dlsym(RTLD_NEXT,"gettimeofday");
    return real(out,tz);
}
