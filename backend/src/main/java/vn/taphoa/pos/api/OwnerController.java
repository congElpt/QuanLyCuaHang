package vn.taphoa.pos.api;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.taphoa.pos.api.Dto.Dashboard;
import vn.taphoa.pos.api.Dto.PaymentConfig;
import vn.taphoa.pos.service.OwnerDashboardService;
import vn.taphoa.pos.service.VietQrService;

@RestController
@RequestMapping("/api/owner")
public class OwnerController {
    private final OwnerDashboardService dashboard;
    private final VietQrService qr;

    public OwnerController(OwnerDashboardService dashboard, VietQrService qr) {
        this.dashboard = dashboard;
        this.qr = qr;
    }

    @GetMapping("/dashboard")
    public Dashboard dashboard() {
        return dashboard.get();
    }

    @GetMapping("/payment-config")
    public PaymentConfig payment() {
        return new PaymentConfig(qr.configured(), qr.configured() ? "Đã cấu hình tài khoản VietQR" : "Chưa cấu hình tài khoản VietQR");
    }
}
