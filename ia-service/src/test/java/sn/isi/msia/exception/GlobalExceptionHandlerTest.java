package sn.isi.msia.exception;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class GlobalExceptionHandlerTest {

    @Test
    void returnsSimpleResponseForFeignFailure() {
        var response = new GlobalExceptionHandler().handleFeignFailure();

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, response.getStatusCode());
        assertEquals(Map.of("message", "Service métier temporairement indisponible."),
                response.getBody());
    }
}
