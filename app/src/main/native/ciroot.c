/*
 * ColorIsland (2026) - GNU GPL v3
 *
 * A root shell for an app that KernelSU already allows, without /system/bin/su. KernelSU can hide that path ("Classic
 * SU command" off); its own call stays open to every allowed app and this helper makes it, then turns into sh.
 * No libc: plain system calls, so the file is a few kilobytes and has nothing to link against.
 *
 * Exit codes: 41 nobody answered, 42 answered but refused, 43 the shell did not start.
 */
typedef unsigned long ul;

#if defined(__aarch64__)
#define NR_exit 93
#define NR_ioctl 29
#define NR_prctl 167
#define NR_getuid 174
#define NR_reboot 142
#define NR_execve 221
static long call(long n, long a, long b, long c, long d, long e) {
    register long x8 __asm__("x8") = n;
    register long x0 __asm__("x0") = a;
    register long x1 __asm__("x1") = b;
    register long x2 __asm__("x2") = c;
    register long x3 __asm__("x3") = d;
    register long x4 __asm__("x4") = e;
    __asm__ volatile("svc 0" : "+r"(x0) : "r"(x8), "r"(x1), "r"(x2), "r"(x3), "r"(x4) : "memory", "cc");
    return x0;
}
__asm__(".globl _start\n_start:\n mov x0, sp\n and sp, x0, -16\n bl begin\n");
#elif defined(__x86_64__) /* only to try the logic on a computer */
#define NR_exit 60
#define NR_ioctl 16
#define NR_prctl 157
#define NR_getuid 102
#define NR_reboot 169
#define NR_execve 59
static long call(long n, long a, long b, long c, long d, long e) {
    long r;
    register long r10 __asm__("r10") = d;
    register long r8 __asm__("r8") = e;
    __asm__ volatile("syscall" : "=a"(r) : "a"(n), "D"(a), "S"(b), "d"(c), "r"(r10), "r"(r8) : "rcx", "r11", "memory");
    return r;
}
__asm__(".globl _start\n_start:\n mov %rsp, %rdi\n and $-16, %rsp\n call begin\n");
#endif

#define KSU_MAGIC1 0xDEADBEEFL
#define KSU_MAGIC2 0xCAFEBABEL
/* _IOC(_IOC_NONE, 'K', 1, 0) */
#define KSU_GRANT_ROOT 0x4B01L

static int is_root(void) { return call(NR_getuid, 0, 0, 0, 0, 0) == 0; }

__attribute__((used, noreturn)) void begin(ul *stack) {
    ul argc = stack[0];
    char **envp = (char **)(stack + 1 + argc + 1);
    int answered = 0;

    if (!is_root()) {
        /* KernelSU before 2.0: prctl(magic, CMD_GRANT_ROOT, ...). Any other kernel says "invalid" and nothing happens */
        volatile int reply = 0;
        call(NR_prctl, KSU_MAGIC1, 0, 0, 0, (long)&reply);
        if ((unsigned)reply == (unsigned)KSU_MAGIC1) answered = 1;
    }
    if (!is_root()) {
        /* KernelSU today: the call hands out a driver. In an app started before it was allowed this ends the helper */
        volatile int fd = -1;
        call(NR_reboot, KSU_MAGIC1, KSU_MAGIC2, 0, (long)&fd, 0);
        if (fd >= 0) {
            answered = 1;
            call(NR_ioctl, fd, KSU_GRANT_ROOT, 0, 0, 0);
        }
    }
    if (!is_root()) call(NR_exit, answered ? 42 : 41, 0, 0, 0, 0);

    static char shell[] = "/system/bin/sh";
    char *argv[] = {shell, 0};
    call(NR_execve, (long)shell, (long)argv, (long)envp, 0, 0);
    call(NR_exit, 43, 0, 0, 0, 0);
    for (;;) {}
}
