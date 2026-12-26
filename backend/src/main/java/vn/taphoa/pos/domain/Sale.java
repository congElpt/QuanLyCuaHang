package vn.taphoa.pos.domain;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

@Entity
@Table(name = "sales")
public class Sale {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, unique = true, length = 50)
    private String code;
    @Column(name = "staff_username", nullable = false, length = 80)
    private String staffUsername;
    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal subtotal;
    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal discount;
    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal total;
    @Enumerated(EnumType.STRING)
    @Column(name = "payment_method", nullable = false, length = 20)
    private PaymentMethod paymentMethod;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SaleStatus status;
    @Column(name = "payment_reference", unique = true, length = 80)
    private String paymentReference;
    @Column(name = "provider_transaction_id", unique = true, length = 100)
    private String providerTransactionId;
    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;
    @Column(name = "paid_at")
    private OffsetDateTime paidAt;
    @Column(name = "shift_id")
    private Long shiftId;

    public Long getShiftId() {
        return shiftId;
    }

    public void setShiftId(Long value) {
        shiftId = value;
    }

    @PrePersist
    void create() {
        createdAt = OffsetDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public String getCode() {
        return code;
    }

    public void setCode(String v) {
        code = v;
    }

    public String getStaffUsername() {
        return staffUsername;
    }

    public void setStaffUsername(String v) {
        staffUsername = v;
    }

    public BigDecimal getSubtotal() {
        return subtotal;
    }

    public void setSubtotal(BigDecimal v) {
        subtotal = v;
    }

    public BigDecimal getDiscount() {
        return discount;
    }

    public void setDiscount(BigDecimal v) {
        discount = v;
    }

    public BigDecimal getTotal() {
        return total;
    }

    public void setTotal(BigDecimal v) {
        total = v;
    }

    public PaymentMethod getPaymentMethod() {
        return paymentMethod;
    }

    public void setPaymentMethod(PaymentMethod v) {
        paymentMethod = v;
    }

    public SaleStatus getStatus() {
        return status;
    }

    public void setStatus(SaleStatus v) {
        status = v;
    }

    public String getPaymentReference() {
        return paymentReference;
    }

    public void setPaymentReference(String v) {
        paymentReference = v;
    }

    public String getProviderTransactionId() {
        return providerTransactionId;
    }

    public void setProviderTransactionId(String v) {
        providerTransactionId = v;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public OffsetDateTime getPaidAt() {
        return paidAt;
    }

    public void setPaidAt(OffsetDateTime v) {
        paidAt = v;
    }
}
