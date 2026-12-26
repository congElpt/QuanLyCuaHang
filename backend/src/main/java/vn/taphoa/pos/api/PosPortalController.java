package vn.taphoa.pos.api;

import jakarta.validation.Valid;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import vn.taphoa.pos.api.PortalDto.CloseShift;
import vn.taphoa.pos.api.PortalDto.OpenShift;
import vn.taphoa.pos.api.PortalDto.RefundRequest;
import vn.taphoa.pos.service.ProductService;
import vn.taphoa.pos.service.RefundService;
import vn.taphoa.pos.service.SaleService;
import vn.taphoa.pos.service.ShiftLedgerService;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/pos")
public class PosPortalController {
    private final ShiftLedgerService shifts;
    private final SaleService sales;
    private final ProductService products;
    private final RefundService refunds;
    private final JdbcTemplate db;

    public PosPortalController(ShiftLedgerService shifts, SaleService sales, ProductService products, RefundService refunds, JdbcTemplate db) {
        this.shifts = shifts;
        this.sales = sales;
        this.products = products;
        this.refunds = refunds;
        this.db = db;
    }

    @GetMapping("/shift")
    public Map<String, Object> current(Authentication a) {
        return shifts.current(a.getName());
    }

    @PostMapping("/shift/open")
    public Map<String, Object> open(@Valid @RequestBody OpenShift r, Authentication a) {
        return shifts.open(a.getName(), r.openingCash());
    }

    @PostMapping("/shift/close")
    public Map<String, Object> close(@Valid @RequestBody CloseShift r, Authentication a) {
        return shifts.close(a.getName(), r.actualCash());
    }

    @GetMapping("/products")
    public List<Dto.ProductView> products(@RequestParam(required = false) String q) {
        return products.list(q, false);
    }

    @PostMapping("/sales")
    public Dto.SaleView create(@Valid @RequestBody Dto.CreateSale r, Authentication a) {
        return sales.create(r, a.getName());
    }

    @GetMapping("/orders")
    public List<Dto.SaleView> orders(Authentication a) {
        var shift = shifts.current(a.getName());
        if (shift.isEmpty()) return List.of();
        return db.queryForList("select id from sales where shift_id=? and staff_username=? order by created_at desc", shift.get("id"), a.getName()).stream().map(s -> sales.get(((Number) s.get("id")).longValue(), a.getName(), false)).toList();
    }

    private void check(long id, String username) {
        var shift = shifts.current(username);
        if (shift.isEmpty() || db.queryForObject("select count(*) from sales where id=? and shift_id=? and staff_username=?", Integer.class, id, shift.get("id"), username) != 1)
            throw new IllegalArgumentException("Chỉ truy cập đơn trong ca hiện tại của mình.");
    }

    @GetMapping("/orders/{id}")
    public Dto.SaleView order(@PathVariable long id, Authentication a) {
        check(id, a.getName());
        return sales.get(id, a.getName(), false);
    }

    @PostMapping("/orders/{id}/cancel")
    @Transactional
    public Dto.SaleView cancel(@PathVariable long id, Authentication a) {
        shifts.requireOpen(a.getName());
        check(id, a.getName());
        var result = sales.cancel(id, a.getName(), false);
        shifts.audit(a.getName(), "SALE_CANCELLED", "SALE", id, "QR reservation released");
        return result;
    }

    @GetMapping("/refunds")
    public List<Map<String, Object>> refunds(Authentication a) {
        var shift = shifts.current(a.getName());
        if (shift.isEmpty()) return List.of();
        return db.queryForList("select r.*,s.code from refunds r join sales s on s.id=r.sale_id where r.shift_id=? and r.staff_username=? order by r.id desc", shift.get("id"), a.getName());
    }

    @PostMapping("/refunds")
    public Map<String, Object> refund(@Valid @RequestBody RefundRequest r, Authentication a) {
        return refunds.request(a.getName(), r.saleId(), r.amount(), r.reason());
    }
}
