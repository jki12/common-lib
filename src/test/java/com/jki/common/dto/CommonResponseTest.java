package com.jki.common.dto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

class CommonResponseTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final IllegalStateException FAILURE = new IllegalStateException("remote call failed");

    private static CommonResponse<Integer> read(String json) {
        return JSON.readValue(json, new TypeReference<CommonResponse<Integer>>() { });
    }

    // --- 만들기

    @Test
    void successCarriesDataAndTimestamp() {
        LocalDateTime before = LocalDateTime.now().minusSeconds(1);

        CommonResponse<String> response = CommonResponse.success("data", "done");

        assertThat(response.getStatus()).isEqualTo("success");
        assertThat(response.getData()).isEqualTo("data");
        assertThat(response.getMessage()).isEqualTo("done");
        assertThat(response.getTimestamp()).isBetween(before, LocalDateTime.now().plusSeconds(1));
    }

    @Test
    void successWithoutMessageHasNullMessage() {
        assertThat(CommonResponse.success("data").getMessage()).isNull();
    }

    @Test
    void failCarriesMessageAndNoData() {
        CommonResponse<String> response = CommonResponse.fail("broken");

        assertThat(response.getStatus()).isEqualTo("fail");
        assertThat(response.getData()).isNull();
        assertThat(response.getMessage()).isEqualTo("broken");
    }

    // --- dataOrElseThrow

    @Test
    void successReturnsDataWithoutAskingForAnException() {
        AtomicInteger asked = new AtomicInteger();

        String data = CommonResponse.success("data").dataOrElseThrow(() -> {
            asked.incrementAndGet();
            return FAILURE;
        });

        assertThat(data).isEqualTo("data");
        assertThat(asked).hasValue(0);
    }

    @Test
    void successWithNullDataReturnsNull() {
        assertThat(CommonResponse.<String>success(null).dataOrElseThrow(() -> FAILURE)).isNull();
    }

    @Test
    void failThrowsTheCallersException() {
        assertThatThrownBy(() -> CommonResponse.fail("broken").dataOrElseThrow(() -> FAILURE)).isSameAs(FAILURE);
    }

    // --- 다른 서비스가 보낸 JSON

    @Test
    void jsonHasExactlyTheFourFields() {
        Map<String, Object> json = JSON.readValue(
                JSON.writeValueAsString(CommonResponse.success(1, "done")), new TypeReference<>() { });

        assertThat(json).containsOnlyKeys("status", "data", "message", "timestamp");
        assertThat(json).containsEntry("status", "success").containsEntry("data", 1).containsEntry("message", "done");
    }

    @Test
    void roundTripKeepsEveryField() {
        CommonResponse<Integer> original = CommonResponse.success(1, "done");

        CommonResponse<Integer> restored = read(JSON.writeValueAsString(original));

        assertThat(restored.getStatus()).isEqualTo("success");
        assertThat(restored.getData()).isEqualTo(1);
        assertThat(restored.getMessage()).isEqualTo("done");
        assertThat(restored.getTimestamp()).isEqualTo(original.getTimestamp());
        assertThat(restored.dataOrElseThrow(() -> FAILURE)).isEqualTo(1);
    }

    @Test
    void failFromJsonThrows() {
        assertThatThrownBy(() -> read("{\"status\": \"fail\", \"message\": \"broken\"}").dataOrElseThrow(() -> FAILURE))
                .isSameAs(FAILURE);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "{\"data\": 1}",
        "{\"status\": null, \"data\": 1}",
        "{\"status\": \"\", \"data\": 1}",
        "{\"status\": \"FAIL\", \"data\": 1}",
        "{\"status\": \"SUCCESS\", \"data\": 1}",
        "{\"status\": \"success \", \"data\": 1}",
        "{\"status\": \"error\", \"data\": 1}",
        "{}"
    })
    void anyStatusOtherThanSuccessIsTreatedAsFailure(String json) {
        assertThatThrownBy(() -> read(json).dataOrElseThrow(() -> FAILURE)).isSameAs(FAILURE);
    }

    @Test
    void unknownFieldsInJsonAreIgnored() {
        assertThat(read("{\"status\": \"success\", \"data\": 1, \"traceId\": \"abc\"}").dataOrElseThrow(() -> FAILURE))
                .isEqualTo(1);
    }
}
