package testapp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jki.common.oauth.OAuthLogin;
import com.jki.common.oauth.OAuthLoginReloader;
import com.jki.common.oauth.OAuthPrincipal;
import com.jki.common.oauth.OAuthProvider;
import com.jki.common.oauth.OAuthUserInfo;
import com.jki.common.security.Role;
import jakarta.servlet.Filter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.WebApplicationContext;

/**
 * 사이트가 OAuthLoginReloader를 등록하면 로그인한 요청마다 회원의 지금 상태로 판단하는지 본다.
 * 세션에는 로그인 시점의 역할을 넣어 두고, reloader가 돌려주는 값을 바꿔 가며 확인한다.
 */
@SpringBootTest
class LoginReloadTest {

    private static final OAuthUserInfo INFO =
            new OAuthUserInfo(OAuthProvider.KAKAO, "7", "sample@sample.com", true, "홍길동", null);

    private static volatile Function<String, Optional<OAuthLogin>> reload;
    private static final List<String> reloaded = new CopyOnWriteArrayList<>();
    private static final AtomicInteger pagesServed = new AtomicInteger();

    @Autowired
    WebApplicationContext context;

    MockMvc mvc;

    @TestConfiguration(proxyBeanMethods = false)
    @EnableMethodSecurity
    static class Site {

        @Bean
        OAuthLoginReloader oAuthLoginReloader() {
            return userId -> {
                reloaded.add(userId);
                return reload.apply(userId);
            };
        }

        // 필터를 끼우는 코드가 사이트에는 없다. 라이브러리가 넣는다.
        @Bean
        SecurityFilterChain siteSecurity(HttpSecurity http) throws Exception {
            return http.authorizeHttpRequests(requests -> requests
                            .requestMatchers("/public", "/method/**").permitAll()
                            .requestMatchers("/url/super").hasRole("SUPER_ADMIN")
                            .requestMatchers("/url/admin", "/url/admin-async").hasRole("ADMIN")
                            .requestMatchers("/url/user").hasRole("USER")
                            .anyRequest().authenticated())
                    // 로그인이 필요하면 401, 권한이 모자라면 403으로 갈라서 본다.
                    .exceptionHandling(handling -> handling
                            .authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
                    .build();
        }

        @Bean
        Pages reloadPages() {
            return new Pages();
        }
    }

    @RestController
    public static class Pages {

        @GetMapping({"/url/user", "/url/admin", "/url/super", "/public", "/no-rule"})
        public String page() {
            pagesServed.incrementAndGet();
            return "ok";
        }

        // 서블릿 컨테이너가 같은 요청을 ASYNC 디스패치로 한 번 더 보낸다.
        @GetMapping("/url/admin-async")
        public Callable<String> adminAsync() {
            return () -> {
                pagesServed.incrementAndGet();
                return "ok";
            };
        }

        @GetMapping("/method/admin")
        @PreAuthorize("hasRole('ADMIN')")
        public String admin() {
            pagesServed.incrementAndGet();
            return "ok";
        }

        @GetMapping("/method/super")
        @PreAuthorize("hasRole('SUPER_ADMIN')")
        public String superAdmin() {
            pagesServed.incrementAndGet();
            return "ok";
        }

        /** 인증 객체의 타입, principal의 회원과 이메일, 권한 전체를 보여 준다. */
        @GetMapping("/no-rule/describe")
        public String describe(Authentication authentication, @AuthenticationPrincipal Object principal) {
            String authorities = authentication.getAuthorities().stream()
                    .map(GrantedAuthority::getAuthority).sorted().collect(Collectors.joining(","));
            String who = principal instanceof OAuthPrincipal oauth
                    ? oauth.userId() + "/" + (oauth.info() == null ? "no info" : oauth.info().email())
                            + "/" + oauth.getAuthorities()
                    : String.valueOf(principal);
            String registration = authentication instanceof OAuth2AuthenticationToken token
                    ? token.getAuthorizedClientRegistrationId() : "-";
            return authentication.getClass().getSimpleName() + "|" + registration + "|" + who + "|" + authorities;
        }
    }

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(context.getBean("springSecurityFilterChain", Filter.class))
                .build();
        reload = userId -> Optional.of(new OAuthLogin(userId, Role.USER));
        reloaded.clear();
        pagesServed.set(0);
    }

    // --- 도우미

    /** 카카오로 로그인해 그 역할을 받은 세션. */
    private static MockHttpSession loggedInAs(Role role) {
        OAuthPrincipal principal = new OAuthPrincipal(INFO, new OAuthLogin("member-1", role));
        return sessionHolding(new OAuth2AuthenticationToken(principal, principal.getAuthorities(), "kakao"));
    }

    private static MockHttpSession sessionHolding(Authentication authentication) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(
                HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY,
                new SecurityContextImpl(authentication));
        return session;
    }

    private static void nowIs(Role role) {
        reload = userId -> Optional.of(new OAuthLogin(userId, role));
    }

    private int statusOf(MockHttpSession session, String path) throws Exception {
        return mvc.perform(get(path).session(session)).andReturn().getResponse().getStatus();
    }

    // --- 역할이 바뀐 회원

    // 열은 hasRole('USER'), hasRole('ADMIN'), hasRole('SUPER_ADMIN') 순서다.
    @ParameterizedTest
    @CsvSource({
        // 로그인 때 역할, 지금 역할
        "USER,        USER,        200, 403, 403",
        "ADMIN,       USER,        200, 403, 403",
        "SUPER_ADMIN, USER,        200, 403, 403",
        "SUPER_ADMIN, ADMIN,       200, 200, 403",
        "USER,        ADMIN,       200, 200, 403",
        "USER,        SUPER_ADMIN, 200, 200, 200",
        "ADMIN,       ADMIN,       200, 200, 403"
    })
    void accessFollowsTheRoleOfNowNotTheRoleAtLogin(Role atLogin, Role now, int user, int admin, int superAdmin)
            throws Exception {
        MockHttpSession session = loggedInAs(atLogin);
        nowIs(now);

        assertThat(statusOf(session, "/url/user")).isEqualTo(user);
        assertThat(statusOf(session, "/url/admin")).isEqualTo(admin);
        assertThat(statusOf(session, "/url/super")).isEqualTo(superAdmin);
        assertThat(statusOf(session, "/method/admin")).isEqualTo(admin);
        assertThat(statusOf(session, "/method/super")).isEqualTo(superAdmin);
        // 역할이 바뀌어도 로그인은 그대로다.
        assertThat(statusOf(session, "/no-rule")).isEqualTo(200);
    }

    @Test
    void memberWhoLostEveryRoleStaysLoggedInWithoutRoles() throws Exception {
        MockHttpSession session = loggedInAs(Role.ADMIN);
        reload = userId -> Optional.of(new OAuthLogin(userId, Set.of()));

        assertThat(statusOf(session, "/no-rule")).isEqualTo(200);
        assertThat(statusOf(session, "/url/user")).isEqualTo(403);
    }

    @Test
    void roleOutsideTheDefaultsReplacesTheOldRole() throws Exception {
        MockHttpSession session = loggedInAs(Role.ADMIN);
        reload = userId -> Optional.of(new OAuthLogin(userId, Set.of("MANAGER")));

        mvc.perform(get("/no-rule/describe").session(session))
                .andExpect(content().string(
                        "OAuth2AuthenticationToken|kakao|member-1/sample@sample.com/[ROLE_MANAGER]|ROLE_MANAGER"));
    }

    // 세션에 든 값을 고쳐 쓰지 않는다. 요청마다 reloader의 답으로 판단한다.
    @Test
    void roleThatComesBackIsHonouredAgain() throws Exception {
        MockHttpSession session = loggedInAs(Role.ADMIN);

        nowIs(Role.USER);
        assertThat(statusOf(session, "/url/admin")).isEqualTo(403);
        nowIs(Role.ADMIN);
        assertThat(statusOf(session, "/url/admin")).isEqualTo(200);
    }

    // --- 정지되었거나 없는 회원

    @Test
    void memberWhoIsGoneIsLoggedOut() throws Exception {
        MockHttpSession session = loggedInAs(Role.USER);
        reload = userId -> Optional.empty();

        assertThat(statusOf(session, "/no-rule")).isEqualTo(401);

        assertThat(session.isInvalid()).isTrue();
        assertThat(pagesServed).hasValue(0);
    }

    @Test
    void afterBeingLoggedOutTheBrowserIsAnOrdinaryVisitor() throws Exception {
        MockHttpSession session = loggedInAs(Role.USER);
        reload = userId -> Optional.empty();
        mvc.perform(get("/no-rule").session(session));
        reloaded.clear();

        // 브라우저는 끊긴 세션의 쿠키를 그대로 보낸다. 서버에는 그 세션이 없으므로 새 세션으로 온 것과 같다.
        MockHttpSession next = new MockHttpSession();
        assertThat(statusOf(next, "/no-rule")).isEqualTo(401);
        assertThat(statusOf(next, "/public")).isEqualTo(200);
        assertThat(reloaded).isEmpty();
    }

    // 공개 주소라도 끊긴 로그인으로는 한 번 401을 받는다. 그 뒤로는 방문자다.
    @Test
    void memberWhoIsGoneIsLoggedOutEvenOnAPublicUrl() throws Exception {
        MockHttpSession session = loggedInAs(Role.USER);
        reload = userId -> Optional.empty();

        assertThat(statusOf(session, "/public")).isEqualTo(401);
        assertThat(session.isInvalid()).isTrue();
    }

    @Test
    void adminWhoIsGoneGetsLoginRequiredNotForbidden() throws Exception {
        MockHttpSession session = loggedInAs(Role.SUPER_ADMIN);
        reload = userId -> Optional.empty();

        assertThat(statusOf(session, "/url/super")).isEqualTo(401);
        assertThat(statusOf(loggedInAs(Role.SUPER_ADMIN), "/method/super")).isEqualTo(401);
    }

    // --- 비동기로 응답하는 주소

    private MvcResult asyncResponse(MockHttpSession session, String path) throws Exception {
        MvcResult started = mvc.perform(get(path).session(session)).andExpect(request().asyncStarted()).andReturn();
        return mvc.perform(asyncDispatch(started)).andReturn();
    }

    // 두 번째 디스패치가 세션의 옛 역할로 판단하면 403이 된다.
    @Test
    void promotedMemberReachesAnAsyncPage() throws Exception {
        MockHttpSession session = loggedInAs(Role.USER);
        nowIs(Role.ADMIN);

        MvcResult result = asyncResponse(session, "/url/admin-async");

        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        assertThat(result.getResponse().getContentAsString()).isEqualTo("ok");
    }

    @Test
    void demotedMemberIsForbiddenFromAnAsyncPageBeforeItRuns() throws Exception {
        MockHttpSession session = loggedInAs(Role.ADMIN);
        nowIs(Role.USER);

        assertThat(statusOf(session, "/url/admin-async")).isEqualTo(403);
        assertThat(pagesServed).hasValue(0);
    }

    @Test
    void memberWhoIsGoneWhileAnAsyncPageRunsDoesNotGetTheAnswer() throws Exception {
        MockHttpSession session = loggedInAs(Role.ADMIN);
        nowIs(Role.ADMIN);
        MvcResult started = mvc.perform(get("/url/admin-async").session(session))
                .andExpect(request().asyncStarted()).andReturn();
        reload = userId -> Optional.empty();

        MvcResult result = mvc.perform(asyncDispatch(started)).andReturn();

        assertThat(result.getResponse().getStatus()).isEqualTo(401);
        assertThat(result.getResponse().getContentAsString()).isEmpty();
        assertThat(session.isInvalid()).isTrue();
    }

    // 디스패치마다 한 번이다. 비동기 주소는 요청 하나에 두 번 묻는다.
    @Test
    void asksOncePerDispatchOfAnAsyncRequest() throws Exception {
        nowIs(Role.ADMIN);

        asyncResponse(loggedInAs(Role.ADMIN), "/url/admin-async");

        assertThat(reloaded).containsExactly("member-1", "member-1");
    }

    // --- 언제 호출되는가

    @Test
    void asksOncePerRequestWithTheSitesUserId() throws Exception {
        MockHttpSession session = loggedInAs(Role.USER);

        mvc.perform(get("/no-rule").session(session)).andExpect(status().isOk());

        assertThat(reloaded).containsExactly("member-1");
    }

    @Test
    void asksAgainOnEveryRequest() throws Exception {
        MockHttpSession session = loggedInAs(Role.USER);

        mvc.perform(get("/no-rule").session(session));
        mvc.perform(get("/public").session(session));
        mvc.perform(get("/url/admin").session(session));

        assertThat(reloaded).containsExactly("member-1", "member-1", "member-1");
    }

    @Test
    void doesNotAskForAVisitor() throws Exception {
        assertThat(statusOf(new MockHttpSession(), "/public")).isEqualTo(200);
        assertThat(statusOf(new MockHttpSession(), "/no-rule")).isEqualTo(401);

        assertThat(reloaded).isEmpty();
    }

    // 사이트가 다른 방식으로 넣은 로그인은 건드리지 않는다.
    @Test
    void doesNotAskForALoginThatIsNotOurs() throws Exception {
        MockHttpSession session = sessionHolding(new UsernamePasswordAuthenticationToken(
                "bob", null, List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))));
        reload = userId -> Optional.empty();

        assertThat(statusOf(session, "/url/admin")).isEqualTo(200);
        assertThat(reloaded).isEmpty();
    }

    // --- 인증 객체

    @Test
    void unchangedLoginIsLeftAsItIs() throws Exception {
        mvc.perform(get("/no-rule/describe").session(loggedInAs(Role.USER)))
                .andExpect(content().string(
                        "OAuth2AuthenticationToken|kakao|member-1/sample@sample.com/[ROLE_USER]|ROLE_USER"));
    }

    @Test
    void changedRoleKeepsTheKindOfLoginAndTheProviderInfo() throws Exception {
        nowIs(Role.ADMIN);

        mvc.perform(get("/no-rule/describe").session(loggedInAs(Role.USER)))
                .andExpect(content().string(
                        "OAuth2AuthenticationToken|kakao|member-1/sample@sample.com/[ROLE_ADMIN]|ROLE_ADMIN"));
    }

    // 개발용 로그인처럼 사이트가 OAuth 없이 만든 로그인도 같은 방식으로 다시 읽는다.
    @Test
    void loginMadeWithoutAProviderIsReloadedToo() throws Exception {
        OAuthPrincipal principal = new OAuthPrincipal(new OAuthLogin("dev-1", Role.USER));
        MockHttpSession session = sessionHolding(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
        nowIs(Role.ADMIN);

        mvc.perform(get("/no-rule/describe").session(session))
                .andExpect(content().string(
                        "UsernamePasswordAuthenticationToken|-|dev-1/no info/[ROLE_ADMIN]|ROLE_ADMIN"));
        assertThat(statusOf(session, "/url/admin")).isEqualTo(200);
        assertThat(reloaded).containsOnly("dev-1");
    }

    // Spring Security나 사이트가 로그인에 따로 붙인 권한은 역할이 바뀌어도 남는다.
    @Test
    void authoritiesThatDidNotComeFromRolesSurviveARoleChange() throws Exception {
        OAuthPrincipal principal = new OAuthPrincipal(INFO, new OAuthLogin("member-1", Role.ADMIN));
        List<GrantedAuthority> authorities = new ArrayList<>(principal.getAuthorities());
        authorities.add(new SimpleGrantedAuthority("SCOPE_profile"));
        MockHttpSession session = sessionHolding(new OAuth2AuthenticationToken(principal, authorities, "kakao"));
        nowIs(Role.USER);

        mvc.perform(get("/no-rule/describe").session(session))
                .andExpect(content().string(
                        "OAuth2AuthenticationToken|kakao|member-1/sample@sample.com/[ROLE_USER]"
                                + "|ROLE_USER,SCOPE_profile"));
    }

    // --- 사이트가 직접 만든 인증 타입

    /** toBuilder를 재정의하지 않은 토큰. Spring Security가 역할을 바꿀 때 다른 타입의 인증 객체를 만든다. */
    static class SiteToken extends AbstractAuthenticationToken {

        private static final long serialVersionUID = 1L;
        private final transient Object principal;

        SiteToken(Object principal, Collection<? extends GrantedAuthority> authorities) {
            super(authorities);
            this.principal = principal;
            setAuthenticated(true);
        }

        @Override
        public Object getCredentials() {
            return null;
        }

        @Override
        public Object getPrincipal() {
            return principal;
        }
    }

    /** README가 권하는 대로 toBuilder를 재정의한 토큰. */
    static class SiteTokenWithBuilder extends AbstractAuthenticationToken {

        private static final long serialVersionUID = 1L;
        private final transient Object principal;

        SiteTokenWithBuilder(Object principal, Collection<? extends GrantedAuthority> authorities) {
            super(authorities);
            this.principal = principal;
            setAuthenticated(true);
        }

        private SiteTokenWithBuilder(Builder builder) {
            super(builder);
            this.principal = builder.principal;
        }

        @Override
        public Object getCredentials() {
            return null;
        }

        @Override
        public Object getPrincipal() {
            return principal;
        }

        @Override
        public Builder toBuilder() {
            return new Builder(this);
        }

        static final class Builder extends AbstractAuthenticationBuilder<Builder> {

            private Object principal;

            Builder(SiteTokenWithBuilder token) {
                super(token);
                this.principal = token.principal;
            }

            @Override
            public Builder principal(Object principal) {
                this.principal = principal;
                return this;
            }

            @Override
            public SiteTokenWithBuilder build() {
                return new SiteTokenWithBuilder(this);
            }
        }
    }

    // 타입은 유지되지 않는다. 회원과 새 역할은 그대로 전달된다.
    @Test
    void siteTokenGetsTheNewRoleAndKeepsTheMember() throws Exception {
        OAuthPrincipal principal = new OAuthPrincipal(new OAuthLogin("dev-1", Role.USER));
        MockHttpSession session = sessionHolding(new SiteToken(principal, principal.getAuthorities()));
        nowIs(Role.ADMIN);

        assertThat(mvc.perform(get("/no-rule/describe").session(session)).andReturn().getResponse().getContentAsString())
                .endsWith("|-|dev-1/no info/[ROLE_ADMIN]|ROLE_ADMIN");
        assertThat(statusOf(session, "/url/admin")).isEqualTo(200);
    }

    @Test
    void siteTokenThatOverridesToBuilderKeepsItsTypeToo() throws Exception {
        OAuthPrincipal principal = new OAuthPrincipal(new OAuthLogin("dev-1", Role.USER));
        MockHttpSession session = sessionHolding(new SiteTokenWithBuilder(principal, principal.getAuthorities()));
        nowIs(Role.ADMIN);

        mvc.perform(get("/no-rule/describe").session(session))
                .andExpect(content().string("SiteTokenWithBuilder|-|dev-1/no info/[ROLE_ADMIN]|ROLE_ADMIN"));
        assertThat(statusOf(session, "/url/admin")).isEqualTo(200);
    }

    @Test
    void sessionKeepsWhatItHadAtLogin() throws Exception {
        MockHttpSession session = loggedInAs(Role.ADMIN);
        nowIs(Role.USER);

        mvc.perform(get("/url/admin").session(session)).andExpect(status().isForbidden());

        SecurityContext stored = (SecurityContext) session.getAttribute(
                HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY);
        assertThat(stored.getAuthentication().getAuthorities())
                .extracting(GrantedAuthority::getAuthority).containsExactly("ROLE_ADMIN");
    }

    // --- 사이트 구현의 실수와 장애

    @Test
    void reloaderThatFailsStopsTheRequest() {
        MockHttpSession session = loggedInAs(Role.ADMIN);
        reload = userId -> {
            throw new IllegalStateException("DB에 연결할 수 없습니다");
        };

        Throwable thrown = catchThrowable(() -> mvc.perform(get("/url/admin").session(session)));

        assertThat(thrown).isInstanceOf(IllegalStateException.class).hasMessage("DB에 연결할 수 없습니다");
        assertThat(pagesServed).hasValue(0);
        assertThat(session.isInvalid()).isFalse();
    }

    @Test
    void reloaderThatReturnsNullStopsTheRequest() {
        MockHttpSession session = loggedInAs(Role.ADMIN);
        reload = userId -> null;

        Throwable thrown = catchThrowable(() -> mvc.perform(get("/public").session(session)));

        assertThat(thrown).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("reload").hasMessageContaining("null");
        assertThat(pagesServed).hasValue(0);
    }

    @Test
    void reloaderThatAnswersWithAnotherMemberStopsTheRequest() {
        MockHttpSession session = loggedInAs(Role.USER);
        reload = userId -> Optional.of(new OAuthLogin("member-2", Role.SUPER_ADMIN));

        Throwable thrown = catchThrowable(() -> mvc.perform(get("/url/super").session(session)));

        assertThat(thrown).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("member-1").hasMessageContaining("member-2");
        assertThat(pagesServed).hasValue(0);
    }
}
