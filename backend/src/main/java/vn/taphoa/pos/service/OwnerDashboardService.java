package vn.taphoa.pos.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.taphoa.pos.api.Dto.Dashboard;
import vn.taphoa.pos.api.Dto.ProductView;
import vn.taphoa.pos.domain.Product;
import vn.taphoa.pos.domain.SaleStatus;
import vn.taphoa.pos.repo.CashMovementRepository;
import vn.taphoa.pos.repo.ProductRepository;
import vn.taphoa.pos.repo.SaleRepository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;

@Service
public class OwnerDashboardService {
    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private final SaleRepository sales;
    private final CashMovementRepository movements;
    private final ProductRepository products;
    private final SaleService saleService;
    private final ProductService productService;

    public OwnerDashboardService(SaleRepository sales, CashMovementRepository movements, ProductRepository products, SaleService saleService, ProductService productService) {
        this.sales = sales;
        this.movements = movements;
        this.products = products;
        this.saleService = saleService;
        this.productService = productService;
    }

    @Transactional(readOnly = true)
    public Dashboard get() {
        LocalDate today = LocalDate.now(ZONE);
        OffsetDateTime from = today.atStartOfDay(ZONE).toOffsetDateTime(), to = today.plusDays(1).atStartOfDay(ZONE).toOffsetDateTime();
        var todaySales = sales.findAllByCreatedAtBetween(from, to).stream().filter(s -> s.getStatus() == SaleStatus.PAID).toList();
        BigDecimal revenue = todaySales.stream().map(s -> s.getTotal()).reduce(BigDecimal.ZERO, BigDecimal::add);
        var todayMoves = movements.findAllByCreatedAtBetween(from, to);
        BigDecimal in = todayMoves.stream().filter(m -> m.getDirection().equals("IN")).map(m -> m.getAmount()).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal out = todayMoves.stream().filter(m -> m.getDirection().equals("OUT")).map(m -> m.getAmount()).reduce(BigDecimal.ZERO, BigDecimal::add);
        List<Product> allProducts = products.findByActiveTrueOrderByNameAsc();
        List<ProductView> low = allProducts.stream().filter(p -> p.getStockQuantity().compareTo(p.getLowStockThreshold()) <= 0).map(productService::map).toList();
        long pending = sales.findTop300ByOrderByCreatedAtDesc().stream().filter(s -> s.getStatus() == SaleStatus.PENDING_PAYMENT).count();
        return new Dashboard(todaySales.size(), revenue, in, out, pending, low.size(), low, sales.findTop300ByOrderByCreatedAtDesc().stream().limit(10).map(s -> saleService.get(s.getId(), s.getStaffUsername(), true)).toList());
    }
}
