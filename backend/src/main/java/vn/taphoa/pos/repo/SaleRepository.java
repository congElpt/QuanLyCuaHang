package vn.taphoa.pos.repo;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.taphoa.pos.domain.Sale;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

public interface SaleRepository extends JpaRepository<Sale, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Sale s where s.id = :id")
    Optional<Sale> findByIdForUpdate(@Param("id") Long id);

    List<Sale> findTop300ByOrderByCreatedAtDesc();

    List<Sale> findTop300ByStaffUsernameOrderByCreatedAtDesc(String username);

    List<Sale> findAllByCreatedAtBetween(OffsetDateTime from, OffsetDateTime to);

    Optional<Sale> findByPaymentReference(String reference);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Sale s where s.paymentReference = :reference")
    Optional<Sale> findByPaymentReferenceForUpdate(@Param("reference") String reference);
}
