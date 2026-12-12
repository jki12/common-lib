package testapp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jki.common.oauth.OAuthLogin;
import com.jki.common.oauth.OAuthPrincipal;
import com.jki.common.oauth.OAuthProvider;
import com.jki.common.oauth.OAuthUserInfo;
import com.jki.common.security.Role;
import jakarta.servlet.Filter;
import java.util.Set;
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
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.WebApplicationContext;

/**
 * README가 권하는 모양의 사이트 설정이다. 공개 주소는 permitAll, 나머지는 기본으로 막는다.
 * 역할 계층은 라이브러리가 넣는다. 누가 어디에 들어갈 수 있는지를 표로 고정한다.
 */
@SpringBootTest
class RoleAccessTest {

    private static final String[] PATHS = {
        "/url/user", "/url/admin", "/url/super", "/method/user", "/method/admin", "/method/super"
    };

    @Autowired
    WebApplicationContext context;

    MockMvc mvc;

    @TestConfiguration(proxyBeanMethods = false)
    @EnableMethodSecurity
    static class Site {

        @Bean
        SecurityFilterChain siteSecurity(HttpSecurity http) throws Exception {
            return http.authorizeHttpRequests(requests -> requests
                            // /method/** 는 URL에서는 열고 @PreAuthorize로만 막는다.
                            .requestMatchers("/public", "/whoami", "/method/**").permitAll()
                            .requestMatchers("/url/super").hasRole("SUPER_ADMIN")
                            .requestMatchers("/url/admin").hasRole("ADMIN")
                            .requestMatchers("/url/user").hasRole("USER")
                            .anyRequest().authenticated())
                    .build();
        }

        @Bean
        Pages pages() {
            return new Pages();
        }
    }

    @RestController
    public static class Pages {

        @GetMapping({"/url/user", "/url/admin", "/url/super", "/public", "/no-rule"})
        public String page() {
            return "ok";
        }

        @GetMapping("/method/user")
        @PreAuthorize("hasRole('USER')")
        public String user() {
            return "ok";
        }

        @GetMapping("/method/admin")
        @PreAuthorize("hasRole('ADMIN')")
        public String admin() {
            return "ok";
        }

        @GetMapping("/method/super")
        @PreAuthorize("hasRole('SUPER_ADMIN')")
        public String superAdmin() {
            return "ok";
        }

        @GetMapping("/method/anonymous-authority")
        @PreAuthorize("hasRole('ANONYMOUS')")
        public String anonymousAuthority() {
            return "ok";
        }

        @GetMapping("/whoami")
        public String whoAmI(@AuthenticationPrincipal OAuthPrincipal principal) {
            return principal == null ? "no principal" : principal.userId();
        }
    }

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(context.getBean("springSecurityFilterChain", Filter.class))
                .build();
    }

    /** "anonymous"는 로그인하지 않은 요청, "none"은 역할이 없는 로그인, 그 외는 그 역할로 로그인한 세션이다. */
    private static MockHttpSession sessionOf(String who) {
        MockHttpSession session = new MockHttpSession();
        if (who.equals("anonymous")) {
            return session;
        }
        OAuthPrincipal principal = new OAuthPrincipal(
                new OAuthUserInfo(OAuthProvider.KAKAO, "7", null, false, null, null),
                new OAuthLogin("member-1", who.equals("none") ? Set.of() : Set.of(who)));
        session.setAttribute(
                HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY,
                new SecurityContextImpl(new OAuth2AuthenticationToken(principal, principal.getAuthorities(), "kakao")));
        return session;
    }

    /** 개발용 로그인처럼 사이트가 OAuth 없이 직접 만든 로그인. */
    private static MockHttpSession sessionWithoutProvider(String userId, Role role) {
        OAuthPrincipal principal = new OAuthPrincipal(new OAuthLogin(userId, role));
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(
                HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY,
                new SecurityContextImpl(
                        new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities())));
        return session;
    }

    @Test
    void loginMadeWithoutAProviderIsTreatedLikeAnyOtherLogin() throws Exception {
        MockHttpSession session = sessionWithoutProvider("dev-1", Role.ADMIN);

        mvc.perform(get("/whoami").session(session)).andExpect(content().string("dev-1"));
        mvc.perform(get("/no-rule").session(session)).andExpect(status().isOk());
        mvc.perform(get("/url/user").session(session)).andExpect(status().isOk());
        mvc.perform(get("/url/admin").session(session)).andExpect(status().isOk());
        mvc.perform(get("/url/super").session(session)).andExpect(status().isForbidden());
        mvc.perform(get("/method/admin").session(session)).andExpect(status().isOk());
        mvc.perform(get("/method/super").session(session)).andExpect(status().isForbidden());
    }

    private int statusOf(String who, String path) throws Exception {
        return mvc.perform(get(path).session(sessionOf(who))).andReturn().getResponse().getStatus();
    }

    // 열은 hasRole('USER'), hasRole('ADMIN'), hasRole('SUPER_ADMIN') 순서다. URL 규칙과 @PreAuthorize 양쪽에 대입한다.
    @ParameterizedTest
    @CsvSource({
        "anonymous,   403, 403, 403",
        "USER,        200, 403, 403",
        "ADMIN,       200, 200, 403",
        "SUPER_ADMIN, 200, 200, 200",
        // 기본 역할이 아니면 로그인했어도 아무것도 물려받지 않는다.
        "MANAGER,     403, 403, 403",
        "GUEST,       403, 403, 403",
        "none,        403, 403, 403",
        // 대소문자가 다르면 다른 역할이다.
        "admin,       403, 403, 403",
        "Super_Admin, 403, 403, 403"
    })
    void accessByRole(String who, int user, int admin, int superAdmin) throws Exception {
        int[] expected = {user, admin, superAdmin, user, admin, superAdmin};

        for (int i = 0; i < PATHS.length; i++) {
            assertThat(statusOf(who, PATHS[i])).as("%s -> %s", who, PATHS[i]).isEqualTo(expected[i]);
        }
    }

    @ParameterizedTest
    @CsvSource({"anonymous", "none", "USER", "MANAGER", "SUPER_ADMIN"})
    void publicUrlIsOpenToEveryone(String who) throws Exception {
        assertThat(statusOf(who, "/public")).isEqualTo(200);
    }

    // 규칙을 적지 않은 주소는 로그인해야 들어간다. 역할은 필요 없다.
    @ParameterizedTest
    @CsvSource({"anonymous, 403", "none, 200", "MANAGER, 200", "USER, 200"})
    void urlWithoutARuleNeedsLoginOnly(String who, int expected) throws Exception {
        assertThat(statusOf(who, "/no-rule")).isEqualTo(expected);
    }

    // 라이브러리는 비로그인 요청의 권한을 건드리지 않는다. Spring Security의 ROLE_ANONYMOUS 그대로다.
    @ParameterizedTest
    @CsvSource({"anonymous, 200", "USER, 403", "SUPER_ADMIN, 403"})
    void libraryLeavesTheAnonymousAuthorityAlone(String who, int expected) throws Exception {
        assertThat(statusOf(who, "/method/anonymous-authority")).isEqualTo(expected);
    }

    @Test
    void visitorOnAPublicPageHasNoPrincipal() throws Exception {
        mvc.perform(get("/whoami")).andExpect(status().isOk()).andExpect(content().string("no principal"));
    }

    @Test
    void memberOnAPublicPageHasAPrincipal() throws Exception {
        mvc.perform(get("/whoami").session(sessionOf("USER")))
                .andExpect(status().isOk())
                .andExpect(content().string("member-1"));
    }
}
