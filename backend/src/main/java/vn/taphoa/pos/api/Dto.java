package vn.taphoa.pos.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import vn.taphoa.pos.domain.PaymentMethod;
import vn.taphoa.pos.domain.Role;
import vn.taphoa.pos.domain.SaleStatus;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

public final class Dto {
    private Dto() {
    }

    public record Auth(String username, String fullName, Role role) {
    }

    public record ProductRequest(@NotBlank @Size(max = 50) String sku, @Size(max = 80) String barcode,
                                 @NotBlank @Size(max = 180) String name,
                                 @NotBlank @Size(max = 100) String category, @NotBlank @Size(max = 30) String unit,
                                 @NotNull @DecimalMin("0.01") BigDecimal price,
                                 @NotNull @DecimalMin("0.00") BigDecimal stockQuantity,
                                 @NotNull @DecimalMin("0.00") BigDecimal lowStockThreshold, boolean active) {
    }

    public record ProductView(Long id, String sku, String barcode, String name, String category, String unit,
                              BigDecimal price, BigDecimal stockQuantity, BigDecimal lowStockThreshold,
                              boolean active) {
    }

    public record CartLine(@NotNull Long productId,
                           @NotNull @DecimalMin("0.001") @Digits(integer = 9, fraction = 3) BigDecimal quantity) {
    }

    public record CreateSale(@NotEmpty List<@Valid CartLine> items, @NotNull PaymentMethod paymentMethod,
                             @DecimalMin("0.00") @Digits(integer = 12, fraction = 2) BigDecimal discount) {
    }

    public record SaleLine(Long productId, String productName, String unit, BigDecimal quantity, BigDecimal unitPrice,
                           BigDecimal lineTotal) {
    }

    public record SaleView(Long id, String code, String staffUsername, BigDecimal subtotal, BigDecimal discount,
                           BigDecimal total, PaymentMethod paymentMethod, SaleStatus status, String paymentReference,
                           String qrImageUrl, OffsetDateTime createdAt, OffsetDateTime paidAt, List<SaleLine> items) {
    }

    public record ExpenseRequest(@NotBlank @Size(max = 100) String category,
                                 @NotNull @DecimalMin("0.01") @Digits(integer = 12, fraction = 2) BigDecimal amount,
                                 @NotBlank @Size(max = 500) String description) {
    }

    public record MovementView(Long id, String reference, String direction, String movementType, BigDecimal amount,
                               String description, String staffUsername, Long saleId, OffsetDateTime createdAt) {
    }

    public record WebhookRequest(@NotBlank String paymentReference, @NotBlank String providerTransactionId,
                                 @NotNull @DecimalMin("0.01") @Digits(integer = 12, fraction = 2) BigDecimal amount) {
    }

    public record WebhookResponse(String status, String saleCode) {
    }

    public record StaffRequest(@NotBlank @Pattern(regexp = "[A-Za-z0-9._-]{3,80}") String username,
                               @NotBlank @Size(min = 8, max = 100) String password,
                               @NotBlank @Size(max = 160) String fullName) {
    }

    public record StaffView(Long id, String username, String fullName, Role role, boolean enabled,
                            OffsetDateTime createdAt) {
    }

    public record Dashboard(long salesToday, BigDecimal revenueToday, BigDecimal cashInToday, BigDecimal cashOutToday,
                            long pendingQr, long lowStockCount, List<ProductView> lowStockProducts,
                            List<SaleView> recentSales) {
    }

    public record PaymentConfig(boolean vietQrConfigured, String payeeName) {
    }

    public record StaffStatus(boolean enabled) {
    }
}
