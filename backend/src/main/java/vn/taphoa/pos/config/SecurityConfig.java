package vn.taphoa.pos.config;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.List;

@Configuration
public class SecurityConfig {
    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    SecretKey jwtKey(@Value("${security.jwt-secret:}") String configured) {
        byte[] bytes;
        if (configured.isBlank()) {
            bytes = new byte[32];
            new SecureRandom().nextBytes(bytes);
        } else {
            bytes = Base64.getDecoder().decode(configured);
            if (bytes.length < 32)
                throw new IllegalArgumentException("JWT_SECRET must contain at least 32 random bytes encoded as Base64");
        }
        return new SecretKeySpec(bytes, "HmacSHA256");
    }

    @Bean
    JwtEncoder jwtEncoder(SecretKey key) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(key));
    }

    @Bean
    JwtDecoder jwtDecoder(SecretKey key) {
        var decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer("taphoa-pos"));
        return decoder;
    }

    private SecurityFilterChain scoped(HttpSecurity http, String path, String scope, String role, JdbcTemplate db) throws Exception {
        return http.securityMatcher(path).cors(Customizer.withDefaults()).csrf(c -> c.disable()).sessionManagement(c -> c.sessionCreationPolicy(SessionCreationPolicy.STATELESS)).authorizeHttpRequests(a -> a.requestMatchers(path.replace("/**", "/auth/login")).permitAll().anyRequest().access((authentication, context) -> {
            var auth = authentication.get();
            boolean allowed = false;
            if (auth instanceof JwtAuthenticationToken token) {
                var jwt = token.getToken();
                if (scope.equals(jwt.getClaimAsString("scope")) && role.equals(jwt.getClaimAsString("role"))) {
                    allowed = Boolean.TRUE.equals(db.queryForObject("select count(*)=1 from store_users where username=? and enabled=true and is_locked=false and token_version=? and role=?", Boolean.class, jwt.getSubject(), jwt.getClaim("ver"), role));
                }
            }
            return new AuthorizationDecision(allowed);
        })).oauth2ResourceServer(o -> o.jwt(j -> j.jwtAuthenticationConverter(jwt -> new JwtAuthenticationToken(jwt, List.of(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_" + jwt.getClaimAsString("role")), new org.springframework.security.core.authority.SimpleGrantedAuthority("SCOPE_" + jwt.getClaimAsString("scope"))))))).build();
    }

    @Bean
    @Order(1)
    SecurityFilterChain pos(HttpSecurity h, JdbcTemplate db) throws Exception {
        return scoped(h, "/api/v1/pos/**", "POS", "CASHIER", db);
    }

    @Bean
    @Order(2)
    SecurityFilterChain admin(HttpSecurity h, JdbcTemplate db) throws Exception {
        return scoped(h, "/api/v1/admin/**", "ADMIN", "ADMIN", db);
    }

    @Bean
    @Order(3)
    SecurityFilterChain webhook(HttpSecurity h) throws Exception {
        return h.securityMatcher("/api/v1/webhooks/vietqr").csrf(c -> c.disable()).sessionManagement(c -> c.sessionCreationPolicy(SessionCreationPolicy.STATELESS)).authorizeHttpRequests(a -> a.anyRequest().permitAll()).build();
    }

    @Bean
    @Order(4)
    SecurityFilterChain fallback(HttpSecurity h) throws Exception {
        return h.csrf(c -> c.disable()).authorizeHttpRequests(a -> a.anyRequest().denyAll()).build();
    }

    @Bean
    CorsConfigurationSource cors() {
        var c = new CorsConfiguration();
        c.setAllowedOrigins(List.of("http://localhost:5173", "http://127.0.0.1:5173", "http://localhost:5174", "http://127.0.0.1:5174", "http://localhost:5175", "http://127.0.0.1:5175"));
        c.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "OPTIONS"));
        c.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept", "X-Webhook-Secret"));
        var s = new UrlBasedCorsConfigurationSource();
        s.registerCorsConfiguration("/**", c);
        return s;
    }
}
