package vn.taphoa.pos.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import vn.taphoa.pos.api.Dto.WebhookRequest;
import vn.taphoa.pos.api.Dto.WebhookResponse;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

@Service
public class PaymentWebhookService {
    @Value("${payment.webhook-secret}")
    private String secret;
    private final SaleService sales;

    public PaymentWebhookService(SaleService sales) {
        this.sales = sales;
    }

    public WebhookResponse receive(String suppliedSecret, WebhookRequest request) {
        if (secret.isBlank() || suppliedSecret == null || !MessageDigest.isEqual(secret.getBytes(StandardCharsets.UTF_8), suppliedSecret.getBytes(StandardCharsets.UTF_8)))
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.UNAUTHORIZED, "Webhook secret không hợp lệ.");
        var sale = sales.confirmWebhook(request.paymentReference(), request.providerTransactionId(), request.amount());
        return new WebhookResponse("CONFIRMED", sale.code());
    }
}
