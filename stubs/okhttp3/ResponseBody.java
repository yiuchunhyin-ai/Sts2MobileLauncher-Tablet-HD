package okhttp3;

public class ResponseBody implements java.io.Closeable {
    public String string() throws java.io.IOException { return ""; }
    public byte[] bytes() throws java.io.IOException { return new byte[0]; }
    public void close() {}
}
