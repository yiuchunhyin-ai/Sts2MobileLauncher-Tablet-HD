package okhttp3;

public class Response implements java.io.Closeable {
    public boolean isSuccessful() { return false; }
    public int code() { return 0; }
    public ResponseBody body() { return null; }
    public ResponseBody peekBody(long byteCount) { return null; }
    public void close() {}
}
