/* Apre uno pseudo-terminale e ci avvia dentro un programma: da Java non si può fare. */
#define _GNU_SOURCE
#include <errno.h>
#include <fcntl.h>
#include <jni.h>
#include <limits.h>
#include <signal.h>
#include <stdlib.h>
#include <string.h>
#include <sys/ioctl.h>
#include <sys/resource.h>
#include <sys/wait.h>
#include <termios.h>
#include <unistd.h>

static char *copy(JNIEnv *env, jstring s) {
    const char *c = s ? (*env)->GetStringUTFChars(env, s, NULL) : NULL;
    if (!c) return NULL;
    char *r = strdup(c);
    (*env)->ReleaseStringUTFChars(env, s, c);
    return r;
}

static void free_all(char **a) {
    if (!a) return;
    for (char **p = a; *p; p++) free(*p);
    free(a);
}

/* Fra fork ed exec si possono usare solo funzioni async-signal-safe: niente malloc, niente JNI. */
static void child(const char *slave, const char *shell, char *const argv[], char *const envp[], const char *dir, int max_fd) {
    setsid();
    int fd = open(slave, O_RDWR);
    if (fd < 0 || ioctl(fd, TIOCSCTTY, 0) < 0) _exit(126);
    for (int i = 0; i < 3; i++) if (dup2(fd, i) < 0) _exit(126);
    /* I file e le connessioni di BoxShell non devono passare alla shell. */
    for (int i = 3; i < max_fd; i++) fcntl(i, F_SETFD, FD_CLOEXEC);
    /* Android ignora o blocca alcuni segnali, e la shell li erediterebbe: Ctrl+C non funzionerebbe. */
    struct sigaction sa;
    memset(&sa, 0, sizeof sa);
    sa.sa_handler = SIG_DFL;
    for (int s = 1; s < NSIG; s++) sigaction(s, &sa, NULL);
    sigset_t none;
    sigemptyset(&none);
    sigprocmask(SIG_SETMASK, &none, NULL);
    if (chdir(dir) < 0 && chdir("/") < 0) _exit(126);
    execve(shell, argv, envp);
    _exit(127);
}

/* Restituisce il lato principale dello pseudo-terminale e mette in pid[0] il processo, oppure -errno. */
JNIEXPORT jint JNICALL Java_com_marcosbox_boxshell_local_Pty_start(JNIEnv *env, jclass cls, jstring jshell, jstring jdir,
                                                                   jobjectArray jenv, jint cols, jint rows, jintArray jpid) {
    (void) cls;
    int master = -1, err = ENOMEM;
    pid_t pid = -1;
    char *shell = copy(env, jshell), *dir = copy(env, jdir);
    jsize n = (*env)->GetArrayLength(env, jenv);
    char **envp = calloc((size_t) n + 1, sizeof *envp);
    if (!shell || !dir || !envp) goto end;
    for (jsize i = 0; i < n; i++) {
        jstring s = (*env)->GetObjectArrayElement(env, jenv, i);
        envp[i] = copy(env, s);
        (*env)->DeleteLocalRef(env, s);
        if (!envp[i]) goto end;
    }
    /* Il trattino davanti al nome chiede una shell di accesso, che legge ~/.profile. */
    char arg0[] = "-sh";
    char *argv[] = {arg0, NULL};

    char slave[64];
    master = posix_openpt(O_RDWR | O_NOCTTY | O_CLOEXEC);
    if (master < 0) { err = errno; goto end; }
    if (grantpt(master) < 0 || unlockpt(master) < 0) { err = errno; goto fail; }
    if ((err = ptsname_r(master, slave, sizeof slave)) != 0) goto fail;
    struct termios t;
    if (tcgetattr(master, &t) == 0) { t.c_iflag |= IUTF8; tcsetattr(master, TCSANOW, &t); }
    struct winsize w = {.ws_row = (unsigned short) rows, .ws_col = (unsigned short) cols};
    ioctl(master, TIOCSWINSZ, &w);
    int fl = fcntl(master, F_GETFL);
    if (fl < 0 || fcntl(master, F_SETFL, fl | O_NONBLOCK) < 0) { err = errno; goto fail; }

    struct rlimit lim;
    int max_fd = getrlimit(RLIMIT_NOFILE, &lim) == 0 && lim.rlim_cur < 65536 ? (int) lim.rlim_cur : 65536;
    /* Segnali fermi durante il fork: nel processo nuovo i gestori di Android non devono scattare. */
    sigset_t all, old;
    sigfillset(&all);
    pthread_sigmask(SIG_BLOCK, &all, &old);
    pid = fork();
    err = errno;
    if (pid == 0) child(slave, shell, argv, envp, dir, max_fd);
    pthread_sigmask(SIG_SETMASK, &old, NULL);
    if (pid < 0) goto fail;
    jint p = pid;
    (*env)->SetIntArrayRegion(env, jpid, 0, 1, &p);
    goto end;
fail:
    close(master);
    master = -1;
end:
    free_all(envp);
    free(dir);
    free(shell);
    return master >= 0 ? master : -err;
}

JNIEXPORT void JNICALL Java_com_marcosbox_boxshell_local_Pty_resize(JNIEnv *env, jclass cls, jint fd, jint cols, jint rows) {
    (void) env; (void) cls;
    struct winsize w = {.ws_row = (unsigned short) rows, .ws_col = (unsigned short) cols};
    ioctl(fd, TIOCSWINSZ, &w);
}

/* Aspetta la fine del processo. Se l'ha chiuso un segnale il codice è 128 + segnale, come nelle shell. */
JNIEXPORT jint JNICALL Java_com_marcosbox_boxshell_local_Pty_waitFor(JNIEnv *env, jclass cls, jint pid) {
    (void) env; (void) cls;
    int st;
    while (waitpid(pid, &st, 0) < 0) if (errno != EINTR) return 0;
    return WIFEXITED(st) ? WEXITSTATUS(st) : 128 + WTERMSIG(st);
}
