package vn.taphoa.pos.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.taphoa.pos.api.Dto.ProductRequest;
import vn.taphoa.pos.api.Dto.ProductView;
import vn.taphoa.pos.domain.Product;
import vn.taphoa.pos.repo.ProductRepository;

import java.util.List;

@Service
public class ProductService {
    private final ProductRepository products;

    public ProductService(ProductRepository products) {
        this.products = products;
    }

    @Transactional(readOnly = true)
    public List<ProductView> list(String q, boolean includeInactive) {
        List<Product> rows = q == null || q.isBlank() ? (includeInactive ? products.findAll(org.springframework.data.domain.Sort.by("name")) : products.findByActiveTrueOrderByNameAsc()) : products.findByNameContainingIgnoreCaseOrSkuContainingIgnoreCaseOrBarcodeContainingIgnoreCaseOrderByNameAsc(q.trim(), q.trim(), q.trim());
        return rows.stream().filter(p -> includeInactive || p.isActive()).map(this::map).toList();
    }

    @Transactional
    public ProductView create(ProductRequest r) {
        if (products.existsBySkuIgnoreCase(r.sku()) || (r.barcode() != null && !r.barcode().isBlank() && products.existsByBarcode(r.barcode())))
            throw new IllegalArgumentException("Mã hàng hoặc mã vạch đã tồn tại.");
        Product p = new Product();
        apply(p, r);
        return map(products.save(p));
    }

    @Transactional
    public ProductView update(long id, ProductRequest r) {
        Product p = products.findByIdForUpdate(id).orElseThrow(() -> new IllegalArgumentException("Không tìm thấy mặt hàng."));
        if (products.existsBySkuIgnoreCase(r.sku()) && !p.getSku().equalsIgnoreCase(r.sku()))
            throw new IllegalArgumentException("Mã hàng đã thuộc về mặt hàng khác.");
        if (r.barcode() != null && !r.barcode().isBlank() && products.existsByBarcode(r.barcode()) && !r.barcode().equals(p.getBarcode()))
            throw new IllegalArgumentException("Mã vạch đã thuộc về mặt hàng khác.");
        apply(p, r);
        return map(p);
    }

    private void apply(Product p, ProductRequest r) {
        p.setSku(r.sku().trim());
        p.setBarcode(r.barcode() == null || r.barcode().isBlank() ? null : r.barcode().trim());
        p.setName(r.name().trim());
        p.setCategory(r.category().trim());
        p.setUnit(r.unit().trim());
        p.setPrice(r.price());
        p.setStockQuantity(r.stockQuantity());
        p.setLowStockThreshold(r.lowStockThreshold());
        p.setActive(r.active());
    }

    public ProductView map(Product p) {
        return new ProductView(p.getId(), p.getSku(), p.getBarcode(), p.getName(), p.getCategory(), p.getUnit(), p.getPrice(), p.getStockQuantity(), p.getLowStockThreshold(), p.isActive());
    }
}
