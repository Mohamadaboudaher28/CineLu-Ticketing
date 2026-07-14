package edu.lu.cinelu.payment.controller;

import edu.lu.cinelu.payment.dto.PaymentRequest;
import edu.lu.cinelu.payment.dto.PaymentResponse;
import edu.lu.cinelu.payment.service.PaymentProcessor;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/payments")
public class PaymentController {

    private final PaymentProcessor paymentProcessor;

    public PaymentController(
            PaymentProcessor paymentProcessor
    ) {
        this.paymentProcessor = paymentProcessor;
    }

    @PostMapping("/process")
    public ResponseEntity<PaymentResponse> processPayment(
            @Valid @RequestBody PaymentRequest request
    ) {
        PaymentResponse response =
                paymentProcessor.process(request);

        return ResponseEntity.ok(response);
    }
}