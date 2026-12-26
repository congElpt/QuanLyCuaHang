package vn.taphoa.pos.domain;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

@Entity
@Table(name = "cash_movements")
public class CashMovement {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, unique = true, length = 80)
    private String reference;
    @Column(nullable = false, length = 10)
    private String direction;
    @Column(name = "movement_type", nullable = false, length = 30)
    private String movementType;
    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal amount;
    @Column(nullable = false, length = 500)
    private String description;
    @Column(name = "staff_username", nullable = false, length = 80)
    private String staffUsername;
    @Column(name = "sale_id")
    private Long saleId;
    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @PrePersist
    void create() {
        createdAt = OffsetDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public String getReference() {
        return reference;
    }

    public void setReference(String v) {
        reference = v;
    }

    public String getDirection() {
        return direction;
    }

    public void setDirection(String v) {
        direction = v;
    }

    public String getMovementType() {
        return movementType;
    }

    public void setMovementType(String v) {
        movementType = v;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public void setAmount(BigDecimal v) {
        amount = v;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String v) {
        description = v;
    }

    public String getStaffUsername() {
        return staffUsername;
    }

    public void setStaffUsername(String v) {
        staffUsername = v;
    }

    public Long getSaleId() {
        return saleId;
    }

    public void setSaleId(Long v) {
        saleId = v;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }
}
