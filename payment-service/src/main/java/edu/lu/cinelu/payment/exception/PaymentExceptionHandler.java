package edu.lu.cinelu.payment.exception;

import edu.lu.cinelu.payment.dto.PaymentErrorResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.Instant;

@RestControllerAdvice
public class PaymentExceptionHandler {

    @ExceptionHandler(IdempotencyConflictException.class)
    public ResponseEntity<PaymentErrorResponse>
    handleIdempotencyConflict(
            IdempotencyConflictException exception
    ) {
        return ResponseEntity
                .status(HttpStatus.CONFLICT)
                .body(
                        new PaymentErrorResponse(
                                HttpStatus.CONFLICT.value(),
                                "IDEMPOTENCY_CONFLICT",
                                exception.getMessage(),
                                Instant.now()
                        )
                );
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<PaymentErrorResponse>
    handleValidationFailure(
            MethodArgumentNotValidException exception
    ) {
        String message = exception
                .getBindingResult()
                .getFieldErrors()
                .stream()
                .findFirst()
                .map(error ->
                        error.getField()
                                + ": "
                                + error.getDefaultMessage()
                )
                .orElse("Invalid payment request.");

        return ResponseEntity
                .badRequest()
                .body(
                        new PaymentErrorResponse(
                                HttpStatus.BAD_REQUEST.value(),
                                "INVALID_PAYMENT_REQUEST",
                                message,
                                Instant.now()
                        )
                );
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<PaymentErrorResponse>
    handleUnexpectedFailure(Exception exception) {

        return ResponseEntity
                .status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(
                        new PaymentErrorResponse(
                                HttpStatus.INTERNAL_SERVER_ERROR.value(),
                                "PAYMENT_PROCESSING_ERROR",
                                "Unexpected payment processing failure.",
                                Instant.now()
                        )
                );
    }
}