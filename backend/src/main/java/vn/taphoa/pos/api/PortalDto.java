package vn.taphoa.pos.api;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;

public final class PortalDto {
    public record PosLogin(@NotBlank @Size(max = 80) String employeeCode,
                           @NotBlank @Pattern(regexp = "[0-9]{6}") String pin) {
    }

    public record AdminLogin(@NotBlank @Email String email, @NotBlank @Size(max = 100) String password) {
    }

    public record OpenShift(@NotNull @DecimalMin("0") @Digits(integer = 12, fraction = 2) BigDecimal openingCash) {
    }

    public record CloseShift(@NotNull @DecimalMin("0") @Digits(integer = 12, fraction = 2) BigDecimal actualCash) {
    }

    public record RefundRequest(@NotNull Long saleId,
                                @NotNull @DecimalMin("0.01") @Digits(integer = 12, fraction = 2) BigDecimal amount,
                                @NotBlank @Size(max = 500) String reason) {
    }

    public record Decision(boolean approve, @Size(max = 500) String reason) {
    }

    public record AlertStatus(@NotBlank @Pattern(regexp = "OPEN|INVESTIGATING|RESOLVED|DISMISSED") String status) {
    }

    public record StaffCreate(@NotBlank @Pattern(regexp = "[A-Za-z0-9._-]{3,80}") String employeeCode,
                              @NotBlank @Size(max = 160) String fullName,
                              @NotBlank @Pattern(regexp = "[0-9]{6}") String pin) {
    }

    public record StaffUpdate(@Pattern(regexp = "[0-9]{6}") String pin, Boolean locked) {
    }
}
