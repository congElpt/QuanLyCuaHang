package vn.taphoa.pos.api;

import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.*;
import vn.taphoa.pos.api.Dto.CreateSale;
import vn.taphoa.pos.api.Dto.SaleView;
import vn.taphoa.pos.service.SaleService;

import java.util.List;

@RestController
@RequestMapping("/api/sales")
public class SaleController {
    private final SaleService service;

    public SaleController(SaleService service) {
        this.service = service;
    }

    @PostMapping
    public SaleView create(@Valid @RequestBody CreateSale r, Authentication a) {
        return service.create(r, a.getName());
    }

    @GetMapping
    public List<SaleView> list(Authentication a) {
        return service.list(owner(a), a.getName());
    }

    @GetMapping("/{id}")
    public SaleView get(@PathVariable long id, Authentication a) {
        return service.get(id, a.getName(), owner(a));
    }

    @PostMapping("/{id}/cancel")
    public SaleView cancel(@PathVariable long id, Authentication a) {
        return service.cancel(id, a.getName(), owner(a));
    }

    @PostMapping("/{id}/refund")
    public SaleView refund(@PathVariable long id, Authentication a) {
        return service.refund(id, a.getName(), owner(a));
    }

    private boolean owner(Authentication a) {
        return a.getAuthorities().stream().map(GrantedAuthority::getAuthority).anyMatch("ROLE_OWNER"::equals);
    }
}
