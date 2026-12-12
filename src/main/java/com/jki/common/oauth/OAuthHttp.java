package com.jki.common.oauth;

import java.net.http.HttpClient;
import java.time.Duration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.http.converter.FormHttpMessageConverter;
import org.springframework.security.oauth2.client.endpoint.OAuth2AccessTokenResponseClient;
import org.springframework.security.oauth2.client.endpoint.OAuth2AuthorizationCodeGrantRequest;
import org.springframework.security.oauth2.client.endpoint.RestClientAuthorizationCodeTokenResponseClient;
import org.springframework.security.oauth2.client.http.OAuth2ErrorResponseErrorHandler;
import org.springframework.security.oauth2.core.http.converter.OAuth2AccessTokenResponseHttpMessageConverter;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestOperations;
import org.springframework.web.client.RestTemplate;

/**
 * 로그인할 때 provider를 부르는 HTTP 클라이언트.
 * Spring Security의 기본 클라이언트는 시간 제한이 없어서 provider가 답하지 않으면 로그인 요청마다 스레드가 묶인다.
 * 변환기와 오류 처리는 Spring Security의 기본과 같게 두고 시간 제한만 더한다.
 */
// RestTemplate과 defaultStatusHandler는 지원 종료가 예고되었지만 Spring Security 7.2의 기본 클라이언트가 아직 이것을 쓴다.
// DefaultOAuth2UserService에는 setRestOperations 말고 클라이언트를 바꿀 방법이 없다.
@SuppressWarnings("removal")
final class OAuthHttp {

    static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(3);
    static final Duration READ_TIMEOUT = Duration.ofSeconds(5);

    private OAuthHttp() {
    }

    /** 인가 코드를 토큰으로 바꾸는 호출. */
    static OAuth2AccessTokenResponseClient<OAuth2AuthorizationCodeGrantRequest> tokenClient(
            Duration connectTimeout, Duration readTimeout) {
        RestClientAuthorizationCodeTokenResponseClient client = new RestClientAuthorizationCodeTokenResponseClient();
        client.setRestClient(RestClient.builder()
                .requestFactory(requestFactory(connectTimeout, readTimeout))
                .configureMessageConverters(converters -> converters
                        .addCustomConverter(new FormHttpMessageConverter())
                        .addCustomConverter(new OAuth2AccessTokenResponseHttpMessageConverter()))
                .defaultStatusHandler(new OAuth2ErrorResponseErrorHandler())
                .build());
        return client;
    }

    /** 사용자 정보를 받는 호출. */
    static RestOperations userInfo(Duration connectTimeout, Duration readTimeout) {
        RestTemplate rest = new RestTemplate(requestFactory(connectTimeout, readTimeout));
        rest.setErrorHandler(new OAuth2ErrorResponseErrorHandler());
        return rest;
    }

    private static JdkClientHttpRequestFactory requestFactory(Duration connectTimeout, Duration readTimeout) {
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(connectTimeout).build());
        factory.setReadTimeout(readTimeout);
        return factory;
    }
}
