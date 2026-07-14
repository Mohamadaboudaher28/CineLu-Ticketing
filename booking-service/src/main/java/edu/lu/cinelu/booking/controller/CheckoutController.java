package edu.lu.cinelu.booking.controller;

import edu.lu.cinelu.booking.dto.CheckoutRequest;
import edu.lu.cinelu.booking.dto.CheckoutResponse;
import edu.lu.cinelu.booking.service.CheckoutService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.concurrent.CompletableFuture;

@RestController
@RequestMapping("/api/bookings")
public class CheckoutController {

    private final CheckoutService checkoutService;

    public CheckoutController(
            CheckoutService checkoutService
    ) {
        this.checkoutService =
                checkoutService;
    }

    @PostMapping("/checkout")
    public CompletableFuture<
            ResponseEntity<CheckoutResponse>
            > checkout(
            @Valid
            @RequestBody
            CheckoutRequest request
    ) {
        return checkoutService
                .checkout(request)
                .thenApply(
                        this::toHttpResponse
                );
    }

    private ResponseEntity<CheckoutResponse>
    toHttpResponse(
            CheckoutResponse response
    ) {
        return switch (response.status()) {

            case BOOKING_CONFIRMED ->
                    ResponseEntity.ok(response);

            case PAYMENT_DECLINED ->
                    ResponseEntity
                            .status(
                                    HttpStatus
                                            .PAYMENT_REQUIRED
                            )
                            .body(response);

            case PAYMENT_SERVICE_UNAVAILABLE ->
                    ResponseEntity
                            .status(
                                    HttpStatus
                                            .SERVICE_UNAVAILABLE
                            )
                            .body(response);

            case INVALID_RESERVATION ->
                    ResponseEntity
                            .status(HttpStatus.CONFLICT)
                            .body(response);

            case CONFIRMATION_FAILED ->
                    ResponseEntity
                            .status(
                                    HttpStatus
                                            .INTERNAL_SERVER_ERROR
                            )
                            .body(response);
        };
    }
}