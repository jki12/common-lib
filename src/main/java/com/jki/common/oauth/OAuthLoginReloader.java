package com.jki.common.oauth;

import java.util.Optional;

/**
 * 로그인한 회원의 지금 상태를 다시 읽는다. 사이트가 구현해서 빈으로 등록하면 로그인한 요청마다 호출된다.
 * 등록하지 않으면 역할과 정지 여부는 로그인 시점의 값으로 남는다.
 * 요청마다 호출되므로 회원 조회 한 번 정도의 가벼운 일만 한다.
 */
public interface OAuthLoginReloader {

    /**
     * 역할이 세션과 다르면 이 요청부터 새 역할로 판단한다.
     * 비어 있는 Optional을 돌려주면 세션을 끊고 로그인하지 않은 요청으로 처리한다. 공개 주소로 온 요청도 마찬가지다.
     *
     * @param userId OAuthLoginHandler가 돌려준 회원 식별자
     * @return 회원의 지금 역할. 정지되었거나 없는 회원이면 비어 있는 Optional
     */
    Optional<OAuthLogin> reload(String userId);
}
