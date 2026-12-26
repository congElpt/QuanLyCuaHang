package vn.taphoa.pos.api;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
import vn.taphoa.pos.api.Dto.WebhookRequest;
import vn.taphoa.pos.api.Dto.WebhookResponse;
import vn.taphoa.pos.service.PaymentWebhookService;

@RestController
@RequestMapping("/api/v1/webhooks")
public class PaymentWebhookController {
    private final PaymentWebhookService service;

    public PaymentWebhookController(PaymentWebhookService service) {
        this.service = service;
    }

    @PostMapping("/vietqr")
    public WebhookResponse notify(@RequestHeader(value = "X-Webhook-Secret", required = false) String secret, @Valid @RequestBody WebhookRequest r) {
        return service.receive(secret, r);
    }
}
