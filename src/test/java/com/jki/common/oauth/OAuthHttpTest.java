package com.jki.common.oauth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.client.endpoint.OAuth2AccessTokenResponseClient;
import org.springframework.security.oauth2.client.endpoint.OAuth2AuthorizationCodeGrantRequest;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.OAuth2AuthorizationException;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationExchange;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationResponse;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestOperations;

/** 짧은 제한값을 넣어 경계 양쪽을 본다. 실제 제한값은 OAuthLoginFlowTest가 로그인 전체로 확인한다. */
class OAuthHttpTest {

    private static final Duration CONNECT = Duration.ofSeconds(1);
    private static final Duration READ = Duration.ofMillis(1000);
    private static final long UNDER = 500;
    private static final long OVER = 1700;
    // 제한에 걸렸다면 서버가 답하기 전에 끝난다.
    private static final Duration GAVE_UP_BEFORE_THE_ANSWER = Duration.ofMillis(OVER - 100);

    private static volatile long delayMillis;
    private static volatile int status;
    private static volatile String body;

    private static final HttpServer provider = start();
    private static final String BASE = "http://localhost:" + provider.getAddress().getPort();

    @BeforeEach
    void setUp() {
        delayMillis = 0;
        status = 200;
        body = "{}";
    }

    @AfterAll
    static void stop() {
        provider.stop(0);
    }

    // --- 사용자 정보

    @Test
    void userInfoAnsweredWithinTheLimitIsRead() {
        delayMillis = UNDER;
        body = "{\"id\": 7}";

        Map<?, ?> user = userInfo().getForObject(BASE + "/me", Map.class);

        assertThat(user.get("id")).isEqualTo(7);
    }

    @Test
    void userInfoAnsweredAfterTheLimitIsGivenUp() {
        delayMillis = OVER;
        long start = System.nanoTime();

        Throwable thrown = catchThrowable(() -> userInfo().getForObject(BASE + "/me", Map.class));

        assertThat(thrown).isInstanceOf(ResourceAccessException.class);
        assertThat(elapsedSince(start)).isLessThan(GAVE_UP_BEFORE_THE_ANSWER);
    }

    @Test
    void userInfoBadRequestKeepsTheProvidersErrorCode() {
        status = 400;
        body = "{\"error\": \"invalid_token\"}";

        Throwable thrown = catchThrowable(() -> userInfo().getForObject(BASE + "/me", Map.class));

        assertThat(thrown).isInstanceOf(OAuth2AuthorizationException.class);
        assertThat(((OAuth2AuthorizationException) thrown).getError().getErrorCode()).isEqualTo("invalid_token");
    }

    @Test
    void userInfoServerErrorIsARestClientError() {
        status = 500;

        Throwable thrown = catchThrowable(() -> userInfo().getForObject(BASE + "/me", Map.class));

        // DefaultOAuth2UserService가 로그인 실패로 바꾸는 예외다.
        assertThat(thrown).isInstanceOf(RestClientException.class);
    }

    // --- 토큰 발급

    @Test
    void tokenAnsweredWithinTheLimitIsRead() {
        delayMillis = UNDER;
        body = "{\"access_token\": \"provider-token\", \"token_type\": \"bearer\", \"expires_in\": 3600}";

        String token = tokenClient().getTokenResponse(tokenRequest()).getAccessToken().getTokenValue();

        assertThat(token).isEqualTo("provider-token");
    }

    @Test
    void tokenAnsweredAfterTheLimitIsGivenUp() {
        delayMillis = OVER;
        body = "{\"access_token\": \"provider-token\", \"token_type\": \"bearer\", \"expires_in\": 3600}";
        long start = System.nanoTime();

        Throwable thrown = catchThrowable(() -> tokenClient().getTokenResponse(tokenRequest()));

        // Spring Security가 로그인 실패로 바꾸는 예외다. 다른 예외면 500 응답이 된다.
        assertThat(thrown).isInstanceOf(OAuth2AuthorizationException.class);
        assertThat(elapsedSince(start)).isLessThan(GAVE_UP_BEFORE_THE_ANSWER);
    }

    @Test
    void tokenErrorKeepsTheProvidersErrorCode() {
        status = 400;
        body = "{\"error\": \"invalid_grant\"}";

        Throwable thrown = catchThrowable(() -> tokenClient().getTokenResponse(tokenRequest()));

        assertThat(thrown).isInstanceOf(OAuth2AuthorizationException.class);
        assertThat(((OAuth2AuthorizationException) thrown).getError().getErrorCode()).isEqualTo("invalid_grant");
    }

    @Test
    void tokenResponseThatIsNotATokenIsAnOAuthError() {
        body = "{\"hello\": \"world\"}";

        Throwable thrown = catchThrowable(() -> tokenClient().getTokenResponse(tokenRequest()));

        assertThat(thrown).isInstanceOf(OAuth2AuthorizationException.class);
    }

    // --- 연결
    // 연결 제한 자체는 검증하지 않는다. 연결이 멈추는 상황은 운영체제와 네트워크마다 다르게 재현된다.

    @Test
    void closedPortFailsWithoutWaitingForTheLimit() throws IOException {
        int closedPort;
        try (java.net.ServerSocket socket = new java.net.ServerSocket(0)) {
            closedPort = socket.getLocalPort();
        }
        long start = System.nanoTime();

        Throwable thrown = catchThrowable(
                () -> userInfo().getForObject("http://localhost:" + closedPort + "/me", Map.class));

        assertThat(thrown).isInstanceOf(ResourceAccessException.class);
        assertThat(elapsedSince(start)).isLessThan(CONNECT);
    }

    // --- 도우미

    @SuppressWarnings("removal")
    private static RestOperations userInfo() {
        return OAuthHttp.userInfo(CONNECT, READ);
    }

    private static OAuth2AccessTokenResponseClient<OAuth2AuthorizationCodeGrantRequest> tokenClient() {
        return OAuthHttp.tokenClient(CONNECT, READ);
    }

    private static Duration elapsedSince(long start) {
        return Duration.ofNanos(System.nanoTime() - start);
    }

    private static OAuth2AuthorizationCodeGrantRequest tokenRequest() {
        ClientRegistration registration = ClientRegistration.withRegistrationId("kakao")
                .clientId("client")
                .clientSecret("secret")
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri("http://localhost/login/oauth2/code/kakao")
                .authorizationUri(BASE + "/authorize")
                .tokenUri(BASE + "/token")
                .build();
        OAuth2AuthorizationRequest request = OAuth2AuthorizationRequest.authorizationCode()
                .clientId("client")
                .authorizationUri(BASE + "/authorize")
                .redirectUri("http://localhost/login/oauth2/code/kakao")
                .state("state")
                .build();
        OAuth2AuthorizationResponse response = OAuth2AuthorizationResponse.success("code-1")
                .redirectUri("http://localhost/login/oauth2/code/kakao")
                .state("state")
                .build();
        return new OAuth2AuthorizationCodeGrantRequest(registration, new OAuth2AuthorizationExchange(request, response));
    }

    private static HttpServer start() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            // 늦게 답하는 요청이 다음 테스트의 요청을 막지 않게 한다.
            server.setExecutor(Executors.newCachedThreadPool());
            server.createContext("/", exchange -> {
                exchange.getRequestBody().readAllBytes();
                try {
                    Thread.sleep(delayMillis);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/json;charset=UTF-8");
                exchange.sendResponseHeaders(status, bytes.length);
                exchange.getResponseBody().write(bytes);
                exchange.close();
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }
}
