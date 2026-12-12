package testapp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.jki.common.oauth.OAuthLogin;
import com.jki.common.oauth.OAuthLoginReloader;
import com.jki.common.oauth.OAuthPrincipal;
import com.jki.common.security.Role;
import jakarta.servlet.Filter;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.WebApplicationContext;

/** SecurityFilterChain이 둘인 사이트. 어느 체인으로 들어온 요청이든 회원의 지금 상태를 본다. */
@SpringBootTest
class LoginReloadTwoChainsTest {

    private static volatile boolean memberIsGone;
    private static final List<String> reloaded = new CopyOnWriteArrayList<>();

    @Autowired
    WebApplicationContext context;

    MockMvc mvc;

    @TestConfiguration(proxyBeanMethods = false)
    static class Site {

        @Bean
        OAuthLoginReloader twoChainsReloader() {
            return userId -> {
                reloaded.add(userId);
                return memberIsGone ? Optional.empty() : Optional.of(new OAuthLogin(userId, Role.USER));
            };
        }

        @Bean
        @Order(1)
        SecurityFilterChain apiSecurity(HttpSecurity http) throws Exception {
            return http.securityMatcher("/api/**")
                    .authorizeHttpRequests(requests -> requests
                            .requestMatchers("/api/admin").hasRole("ADMIN")
                            .anyRequest().authenticated())
                    .exceptionHandling(handling -> handling
                            .authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
                    .build();
        }

        @Bean
        @Order(2)
        SecurityFilterChain pageSecurity(HttpSecurity http) throws Exception {
            return http.authorizeHttpRequests(requests -> requests
                            .requestMatchers("/page/admin").hasRole("ADMIN")
                            .anyRequest().authenticated())
                    .exceptionHandling(handling -> handling
                            .authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
                    .build();
        }

        @Bean
        Pages twoChainsPages() {
            return new Pages();
        }
    }

    @RestController
    public static class Pages {

        @GetMapping({"/api/me", "/api/admin", "/page/me", "/page/admin"})
        public String page() {
            return "ok";
        }
    }

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(context.getBean("springSecurityFilterChain", Filter.class))
                .build();
        memberIsGone = false;
        reloaded.clear();
    }

    private static MockHttpSession loggedInAsAdmin() {
        OAuthPrincipal principal = new OAuthPrincipal(new OAuthLogin("member-1", Role.ADMIN));
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(
                HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY,
                new SecurityContextImpl(
                        new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities())));
        return session;
    }

    private int statusOf(MockHttpSession session, String path) throws Exception {
        return mvc.perform(get(path).session(session)).andReturn().getResponse().getStatus();
    }

    // 세션은 ADMIN이지만 지금은 USER다.
    @ParameterizedTest
    @ValueSource(strings = {"/api", "/page"})
    void demotedAdminIsForbiddenInEitherChain(String chain) throws Exception {
        MockHttpSession session = loggedInAsAdmin();

        assertThat(statusOf(session, chain + "/admin")).isEqualTo(403);
        assertThat(statusOf(session, chain + "/me")).isEqualTo(200);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api", "/page"})
    void memberWhoIsGoneIsLoggedOutInEitherChain(String chain) throws Exception {
        MockHttpSession session = loggedInAsAdmin();
        memberIsGone = true;

        assertThat(statusOf(session, chain + "/me")).isEqualTo(401);
        assertThat(session.isInvalid()).isTrue();
    }

    @Test
    void asksOncePerRequestEvenWithTwoChains() throws Exception {
        MockHttpSession session = loggedInAsAdmin();

        statusOf(session, "/api/me");
        statusOf(session, "/page/me");

        assertThat(reloaded).containsExactly("member-1", "member-1");
    }
}
