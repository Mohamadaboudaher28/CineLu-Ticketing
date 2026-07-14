package edu.lu.cinelu.booking.controller;

import edu.lu.cinelu.booking.dto.ReservationRequest;
import edu.lu.cinelu.booking.dto.ReservationResponse;
import edu.lu.cinelu.booking.dto.ReservationStatus;
import edu.lu.cinelu.booking.service.BookingSubmissionService;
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
public class BookingController {

    private final BookingSubmissionService
            bookingSubmissionService;

    public BookingController(
            BookingSubmissionService
                    bookingSubmissionService
    ) {
        this.bookingSubmissionService =
                bookingSubmissionService;
    }

    @PostMapping("/reserve")
    public CompletableFuture<
            ResponseEntity<ReservationResponse>
            > reserve(
            @Valid
            @RequestBody
            ReservationRequest request
    ) {
        return bookingSubmissionService
                .reserve(request)
                .thenApply(
                        this::toHttpResponse
                );
    }

    private ResponseEntity<ReservationResponse>
    toHttpResponse(
            ReservationResponse response
    ) {
        ReservationStatus status =
                response.status();

        return switch (status) {

            case RESERVED ->
                    ResponseEntity
                            .status(HttpStatus.CREATED)
                            .body(response);

            case ALREADY_RESERVED ->
                    ResponseEntity
                            .status(HttpStatus.CONFLICT)
                            .body(response);

            case SERVER_BUSY ->
                    ResponseEntity
                            .status(
                                    HttpStatus
                                            .TOO_MANY_REQUESTS
                            )
                            .body(response);

            case INVALID_REQUEST ->
                    ResponseEntity
                            .status(HttpStatus.BAD_REQUEST)
                            .body(response);

            case INTERNAL_ERROR ->
                    ResponseEntity
                            .status(
                                    HttpStatus
                                            .INTERNAL_SERVER_ERROR
                            )
                            .body(response);
        };
    }
}