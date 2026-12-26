package vn.taphoa.pos.api;

import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.*;
import vn.taphoa.pos.api.Dto.ProductRequest;
import vn.taphoa.pos.api.Dto.ProductView;
import vn.taphoa.pos.service.ProductService;

import java.util.List;

@RestController
@RequestMapping("/api/products")
public class ProductController {
    private final ProductService service;

    public ProductController(ProductService service) {
        this.service = service;
    }

    @GetMapping
    public List<ProductView> list(@RequestParam(required = false) String q, Authentication a) {
        boolean owner = a.getAuthorities().stream().map(GrantedAuthority::getAuthority).anyMatch("ROLE_OWNER"::equals);
        return service.list(q, owner);
    }

    @PostMapping
    public ProductView create(@Valid @RequestBody ProductRequest r) {
        return service.create(r);
    }

    @PutMapping("/{id}")
    public ProductView update(@PathVariable long id, @Valid @RequestBody ProductRequest r) {
        return service.update(id, r);
    }
}
