package com.tylers.pulseRelay.exception;

import com.tylers.pulseRelay.dto.ErrorResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.security.NoSuchAlgorithmException;
import java.time.Instant;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ErrorResponse> resourceNotFound(ResourceNotFoundException e) {
        return new ResponseEntity<>(
                new ErrorResponse(e.getMessage(),
                        "Resource was not found",
                        Instant.now()
                ),
                HttpStatus.NOT_FOUND
        );
    }

    @ExceptionHandler({SecurityException.class, NoSuchAlgorithmException.class})
    public ResponseEntity<ErrorResponse> securityException(SecurityException e) {
        return new ResponseEntity<>(
                new ErrorResponse(e.getMessage(),
                        "Security exception",
                        Instant.now()
                ),
                HttpStatus.UNAUTHORIZED);
    }

    @ExceptionHandler(AuthorizationException.class)
    public ResponseEntity<ErrorResponse> authorizationException(AuthorizationException e) {
        return new ResponseEntity<>(
                new ErrorResponse(
                    e.getMessage(),
                    "Authorization breached",
                    Instant.now()
                ),
        HttpStatus.NOT_ACCEPTABLE);
    }

    @ExceptionHandler(AccountDisabledException.class)
    public ResponseEntity<ErrorResponse> accountDisabledException(AccountDisabledException e) {
        return new ResponseEntity<>(
                new ErrorResponse(
                        e.getMessage(),
                        "Account is disabled. Please check your emails",
                        Instant.now()
                ),
                HttpStatus.LOCKED);
    }

    @ExceptionHandler(InvalidEmailException.class)
    public ResponseEntity<ErrorResponse> invalidEmailException(InvalidEmailException e) {
        return new ResponseEntity<>(
                new ErrorResponse(
                        e.getMessage(),
                        "Invalid email domain. Please use a proper domain",
                        Instant.now()
                ),
                HttpStatus.NOT_ACCEPTABLE);
    }

    @ExceptionHandler(MalformedTokenException.class)
    public ResponseEntity<ErrorResponse> malformedTokenException(MalformedTokenException e) {
        return new ResponseEntity<>(
                new ErrorResponse(
                        e.getMessage(),
                        "Token is malformed or has been altered",
                        Instant.now()
                ),
                HttpStatus.BAD_REQUEST);
    }
}
