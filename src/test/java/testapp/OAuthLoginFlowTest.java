package testapp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jki.common.oauth.OAuthLogin;
import com.jki.common.oauth.OAuthLoginHandler;
import com.jki.common.oauth.OAuthPrincipal;
import com.jki.common.oauth.OAuthProvider;
import com.jki.common.oauth.OAuthUserInfo;
import com.jki.common.security.Role;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import jakarta.servlet.Filter;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * 카카오 역할을 하는 가짜 서버를 띄우고, Spring Boot 기본 보안 설정으로 로그인 전체를 돌린다.
 * 사이트는 client-id, client-secret과 OAuthLoginHandler만 제공한다.
 */
@SpringBootTest(properties = {
    "spring.security.oauth2.client.registration.kakao.client-id=kakao-client",
    "spring.security.oauth2.client.registration.kakao.client-secret=kakao-secret",
    "spring.security.oauth2.client.registration.discord.client-id=discord-client",
    "spring.security.oauth2.client.registration.google.client-id=google-client",
    "spring.security.oauth2.client.provider.kakao.token-uri=${test.fake-kakao.url}/token",
    "spring.security.oauth2.client.provider.kakao.user-info-uri=${test.fake-kakao.url}/me"
})
class OAuthLoginFlowTest {

    private static final String KAKAO_USER = resource("/oauth/kakao.json");

    private static volatile int userInfoStatus;
    private static volatile String userInfoBody;
    private static volatile long tokenDelayMillis;
    private static volatile long userInfoDelayMillis;
    private static volatile String tokenRequestBody;
    private static volatile String tokenRequestAuthorization;
    private static volatile String userInfoRequestAuthorization;
    private static volatile Set<String> rolesToGrant;
    private static final List<OAuthUserInfo> handled = new CopyOnWriteArrayList<>();

    private static final HttpServer kakao = startFakeKakao();

    // 기본값은 환경을 준비하는 시점에 채워진다. @DynamicPropertySource는 그 뒤에 들어와서 쓸 수 없다.
    static {
        System.setProperty("test.fake-kakao.url", "http://localhost:" + kakao.getAddress().getPort());
    }

    @Autowired
    WebApplicationContext context;

    @Autowired
    ClientRegistrationRepository registrations;

    MockMvc mvc;

    @TestConfiguration(proxyBeanMethods = false)
    @EnableMethodSecurity
    static class Site {

        @Bean
        OAuthLoginHandler oAuthLoginHandler() {
            return info -> {
                handled.add(info);
                return new OAuthLogin("member-" + info.providerId(), rolesToGrant);
            };
        }

        @Bean
        MemberController memberController() {
            return new MemberController();
        }
    }

    @RestController
    public static class MemberController {

        @GetMapping("/me")
        public String me(@AuthenticationPrincipal OAuthPrincipal principal) {
            return principal.userId() + "|" + principal.info().email();
        }

        @GetMapping("/admin")
        @PreAuthorize("hasRole('ADMIN')")
        public String admin() {
            return "admin";
        }

        @GetMapping("/member")
        @PreAuthorize("hasRole('USER')")
        public String member() {
            return "member";
        }

        @GetMapping("/super")
        @PreAuthorize("hasRole('SUPER_ADMIN')")
        public String superAdmin() {
            return "super";
        }
    }

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(context.getBean("springSecurityFilterChain", Filter.class))
                .build();
        userInfoStatus = 200;
        userInfoBody = KAKAO_USER;
        tokenDelayMillis = 0;
        userInfoDelayMillis = 0;
        tokenRequestBody = null;
        tokenRequestAuthorization = null;
        userInfoRequestAuthorization = null;
        rolesToGrant = Set.of("USER");
        handled.clear();
    }

    // --- 설정

    @Test
    void sendsUserToKakaoUsingDefaults() throws Exception {
        String location = mvc.perform(get("/oauth2/authorization/kakao"))
                .andExpect(status().is3xxRedirection())
                .andReturn().getResponse().getRedirectedUrl();

        assertThat(location).startsWith("https://kauth.kakao.com/oauth/authorize?");
        assertThat(URLDecoder.decode(location, StandardCharsets.UTF_8))
                .contains("client_id=kakao-client")
                .contains("redirect_uri=http://localhost/login/oauth2/code/kakao")
                .doesNotContain("scope=");
    }

    @Test
    void bindsEveryProviderFromClientIdAlone() {
        ClientRegistration kakaoRegistration = registrations.findByRegistrationId("kakao");
        assertThat(kakaoRegistration.getClientAuthenticationMethod())
                .isEqualTo(ClientAuthenticationMethod.CLIENT_SECRET_POST);
        assertThat(kakaoRegistration.getProviderDetails().getUserInfoEndpoint().getUserNameAttributeName())
                .isEqualTo("id");

        ClientRegistration discord = registrations.findByRegistrationId("discord");
        assertThat(discord.getProviderDetails().getTokenUri()).isEqualTo("https://discord.com/api/oauth2/token");
        assertThat(discord.getProviderDetails().getUserInfoEndpoint().getUri())
                .isEqualTo("https://discord.com/api/users/@me");
        assertThat(discord.getScopes()).containsExactlyInAnyOrder("identify", "email");

        ClientRegistration google = registrations.findByRegistrationId("google");
        assertThat(google.getProviderDetails().getAuthorizationUri()).contains("accounts.google.com");
        assertThat(google.getScopes()).containsExactlyInAnyOrder("profile", "email");
    }

    // --- 로그인

    @Test
    void loginHandsTheProviderUserToTheSiteAndKeepsTheSitesUserId() throws Exception {
        Login login = login();

        assertThat(login.redirect).doesNotContain("error");
        assertThat(handled).containsExactly(new OAuthUserInfo(
                OAuthProvider.KAKAO, "1234567890", "sample@sample.com", true,
                "홍길동", "http://yyy.kakao.com/img_640x640.jpg"));
        mvc.perform(get("/me").session(login.session))
                .andExpect(status().isOk())
                .andExpect(content().string("member-1234567890|sample@sample.com"));
    }

    @Test
    void sendsClientSecretInTheBodyAsKakaoRequires() throws Exception {
        login();

        assertThat(tokenRequestBody).contains("client_id=kakao-client", "client_secret=kakao-secret", "code=code-1");
        assertThat(tokenRequestAuthorization).isNull();
        assertThat(userInfoRequestAuthorization).isEqualTo("Bearer provider-token");
    }

    @Test
    void anonymousRequestIsNotServed() throws Exception {
        int status = mvc.perform(get("/me")).andReturn().getResponse().getStatus();

        assertThat(status).isNotEqualTo(200);
        assertThat(handled).isEmpty();
    }

    // --- 역할

    @Test
    void userRoleIsForbiddenFromAdminEndpoint() throws Exception {
        rolesToGrant = Set.of("USER");
        Login login = login();

        mvc.perform(get("/admin").session(login.session)).andExpect(status().isForbidden());
    }

    @Test
    void noRoleIsForbiddenFromAdminEndpoint() throws Exception {
        rolesToGrant = Set.of();
        Login login = login();

        mvc.perform(get("/admin").session(login.session)).andExpect(status().isForbidden());
        mvc.perform(get("/me").session(login.session)).andExpect(status().isOk());
    }

    @Test
    void adminRoleReachesAdminEndpoint() throws Exception {
        rolesToGrant = Set.of("USER", "ADMIN");
        Login login = login();

        mvc.perform(get("/admin").session(login.session))
                .andExpect(status().isOk())
                .andExpect(content().string("admin"));
    }

    @Test
    void roleNameWithPrefixWorksTheSame() throws Exception {
        rolesToGrant = Set.of("ROLE_ADMIN");
        Login login = login();

        mvc.perform(get("/admin").session(login.session)).andExpect(status().isOk());
    }

    // 실제 로그인을 거친 뒤 기본 역할의 상하 관계가 적용되는지 본다.
    @ParameterizedTest
    @CsvSource({
        "USER,        200, 403, 403",
        "ADMIN,       200, 200, 403",
        "SUPER_ADMIN, 200, 200, 200"
    })
    void defaultRolesFormAHierarchyAfterRealLogin(Role role, int member, int admin, int superAdmin) throws Exception {
        rolesToGrant = Set.of(role.name());
        Login login = login();

        mvc.perform(get("/member").session(login.session)).andExpect(status().is(member));
        mvc.perform(get("/admin").session(login.session)).andExpect(status().is(admin));
        mvc.perform(get("/super").session(login.session)).andExpect(status().is(superAdmin));
    }

    @Test
    void roleOutsideTheDefaultsDoesNotInheritMemberAccess() throws Exception {
        rolesToGrant = Set.of("MANAGER");
        Login login = login();

        mvc.perform(get("/member").session(login.session)).andExpect(status().isForbidden());
        mvc.perform(get("/me").session(login.session)).andExpect(status().isOk());
    }

    // --- provider 쪽 실패

    @Test
    void providerErrorFailsLoginWithoutCallingTheSite() throws Exception {
        userInfoStatus = 500;

        Login login = login();

        assertThat(login.redirect).contains("error");
        assertThat(handled).isEmpty();
        assertThat(mvc.perform(get("/me").session(login.session)).andReturn().getResponse().getStatus())
                .isNotEqualTo(200);
    }

    @Test
    void responseWithoutIdFailsLoginWithoutCallingTheSite() throws Exception {
        userInfoBody = "{\"kakao_account\": {\"email\": \"sample@sample.com\"}}";

        Login login = login();

        assertThat(login.redirect).contains("error");
        assertThat(handled).isEmpty();
    }

    @Test
    void responseThatIsNotJsonFailsLoginWithoutCallingTheSite() throws Exception {
        userInfoBody = "<html>maintenance</html>";

        Login login = login();

        assertThat(login.redirect).contains("error");
        assertThat(handled).isEmpty();
    }

    // 실제 제한값(읽기 5초)으로 돈다. 아래 두 테스트는 각각 5초쯤 걸린다.
    private static final long LONGER_THAN_THE_LIMIT = 9_000;
    private static final Duration GAVE_UP_BEFORE_THE_ANSWER = Duration.ofMillis(LONGER_THAN_THE_LIMIT - 1_500);

    @Test
    void tokenEndpointThatDoesNotAnswerFailsLoginInsteadOfHanging() throws Exception {
        tokenDelayMillis = LONGER_THAN_THE_LIMIT;
        long start = System.nanoTime();

        Login login = login();

        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(GAVE_UP_BEFORE_THE_ANSWER);
        assertThat(login.redirect).contains("error");
        assertThat(handled).isEmpty();
        assertThat(mvc.perform(get("/me").session(login.session)).andReturn().getResponse().getStatus())
                .isNotEqualTo(200);
    }

    @Test
    void userInfoEndpointThatDoesNotAnswerFailsLoginInsteadOfHanging() throws Exception {
        userInfoDelayMillis = LONGER_THAN_THE_LIMIT;
        long start = System.nanoTime();

        Login login = login();

        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(GAVE_UP_BEFORE_THE_ANSWER);
        assertThat(login.redirect).contains("error");
        assertThat(handled).isEmpty();
        assertThat(mvc.perform(get("/me").session(login.session)).andReturn().getResponse().getStatus())
                .isNotEqualTo(200);
    }

    @Test
    void callbackWithAForgedStateIsRejected() throws Exception {
        MockHttpSession session = new MockHttpSession();
        mvc.perform(get("/oauth2/authorization/kakao").session(session));

        mvc.perform(get("/login/oauth2/code/kakao").param("code", "code-1").param("state", "forged").session(session));

        assertThat(handled).isEmpty();
        assertThat(mvc.perform(get("/me").session(session)).andReturn().getResponse().getStatus()).isNotEqualTo(200);
    }

    // --- 도우미

    private record Login(MockHttpSession session, String redirect) {
    }

    private Login login() throws Exception {
        MockHttpSession session = new MockHttpSession();
        String location = mvc.perform(get("/oauth2/authorization/kakao").session(session))
                .andReturn().getResponse().getRedirectedUrl();
        String state = URLDecoder.decode(
                UriComponentsBuilder.fromUriString(location).build().getQueryParams().getFirst("state"),
                StandardCharsets.UTF_8);
        String redirect = mvc.perform(get("/login/oauth2/code/kakao")
                        .param("code", "code-1")
                        .param("state", state)
                        .session(session))
                .andExpect(status().is3xxRedirection())
                .andReturn().getResponse().getRedirectedUrl();
        return new Login(session, redirect);
    }

    private static HttpServer startFakeKakao() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            // 늦게 답하는 요청이 다음 테스트의 요청을 막지 않게 한다.
            server.setExecutor(Executors.newCachedThreadPool());
            server.createContext("/token", exchange -> {
                tokenRequestBody = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                tokenRequestAuthorization = exchange.getRequestHeaders().getFirst("Authorization");
                sleep(tokenDelayMillis);
                respond(exchange, 200,
                        "{\"access_token\": \"provider-token\", \"token_type\": \"bearer\", \"expires_in\": 3600}");
            });
            server.createContext("/me", exchange -> {
                userInfoRequestAuthorization = exchange.getRequestHeaders().getFirst("Authorization");
                sleep(userInfoDelayMillis);
                respond(exchange, userInfoStatus, userInfoBody);
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static void respond(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json;charset=UTF-8");
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }

    private static String resource(String path) {
        try (InputStream in = OAuthLoginFlowTest.class.getResourceAsStream(path)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
