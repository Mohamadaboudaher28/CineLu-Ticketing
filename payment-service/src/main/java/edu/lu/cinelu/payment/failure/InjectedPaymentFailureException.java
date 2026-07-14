package edu.lu.cinelu.payment.failure;

public final class InjectedPaymentFailureException
        extends RuntimeException {

    public InjectedPaymentFailureException(String message) {
        super(message);
    }
}