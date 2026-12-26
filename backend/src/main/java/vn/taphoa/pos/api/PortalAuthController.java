package vn.taphoa.pos.api;

import jakarta.validation.Valid;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import vn.taphoa.pos.api.PortalDto.AdminLogin;
import vn.taphoa.pos.api.PortalDto.PosLogin;
import vn.taphoa.pos.service.PortalAuthService;

import java.util.Map;

@RestController
public class PortalAuthController {
    private final PortalAuthService auth;
    private final JdbcTemplate db;

    public PortalAuthController(PortalAuthService auth, JdbcTemplate db) {
        this.auth = auth;
        this.db = db;
    }

    @PostMapping("/api/v1/pos/auth/login")
    public Map<String, Object> pos(@Valid @RequestBody PosLogin r) {
        return auth.login(r.employeeCode(), r.pin(), "POS");
    }

    @PostMapping("/api/v1/admin/auth/login")
    public Map<String, Object> admin(@Valid @RequestBody AdminLogin r) {
        return auth.login(r.email(), r.password(), "ADMIN");
    }

    @GetMapping({"/api/v1/pos/auth/me", "/api/v1/admin/auth/me"})
    public Map<String, Object> me(Authentication a) {
        return db.queryForMap("select id,username,full_name,role from store_users where username=?", a.getName());
    }
}
