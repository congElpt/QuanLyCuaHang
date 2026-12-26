package vn.taphoa.pos.service;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.Map;

@Service
public class PortalAuthService {
    private final JdbcTemplate db;
    private final PasswordEncoder passwords;
    private final JwtEncoder encoder;

    public PortalAuthService(JdbcTemplate db, PasswordEncoder passwords, JwtEncoder encoder) {
        this.db = db;
        this.passwords = passwords;
        this.encoder = encoder;
    }

    @Transactional(noRollbackFor = ResponseStatusException.class)
    public Map<String, Object> login(String username, String password, String scope) {
        String role = scope.equals("POS") ? "CASHIER" : "ADMIN";
        var rows = db.queryForList("select * from store_users where lower(username)=lower(?) and role=? for update", username, role);
        if (rows.isEmpty())
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Thông tin đăng nhập không đúng");
        var u = rows.getFirst();
        long id = ((Number) u.get("id")).longValue();
        if (!(Boolean) u.get("enabled") || (Boolean) u.get("is_locked"))
            throw new ResponseStatusException(HttpStatus.LOCKED, "Tài khoản đã khóa. Liên hệ Admin.");
        if (!passwords.matches(password, (String) u.get("password_hash"))) {
            int failures = ((Number) u.get("failed_attempts")).intValue() + 1;
            db.update("update store_users set failed_attempts=?,is_locked=?,token_version=token_version+1 where id=?", failures, failures >= 5, id);
            db.update("insert into audit_logs(actor,action,entity_type,entity_id,detail) values(?,?,?,?,?)", username, failures >= 5 ? "ACCOUNT_LOCKED" : "LOGIN_FAILED", "STAFF", id, "Sai thông tin đăng nhập: " + failures);
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, failures >= 5 ? "Sai 5 lần liên tiếp. Tài khoản đã khóa." : "Thông tin đăng nhập không đúng");
        }
        db.update("update store_users set failed_attempts=0 where id=?", id);
        Instant now = Instant.now();
        var claims = JwtClaimsSet.builder().issuer("taphoa-pos").subject((String) u.get("username")).issuedAt(now).expiresAt(now.plusSeconds(28800)).claim("scope", scope).claim("role", role).claim("ver", u.get("token_version")).build();
        String token = encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
        db.update("insert into audit_logs(actor,action,entity_type,entity_id,detail) values(?,?,?,?,?)", u.get("username"), "LOGIN", "STAFF", id, scope);
        return Map.of("token", token, "username", u.get("username"), "fullName", u.get("full_name"), "role", role, "scope", scope);
    }
}
