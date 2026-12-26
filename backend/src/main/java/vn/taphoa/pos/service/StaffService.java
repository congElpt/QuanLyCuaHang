package vn.taphoa.pos.service;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.taphoa.pos.api.Dto.StaffRequest;
import vn.taphoa.pos.api.Dto.StaffView;
import vn.taphoa.pos.domain.Role;
import vn.taphoa.pos.domain.StoreUser;
import vn.taphoa.pos.repo.StoreUserRepository;

import java.util.List;

@Service
public class StaffService {
    private final StoreUserRepository users;
    private final PasswordEncoder encoder;

    public StaffService(StoreUserRepository users, PasswordEncoder encoder) {
        this.users = users;
        this.encoder = encoder;
    }

    @Transactional(readOnly = true)
    public List<StaffView> list() {
        return users.findAll().stream().map(this::map).toList();
    }

    @Transactional
    public StaffView create(StaffRequest r) {
        if (users.existsByUsernameIgnoreCase(r.username()))
            throw new IllegalArgumentException("Tên đăng nhập đã được sử dụng.");
        StoreUser u = new StoreUser();
        u.setUsername(r.username().trim());
        u.setFullName(r.fullName().trim());
        u.setPasswordHash(encoder.encode(r.password()));
        u.setRole(Role.STAFF);
        u.setEnabled(true);
        return map(users.save(u));
    }

    @Transactional
    public StaffView status(long id, boolean enabled, String current) {
        StoreUser u = users.findById(id).orElseThrow(() -> new IllegalArgumentException("Không tìm thấy tài khoản."));
        if (u.getRole() == Role.OWNER)
            throw new IllegalArgumentException("Tài khoản chủ cửa hàng không thể khóa tại đây.");
        if (u.getUsername().equalsIgnoreCase(current) && !enabled)
            throw new IllegalArgumentException("Không thể tự khóa tài khoản đang dùng.");
        u.setEnabled(enabled);
        return map(u);
    }

    private StaffView map(StoreUser u) {
        return new StaffView(u.getId(), u.getUsername(), u.getFullName(), u.getRole(), u.isEnabled(), u.getCreatedAt());
    }
}
