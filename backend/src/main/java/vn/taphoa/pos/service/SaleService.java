package vn.taphoa.pos.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.taphoa.pos.api.Dto.CartLine;
import vn.taphoa.pos.api.Dto.CreateSale;
import vn.taphoa.pos.api.Dto.SaleLine;
import vn.taphoa.pos.api.Dto.SaleView;
import vn.taphoa.pos.domain.*;
import vn.taphoa.pos.repo.ProductRepository;
import vn.taphoa.pos.repo.SaleItemRepository;
import vn.taphoa.pos.repo.SaleRepository;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.util.*;

@Service
public class SaleService {
    private final ShiftLedgerService ledger;
    private final SaleRepository sales;
    private final SaleItemRepository items;
    private final ProductRepository products;
    private final CashMovementService movements;
    private final ProductService productService;
    private final VietQrService vietQr;

    public SaleService(SaleRepository sales, SaleItemRepository items, ProductRepository products, CashMovementService movements, ProductService productService, VietQrService vietQr, ShiftLedgerService ledger) {
        this.ledger = ledger;
        this.sales = sales;
        this.items = items;
        this.products = products;
        this.movements = movements;
        this.productService = productService;
        this.vietQr = vietQr;
    }

    @Transactional
    public SaleView create(CreateSale request, String username) {
        var shift = ledger.requireOpen(username);
        if (request.paymentMethod() == PaymentMethod.VIETQR && !vietQr.configured())
            throw new IllegalArgumentException("Chưa cấu hình tài khoản VietQR. Chủ cửa hàng cần đặt VQR_BANK_ID, VQR_ACCOUNT_NO và VQR_ACCOUNT_NAME trong cấu hình chạy IntelliJ.");
        Map<Long, BigDecimal> quantities = new HashMap<>();
        for (CartLine line : request.items()) {
            if (line.quantity().signum() <= 0) throw new IllegalArgumentException("Số lượng phải lớn hơn 0.");
            quantities.merge(line.productId(), line.quantity(), BigDecimal::add);
        }
        List<Long> ids = quantities.keySet().stream().sorted().toList();
        Map<Long, Product> locked = new HashMap<>();
        for (Long id : ids) {
            Product p = products.findByIdForUpdate(id).orElseThrow(() -> new IllegalArgumentException("Một mặt hàng trong giỏ không còn tồn tại."));
            if (!p.isActive()) throw new IllegalArgumentException("Mặt hàng " + p.getName() + " đã ngừng bán.");
            if (p.getStockQuantity().compareTo(quantities.get(id)) < 0)
                throw new IllegalArgumentException("Tồn kho " + p.getName() + " không đủ.");
            locked.put(id, p);
        }
        List<SaleLine> lines = new ArrayList<>();
        BigDecimal subtotal = BigDecimal.ZERO;
        for (CartLine line : request.items()) {
            Product p = locked.get(line.productId());
            BigDecimal total = p.getPrice().multiply(line.quantity()).setScale(2, RoundingMode.HALF_UP);
            subtotal = subtotal.add(total);
            lines.add(new SaleLine(p.getId(), p.getName(), p.getUnit(), line.quantity(), p.getPrice(), total));
        }
        BigDecimal discount = request.discount() == null ? BigDecimal.ZERO : request.discount();
        if (discount.signum() < 0 || discount.compareTo(subtotal) > 0)
            throw new IllegalArgumentException("Giảm giá phải nằm trong khoảng từ 0 đến tổng tiền hàng.");
        BigDecimal total = subtotal.subtract(discount).setScale(2, RoundingMode.HALF_UP);
        if (total.signum() <= 0) throw new IllegalArgumentException("Tổng thanh toán phải lớn hơn 0.");
        String code = "ORD" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        Sale sale = new Sale();
        sale.setCode(code);
        sale.setShiftId(((Number) shift.get("id")).longValue());
        sale.setStaffUsername(username);
        sale.setSubtotal(subtotal);
        sale.setDiscount(discount);
        sale.setTotal(total);
        sale.setPaymentMethod(request.paymentMethod());
        sale.setStatus(request.paymentMethod() == PaymentMethod.CASH ? SaleStatus.PAID : SaleStatus.PENDING_PAYMENT);
        if (request.paymentMethod() == PaymentMethod.VIETQR)
            sale.setPaymentReference("ORD" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase());
        if (request.paymentMethod() == PaymentMethod.CASH) sale.setPaidAt(OffsetDateTime.now());
        sales.saveAndFlush(sale);
        for (CartLine line : request.items()) {
            Product p = locked.get(line.productId());
            p.setStockQuantity(p.getStockQuantity().subtract(line.quantity()));
            SaleItem item = new SaleItem();
            item.setSaleId(sale.getId());
            item.setProductId(p.getId());
            item.setProductName(p.getName());
            item.setUnit(p.getUnit());
            item.setQuantity(line.quantity());
            item.setUnitPrice(p.getPrice());
            item.setLineTotal(p.getPrice().multiply(line.quantity()).setScale(2, RoundingMode.HALF_UP));
            items.save(item);
        }
        if (sale.getStatus() == SaleStatus.PAID) {
            ledger.income(sale.getId(), username);
            movements.saleIncome(sale.getId(), sale.getCode(), sale.getTotal(), username, "SALE_CASH");
        }
        return map(sale);
    }

    @Transactional(readOnly = true)
    public List<SaleView> list(boolean owner, String username) {
        return (owner ? sales.findTop300ByOrderByCreatedAtDesc() : sales.findTop300ByStaffUsernameOrderByCreatedAtDesc(username)).stream().map(this::map).toList();
    }

    @Transactional(readOnly = true)
    public SaleView get(long id, String username, boolean owner) {
        Sale s = sales.findById(id).orElseThrow(() -> new IllegalArgumentException("Không tìm thấy hóa đơn."));
        if (!owner && !s.getStaffUsername().equals(username))
            throw new IllegalArgumentException("Nhân viên chỉ xem được hóa đơn do mình tạo.");
        return map(s);
    }

    @Transactional
    public SaleView cancel(long id, String username, boolean owner) {
        Sale s = sales.findByIdForUpdate(id).orElseThrow(() -> new IllegalArgumentException("Không tìm thấy hóa đơn."));
        checkOwner(s, username, owner);
        if (s.getStatus() != SaleStatus.PENDING_PAYMENT)
            throw new IllegalArgumentException("Chỉ hóa đơn QR đang chờ thanh toán mới được hủy.");
        for (SaleItem item : items.findBySaleIdOrderByIdAsc(id).stream().sorted(Comparator.comparing(SaleItem::getProductId)).toList()) {
            Product p = products.findByIdForUpdate(item.getProductId()).orElseThrow();
            p.setStockQuantity(p.getStockQuantity().add(item.getQuantity()));
        }
        s.setStatus(SaleStatus.CANCELLED);
        return map(s);
    }

    @Transactional
    public SaleView refund(long id, String username, boolean owner) {
        throw new IllegalArgumentException("Use the refund request and approval workflow.");
    }

    private void checkOwner(Sale s, String username, boolean owner) {
        if (!owner && !s.getStaffUsername().equals(username))
            throw new IllegalArgumentException("Nhân viên chỉ được thao tác với hóa đơn của mình.");
    }

    @Transactional(readOnly = true)
    public Sale findByPaymentReferenceForUpdate(String ref) {
        return sales.findByPaymentReferenceForUpdate(ref).orElseThrow(() -> new IllegalArgumentException("Không tìm thấy mã thanh toán."));
    }

    @Transactional
    public SaleView confirmWebhook(String ref, String providerId, BigDecimal amount) {
        Sale s = findByPaymentReferenceForUpdate(ref);
        if (s.getTotal().compareTo(amount) != 0) throw new IllegalArgumentException("Webhook amount mismatch.");
        if (s.getStatus() == SaleStatus.PAID || s.getStatus() == SaleStatus.REFUNDED) {
            if (providerId.equals(s.getProviderTransactionId())) return map(s);
            throw new IllegalArgumentException("Hóa đơn đã được xác nhận bằng giao dịch khác.");
        }
        if (s.getStatus() != SaleStatus.PENDING_PAYMENT)
            throw new IllegalArgumentException("Hóa đơn không ở trạng thái chờ thanh toán.");
        if (s.getTotal().compareTo(amount) != 0)
            throw new IllegalArgumentException("Số tiền báo về không khớp hóa đơn.");
        s.setProviderTransactionId(providerId);
        s.setStatus(SaleStatus.PAID);
        s.setPaidAt(OffsetDateTime.now());
        sales.flush();
        ledger.income(s.getId(), s.getStaffUsername());
        movements.saleIncome(s.getId(), s.getCode(), s.getTotal(), s.getStaffUsername(), "SALE_VIETQR");
        return map(s);
    }

    public SaleView map(Sale s) {
        List<SaleLine> lines = items.findBySaleIdOrderByIdAsc(s.getId()).stream().map(i -> new SaleLine(i.getProductId(), i.getProductName(), i.getUnit(), i.getQuantity(), i.getUnitPrice(), i.getLineTotal())).toList();
        String qr = s.getPaymentMethod() == PaymentMethod.VIETQR && s.getStatus() == SaleStatus.PENDING_PAYMENT ? vietQr.imageUrl(s.getTotal(), s.getPaymentReference()) : null;
        return new SaleView(s.getId(), s.getCode(), s.getStaffUsername(), s.getSubtotal(), s.getDiscount(), s.getTotal(), s.getPaymentMethod(), s.getStatus(), s.getPaymentReference(), qr, s.getCreatedAt(), s.getPaidAt(), lines);
    }
}
