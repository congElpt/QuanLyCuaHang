package vn.taphoa.pos.api;

import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import vn.taphoa.pos.api.Dto.StaffRequest;
import vn.taphoa.pos.api.Dto.StaffStatus;
import vn.taphoa.pos.api.Dto.StaffView;
import vn.taphoa.pos.service.StaffService;

import java.util.List;

@RestController
@RequestMapping("/api/users")
public class StaffController {
    private final StaffService service;

    public StaffController(StaffService service) {
        this.service = service;
    }

    @GetMapping
    public List<StaffView> list() {
        return service.list();
    }

    @PostMapping
    public StaffView create(@Valid @RequestBody StaffRequest r) {
        return service.create(r);
    }

    @PatchMapping("/{id}/status")
    public StaffView status(@PathVariable long id, @RequestBody StaffStatus r, Authentication a) {
        return service.status(id, r.enabled(), a.getName());
    }
}
