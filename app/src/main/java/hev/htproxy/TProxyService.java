package hev.htproxy;

/**
 * JNI names registered by hev-socks5-tunnel's src/hev-jni.c.
 * Keep this class name in sync with the native PKGNAME/CLSNAME defaults.
 */
public final class TProxyService {
    private TProxyService() {
    }

    static {
        System.loadLibrary("hev-socks5-tunnel");
    }

    public static native boolean TProxyStartService(String configPath, int fd);

    public static native boolean TProxyStopService();

    public static native boolean TProxyIsRunning();

    public static native long[] TProxyGetStats();
}
