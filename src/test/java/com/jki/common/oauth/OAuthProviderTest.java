package com.jki.common.oauth;

import static com.jki.common.oauth.OAuthProvider.DISCORD;
import static com.jki.common.oauth.OAuthProvider.GOOGLE;
import static com.jki.common.oauth.OAuthProvider.KAKAO;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.json.JsonParserFactory;

class OAuthProviderTest {

    static Map<String, Object> json(String json) {
        return JsonParserFactory.getJsonParser().parseMap(json);
    }

    static Map<String, Object> sample(OAuthProvider provider) throws IOException {
        String path = "/oauth/" + provider.registrationId() + ".json";
        try (InputStream in = OAuthProviderTest.class.getResourceAsStream(path)) {
            assertThat(in).as("src/test/resources%s가 있어야 한다", path).isNotNull();
            return json(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        }
    }

    private static String idKey(OAuthProvider provider) {
        return provider == GOOGLE ? "sub" : "id";
    }

    // --- 문서의 예시 응답

    @ParameterizedTest
    @EnumSource(OAuthProvider.class)
    void everyProviderHasSampleResponse(OAuthProvider provider) throws IOException {
        assertThat(provider.parse(sample(provider)).provider()).isEqualTo(provider);
    }

    @Test
    void parsesGoogle() throws IOException {
        assertThat(GOOGLE.parse(sample(GOOGLE))).isEqualTo(new OAuthUserInfo(
                GOOGLE, "110169484474386276334", "hong@example.com", true,
                "Hong Gildong", "https://lh3.googleusercontent.com/a/example"));
    }

    @Test
    void parsesDiscord() throws IOException {
        assertThat(DISCORD.parse(sample(DISCORD))).isEqualTo(new OAuthUserInfo(
                DISCORD, "80351110224678912", "nelly@discord.com", true, "Nelly",
                "https://cdn.discordapp.com/avatars/80351110224678912/8342729096ea3675442027381ff50dfe.png"));
    }

    @Test
    void parsesKakao() throws IOException {
        assertThat(KAKAO.parse(sample(KAKAO))).isEqualTo(new OAuthUserInfo(
                KAKAO, "1234567890", "sample@sample.com", true, "홍길동", "http://yyy.kakao.com/img_640x640.jpg"));
    }

    // --- 식별자 경계

    @ParameterizedTest
    @EnumSource(OAuthProvider.class)
    void rejectsResponseWithoutId(OAuthProvider provider) {
        assertThatIllegalArgumentException().isThrownBy(() -> provider.parse(Map.of("email", "a@b.c")));
    }

    @ParameterizedTest
    @EnumSource(OAuthProvider.class)
    void rejectsBlankId(OAuthProvider provider) {
        assertThatIllegalArgumentException().isThrownBy(() -> provider.parse(Map.of(idKey(provider), "  ")));
    }

    @ParameterizedTest
    @EnumSource(OAuthProvider.class)
    void rejectsNullId(OAuthProvider provider) {
        Map<String, Object> attributes = new HashMap<>();
        attributes.put(idKey(provider), null);

        assertThatIllegalArgumentException().isThrownBy(() -> provider.parse(attributes));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "1", "2147483648", "9223372036854775807", "9223372036854775808"})
    void keepsEveryDigitOfNumericKakaoId(String id) {
        assertThat(KAKAO.parse(json("{\"id\": " + id + "}")).providerId()).isEqualTo(id);
    }

    // 문자열로 바꾸면 "{}"나 "true"가 되어 식별자로 통과한다.
    @ParameterizedTest
    @ValueSource(strings = {"{}", "[]", "{\"a\": 1}", "[1, 2]", "true", "false", "1.5", "1e3"})
    void rejectsIdThatIsNeitherTextNorInteger(String id) {
        assertThatIllegalArgumentException().isThrownBy(() -> KAKAO.parse(json("{\"id\": " + id + "}")));
        assertThatIllegalArgumentException().isThrownBy(() -> GOOGLE.parse(json("{\"sub\": " + id + "}")));
        assertThatIllegalArgumentException().isThrownBy(() -> DISCORD.parse(json("{\"id\": " + id + "}")));
    }

    @Test
    void keepsLeadingZerosOfStringId() {
        assertThat(GOOGLE.parse(Map.of("sub", "000123")).providerId()).isEqualTo("000123");
    }

    // --- 선택 항목이 없거나 형식이 다를 때

    @ParameterizedTest
    @EnumSource(OAuthProvider.class)
    void idAloneIsEnough(OAuthProvider provider) {
        assertThat(provider.parse(Map.of(idKey(provider), "7")))
                .isEqualTo(new OAuthUserInfo(provider, "7", null, false, null, null));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "{\"id\": 7, \"kakao_account\": null}",
        "{\"id\": 7, \"kakao_account\": \"unexpected\"}",
        "{\"id\": 7, \"kakao_account\": []}",
        "{\"id\": 7, \"kakao_account\": {\"profile\": null}}",
        "{\"id\": 7, \"kakao_account\": {\"profile\": 3}}"
    })
    void kakaoAccountOfUnexpectedShapeIsTreatedAsMissing(String response) {
        assertThat(KAKAO.parse(json(response))).isEqualTo(new OAuthUserInfo(KAKAO, "7", null, false, null, null));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   "})
    void blankEmailBecomesNull(String email) {
        OAuthUserInfo info = GOOGLE.parse(Map.of("sub", "7", "email", email, "email_verified", true));

        assertThat(info.email()).isNull();
        assertThat(info.emailVerified()).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"a\": 1}", "[\"a@b.c\"]", "true", "1.5"})
    void optionalValueOfUnexpectedTypeIsTreatedAsMissing(String value) {
        Map<String, Object> response = json("{\"sub\": \"7\", \"email\": " + value + ", \"email_verified\": true,"
                + " \"name\": " + value + ", \"picture\": " + value + "}");

        assertThat(GOOGLE.parse(response)).isEqualTo(new OAuthUserInfo(GOOGLE, "7", null, false, null, null));
    }

    // --- 이메일 인증 여부

    @Test
    void emailIsNotVerifiedWithoutEmail() {
        assertThat(GOOGLE.parse(Map.of("sub", "7", "email_verified", true)).emailVerified()).isFalse();
    }

    @Test
    void googleAcceptsBooleanAndStringTrue() {
        assertThat(GOOGLE.parse(Map.of("sub", "7", "email", "a@b.c", "email_verified", true)).emailVerified()).isTrue();
        assertThat(GOOGLE.parse(Map.of("sub", "7", "email", "a@b.c", "email_verified", "true")).emailVerified())
                .isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"false", "\"false\"", "\"TRUE\"", "1", "\"yes\"", "null", "{}"})
    void googleTreatsAnythingElseAsNotVerified(String value) {
        Map<String, Object> response = json("{\"sub\": \"7\", \"email\": \"a@b.c\", \"email_verified\": " + value + "}");

        assertThat(GOOGLE.parse(response).emailVerified()).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "\"is_email_valid\": true, \"is_email_verified\": false",
        "\"is_email_valid\": false, \"is_email_verified\": true",
        "\"is_email_verified\": true",
        "\"is_email_valid\": true",
        "\"is_email_valid\": null, \"is_email_verified\": null"
    })
    void kakaoNeedsBothValidAndVerified(String flags) {
        Map<String, Object> response = json("{\"id\": 7, \"kakao_account\": {\"email\": \"a@b.c\", " + flags + "}}");

        OAuthUserInfo info = KAKAO.parse(response);

        assertThat(info.email()).isEqualTo("a@b.c");
        assertThat(info.emailVerified()).isFalse();
    }

    @Test
    void discordUnverifiedEmailIsNotVerified() {
        assertThat(DISCORD.parse(json("{\"id\": \"7\", \"email\": \"a@b.c\", \"verified\": false}")).emailVerified())
                .isFalse();
    }

    // --- 디스코드 이름과 아바타

    @ParameterizedTest
    @ValueSource(strings = {"null", "\"\"", "\"  \""})
    void discordFallsBackToUsername(String globalName) {
        Map<String, Object> response = json("{\"id\": \"7\", \"username\": \"nelly\", \"global_name\": " + globalName + "}");

        assertThat(DISCORD.parse(response).name()).isEqualTo("nelly");
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "\"\""})
    void discordWithoutAvatarHasNoImage(String avatar) {
        assertThat(DISCORD.parse(json("{\"id\": \"7\", \"avatar\": " + avatar + "}")).imageUrl()).isNull();
    }

    // --- 값은 바꾸지 않는다

    @Test
    void keepsUnicodeAndLongNamesAsIs() {
        String name = "홍길동 🎉 " + "가".repeat(10_000);

        assertThat(GOOGLE.parse(Map.of("sub", "7", "name", name)).name()).isEqualTo(name);
    }

    // --- registrationId 조회

    @Test
    void findsProviderByExactRegistrationId() {
        assertThat(OAuthProvider.of("google")).isEqualTo(GOOGLE);
        assertThat(OAuthProvider.of("discord")).isEqualTo(DISCORD);
        assertThat(OAuthProvider.of("kakao")).isEqualTo(KAKAO);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " ", "KAKAO", "Kakao", " kakao", "kakao ", "kakao2", "naver", "github"})
    void rejectsAnyOtherRegistrationId(String registrationId) {
        assertThat(OAuthProvider.find(registrationId)).isEmpty();
        assertThatIllegalArgumentException().isThrownBy(() -> OAuthProvider.of(registrationId));
    }

    @Test
    void registrationIdDoesNotDependOnDefaultLocale() {
        Locale original = Locale.getDefault();
        Locale.setDefault(Locale.forLanguageTag("tr-TR"));
        try {
            assertThat(DISCORD.registrationId()).isEqualTo("discord");
            assertThat(OAuthProvider.of("discord")).isEqualTo(DISCORD);
        } finally {
            Locale.setDefault(original);
        }
    }
}
