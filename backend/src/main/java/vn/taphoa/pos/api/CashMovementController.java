package vn.taphoa.pos.api;

import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.*;
import vn.taphoa.pos.api.Dto.ExpenseRequest;
import vn.taphoa.pos.api.Dto.MovementView;
import vn.taphoa.pos.service.CashMovementService;

import java.util.List;

@RestController
@RequestMapping("/api/cash-movements")
public class CashMovementController {
    private final CashMovementService service;

    public CashMovementController(CashMovementService service) {
        this.service = service;
    }

    @GetMapping
    public List<MovementView> list(Authentication a) {
        return service.list(isOwner(a), a.getName());
    }

    @PostMapping("/expenses")
    public MovementView expense(@Valid @RequestBody ExpenseRequest r, Authentication a) {
        return service.expense(r, a.getName());
    }

    private boolean isOwner(Authentication a) {
        return a.getAuthorities().stream().map(GrantedAuthority::getAuthority).anyMatch("ROLE_OWNER"::equals);
    }
}
