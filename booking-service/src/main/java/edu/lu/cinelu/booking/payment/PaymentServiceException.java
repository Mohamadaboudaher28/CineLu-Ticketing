package edu.lu.cinelu.booking.payment;

public class PaymentServiceException extends RuntimeException {

    private final int statusCode;
    private final String responseBody;

    public PaymentServiceException(
            String message,
            int statusCode,
            String responseBody
    ) {
        super(message);

        this.statusCode = statusCode;
        this.responseBody = responseBody;
    }

    public PaymentServiceException(
            String message,
            Throwable cause
    ) {
        super(message, cause);

        this.statusCode = -1;
        this.responseBody = null;
    }

    public int getStatusCode() {
        return statusCode;
    }

    public String getResponseBody() {
        return responseBody;
    }
}