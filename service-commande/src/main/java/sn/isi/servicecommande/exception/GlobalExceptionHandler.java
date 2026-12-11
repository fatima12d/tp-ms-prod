package sn.isi.servicecommande.exception;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(ServiceIndisponibleException.class)
    public ResponseEntity<String> handle(ServiceIndisponibleException e) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(e.getMessage());
    }
    @ExceptionHandler(io.github.resilience4j.circuitbreaker.CallNotPermittedException.class)
    public ResponseEntity<String> handleCircuitOuvert(Exception e) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body("Service temporairement indisponible, réessayez plus tard");
    }

    @ExceptionHandler(feign.FeignException.NotFound.class)
    public ResponseEntity<String> handleIntrouvable(feign.FeignException e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body("Client ou produit introuvable");
    }

    @ExceptionHandler(feign.FeignException.class)
    public ResponseEntity<String> handleFeign(feign.FeignException e) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body("Un service distant ne répond pas");
    }
}
