package vn.taphoa.pos.api;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.taphoa.pos.api.Dto.Auth;
import vn.taphoa.pos.repo.StoreUserRepository;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final StoreUserRepository users;

    public AuthController(StoreUserRepository users) {
        this.users = users;
    }

    @GetMapping("/me")
    public Auth me(Authentication auth) {
        var u = users.findByUsernameIgnoreCase(auth.getName()).orElseThrow();
        return new Auth(u.getUsername(), u.getFullName(), u.getRole());
    }
}
