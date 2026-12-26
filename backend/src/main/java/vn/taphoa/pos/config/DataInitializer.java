package vn.taphoa.pos.config;

import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import vn.taphoa.pos.domain.Product;
import vn.taphoa.pos.domain.Role;
import vn.taphoa.pos.domain.StoreUser;
import vn.taphoa.pos.repo.ProductRepository;
import vn.taphoa.pos.repo.StoreUserRepository;

import java.math.BigDecimal;

@Component
public class DataInitializer implements CommandLineRunner {
    private final StoreUserRepository users;
    private final ProductRepository products;
    private final PasswordEncoder encoder;

    public DataInitializer(StoreUserRepository users, ProductRepository products, PasswordEncoder encoder) {
        this.users = users;
        this.products = products;
        this.encoder = encoder;
    }

    @Override
    public void run(String... args) {
        seedUser("admin@store.local", "Quản trị viên", Role.ADMIN, "Admin@123");
        seedUser("NV001", "Thu ngân 01", Role.CASHIER, "123456");
        seedUser("NV002", "Thu ngân 02", Role.CASHIER, "654321");
        if (products.count() == 0) {
            addProduct("HH001", "8938505974190", "Nước suối 500ml", "Đồ uống", "chai", "7000", "48", "6");
            addProduct("HH002", "8934588012012", "Mì ăn liền", "Thực phẩm khô", "gói", "4500", "75", "12");
            addProduct("HH003", "8934673111228", "Sữa tươi hộp 180ml", "Sữa và đồ uống", "hộp", "8500", "32", "8");
            addProduct("HH004", "8936036023217", "Bánh quy bơ", "Bánh kẹo", "gói", "22000", "16", "4");
            addProduct("HH005", "8935217420502", "Dầu ăn 1 lít", "Gia vị", "chai", "46000", "9", "3");
            addProduct("HH006", "8935024140107", "Trứng gà", "Thực phẩm tươi", "quả", "3500", "60", "12");
        }
        String[][] extra = {
                {"HH007", "Đường trắng 1kg", "Gia vị", "gói", "25000"}, {"HH008", "Muối i-ốt 500g", "Gia vị", "gói", "6000"},
                {"HH009", "Nước mắm 500ml", "Gia vị", "chai", "35000"}, {"HH010", "Gạo thơm 5kg", "Thực phẩm khô", "túi", "95000"},
                {"HH011", "Cà phê hòa tan", "Đồ uống", "hộp", "48000"}, {"HH012", "Trà xanh 455ml", "Đồ uống", "chai", "10000"},
                {"HH013", "Nước ngọt lon", "Đồ uống", "lon", "12000"}, {"HH014", "Khăn giấy", "Gia dụng", "gói", "18000"},
                {"HH015", "Nước rửa chén 750ml", "Gia dụng", "chai", "32000"}, {"HH016", "Bột giặt 800g", "Gia dụng", "gói", "38000"},
                {"HH017", "Bánh gạo", "Bánh kẹo", "gói", "16000"}, {"HH018", "Kẹo bạc hà", "Bánh kẹo", "gói", "12000"}
        };
        for (String[] p : extra)
            if (!products.existsBySkuIgnoreCase(p[0])) addProduct(p[0], null, p[1], p[2], p[3], p[4], "30", "5");
    }

    private void seedUser(String username, String name, Role role, String credential) {
        if (users.existsByUsernameIgnoreCase(username)) return;
        StoreUser u = new StoreUser();
        u.setUsername(username);
        u.setFullName(name);
        u.setRole(role);
        u.setPasswordHash(encoder.encode(credential));
        u.setEnabled(true);
        users.save(u);
    }

    private void addProduct(String sku, String barcode, String name, String category, String unit, String price, String stock, String threshold) {
        Product p = new Product();
        p.setSku(sku);
        p.setBarcode(barcode);
        p.setName(name);
        p.setCategory(category);
        p.setUnit(unit);
        p.setPrice(new BigDecimal(price));
        p.setStockQuantity(new BigDecimal(stock));
        p.setLowStockThreshold(new BigDecimal(threshold));
        p.setActive(true);
        products.save(p);
    }
}
