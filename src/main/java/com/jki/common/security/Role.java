package com.jki.common.security;

/**
 * 기본 역할. 로그인한 회원에게만 붙는다.
 * 로그인하지 않은 방문자에게는 역할이 없다. 공개 주소는 permitAll()로 연다.
 *
 * 아래에 적힌 역할일수록 높고, 높은 역할은 그보다 낮은 역할을 모두 포함한다.
 * 상수의 순서가 곧 상하 관계다. 순서를 바꾸면 권한이 바뀐다.
 * DB에는 이름으로 저장한다(EnumType.STRING). 이름을 바꾸면 저장된 값과 맞지 않게 된다.
 */
public enum Role {

    /** 회원. */
    USER,

    /** 관리자. */
    ADMIN,

    /** 최고 관리자. */
    SUPER_ADMIN
}
