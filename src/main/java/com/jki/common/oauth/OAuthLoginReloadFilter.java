package com.jki.common.oauth;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.util.Optional;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextHolderStrategy;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 로그인한 요청마다 회원의 지금 상태를 다시 읽어 그 값으로 판단하게 한다.
 * 세션에 든 값은 고치지 않는다. 요청마다 다시 읽으므로 고칠 필요가 없다.
 */
final class OAuthLoginReloadFilter extends OncePerRequestFilter {

    private final SecurityContextHolderStrategy contextHolder = SecurityContextHolder.getContextHolderStrategy();
    private final OAuthLoginReloader reloader;

    OAuthLoginReloadFilter(OAuthLoginReloader reloader) {
        this.reloader = reloader;
    }

    // Callable이나 DeferredResult를 돌려주는 주소는 ASYNC 디스패치로 한 번 더 들어와 권한 검사를 다시 받는다.
    // 그때도 지금 상태로 판단해야 한다. 건너뛰면 세션의 옛 역할로 판단한다.
    @Override
    protected boolean shouldNotFilterAsyncDispatch() {
        return false;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication authentication = contextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof OAuthPrincipal principal) {
            reload(authentication, principal, request);
        }
        chain.doFilter(request, response);
    }

    private void reload(Authentication authentication, OAuthPrincipal principal, HttpServletRequest request) {
        Optional<OAuthLogin> reloaded = reloader.reload(principal.userId());
        if (reloaded == null) {
            throw new IllegalStateException(reloader.getClass().getName() + ".reload이 null을 반환했습니다.");
        }
        if (reloaded.isEmpty()) {
            HttpSession session = request.getSession(false);
            if (session != null) {
                session.invalidate();
            }
            // ExceptionTranslationFilter가 받아서 인증을 비우고 사이트의 AuthenticationEntryPoint로 넘긴다.
            throw new DisabledException("정지되었거나 없는 회원입니다.");
        }
        OAuthLogin login = reloaded.get();
        if (!login.userId().equals(principal.userId())) {
            throw new IllegalStateException(reloader.getClass().getName() + ".reload이 다른 회원을 반환했습니다: "
                    + principal.userId() + " -> " + login.userId());
        }
        OAuthPrincipal current = principal.with(login);
        if (current.getAuthorities().equals(principal.getAuthorities())) {
            return;
        }
        // 역할에서 나온 권한만 바꾼다. Spring Security나 사이트가 로그인에 따로 붙인 권한은 남긴다.
        Authentication updated = authentication.toBuilder()
                .principal(current)
                .authorities(authorities -> {
                    authorities.removeAll(principal.getAuthorities());
                    authorities.addAll(current.getAuthorities());
                })
                .build();
        // 세션에서 꺼낸 context를 고치면 세션에 든 값이 같이 바뀐다. 새 context를 쓴다.
        SecurityContext context = contextHolder.createEmptyContext();
        context.setAuthentication(updated);
        contextHolder.setContext(context);
    }
}
