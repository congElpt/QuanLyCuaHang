package vn.taphoa.pos.repo;

import org.springframework.data.jpa.repository.JpaRepository;
import vn.taphoa.pos.domain.SaleItem;

import java.util.List;

public interface SaleItemRepository extends JpaRepository<SaleItem, Long> {
    List<SaleItem> findBySaleIdOrderByIdAsc(Long saleId);

    List<SaleItem> findAllBySaleIdIn(List<Long> saleIds);
}
