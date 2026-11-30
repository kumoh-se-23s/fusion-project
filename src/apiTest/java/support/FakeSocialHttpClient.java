package support;

import constant.SocialProvider;

import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSession;
import java.io.IOException;
import java.net.Authenticator;
import java.net.CookieHandler;
import java.net.ProxySelector;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executor;

/**
 * 구글/카카오/네이버 서버 대신 미리 정해 둔 응답을 돌려주는 HttpClient. TestServer가 OAuthClient에 넣어 준다 <br>
 * 테스트는 {@link #replyToken}, {@link #replyUserInfo}로 토큰/유저 정보 응답을 정한 뒤 콜백을 부른다.
 * 정하지 않은 주소로 요청이 오면 통신 실패(IOException)로 처리한다 (OAuthClient는 SOCIAL_SERVER_ERROR로 바꾼다)
 */
public final class FakeSocialHttpClient extends HttpClient {

    private record Reply(int status, String body) {
    }

    private final Map<URI, Reply> replies = new ConcurrentHashMap<>();
    private final List<HttpRequest> requests = new CopyOnWriteArrayList<>();

    /** 소셜 제공자의 토큰 엔드포인트 응답을 정한다. */
    public void replyToken(SocialProvider provider, int status, String body) {
        this.replies.put(provider.getTokenEndpoint(), new Reply(status, body));
    }

    /** 소셜 제공자의 유저 정보 엔드포인트 응답을 정한다. */
    public void replyUserInfo(SocialProvider provider, int status, String body) {
        this.replies.put(provider.getUserInfoEndpoint(), new Reply(status, body));
    }

    /** 정해 둔 응답과 받은 요청 기록을 모두 지운다. 테스트마다 처음에 부른다. */
    public void reset() {
        this.replies.clear();
        this.requests.clear();
    }

    /** 지금까지 받은 요청 (보낸 순서대로). */
    public List<HttpRequest> requests() {
        return List.copyOf(this.requests);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> HttpResponse<T> send(HttpRequest request, HttpResponse.BodyHandler<T> handler) throws IOException {
        this.requests.add(request);

        URI uri = request.uri();
        URI withoutQuery = URI.create(uri.getScheme() + "://" + uri.getAuthority() + uri.getPath());
        Reply reply = this.replies.get(withoutQuery);
        if (reply == null) {
            throw new IOException("FakeSocialHttpClient: 정해 둔 응답이 없는 주소 " + uri);
        }

        //OAuthClient는 BodyHandlers.ofString()만 쓰므로 본문은 String이다
        return (HttpResponse<T>) new FakeResponse(request, reply.status(), reply.body());
    }

    @Override
    public <T> CompletableFuture<HttpResponse<T>> sendAsync(HttpRequest request, HttpResponse.BodyHandler<T> handler) {
        try {
            return CompletableFuture.completedFuture(send(request, handler));
        } catch (IOException e) {
            return CompletableFuture.failedFuture(e);
        }
    }

    @Override
    public <T> CompletableFuture<HttpResponse<T>> sendAsync(HttpRequest request, HttpResponse.BodyHandler<T> handler,
                                                            HttpResponse.PushPromiseHandler<T> pushPromiseHandler) {
        return sendAsync(request, handler);
    }

    // ===================================================================== 쓰지 않는 설정 (기본값)

    @Override
    public Optional<CookieHandler> cookieHandler() {
        return Optional.empty();
    }

    @Override
    public Optional<Duration> connectTimeout() {
        return Optional.empty();
    }

    @Override
    public Redirect followRedirects() {
        return Redirect.NEVER;
    }

    @Override
    public Optional<ProxySelector> proxy() {
        return Optional.empty();
    }

    @Override
    public SSLContext sslContext() {
        return null;
    }

    @Override
    public SSLParameters sslParameters() {
        return new SSLParameters();
    }

    @Override
    public Optional<Authenticator> authenticator() {
        return Optional.empty();
    }

    @Override
    public Version version() {
        return Version.HTTP_1_1;
    }

    @Override
    public Optional<Executor> executor() {
        return Optional.empty();
    }

    private record FakeResponse(HttpRequest request, int statusCode, String body) implements HttpResponse<String> {
        @Override
        public Optional<HttpResponse<String>> previousResponse() {
            return Optional.empty();
        }

        @Override
        public HttpHeaders headers() {
            return HttpHeaders.of(Map.of(), (name, value) -> true);
        }

        @Override
        public Optional<SSLSession> sslSession() {
            return Optional.empty();
        }

        @Override
        public URI uri() {
            return this.request.uri();
        }

        @Override
        public HttpClient.Version version() {
            return HttpClient.Version.HTTP_1_1;
        }
    }
}
