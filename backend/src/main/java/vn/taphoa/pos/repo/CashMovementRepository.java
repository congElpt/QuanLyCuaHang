package vn.taphoa.pos.repo;

import org.springframework.data.jpa.repository.JpaRepository;
import vn.taphoa.pos.domain.CashMovement;

import java.time.OffsetDateTime;
import java.util.List;

public interface CashMovementRepository extends JpaRepository<CashMovement, Long> {
    List<CashMovement> findTop300ByOrderByCreatedAtDesc();

    List<CashMovement> findTop300ByStaffUsernameOrderByCreatedAtDesc(String username);

    List<CashMovement> findAllByCreatedAtBetween(OffsetDateTime from, OffsetDateTime to);

    boolean existsBySaleIdAndMovementType(Long saleId, String movementType);
}
