package okhttp3;

import java.util.List;
import java.util.concurrent.TimeUnit;

public class OkHttpClient {
    public Call newCall(Request request) { return null; }

    public static class Builder {
        public Builder() {}
        public Builder connectTimeout(long timeout, TimeUnit unit) { return this; }
        public Builder readTimeout(long timeout, TimeUnit unit) { return this; }
        public Builder writeTimeout(long timeout, TimeUnit unit) { return this; }
        public Builder callTimeout(long timeout, TimeUnit unit) { return this; }
        public Builder protocols(List<Protocol> protocols) { return this; }
        public Builder connectionPool(ConnectionPool connectionPool) { return this; }
        public Builder retryOnConnectionFailure(boolean retry) { return this; }
        public OkHttpClient build() { return new OkHttpClient(); }
    }
}
