package vn.taphoa.pos.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.taphoa.pos.api.Dto.ExpenseRequest;
import vn.taphoa.pos.api.Dto.MovementView;
import vn.taphoa.pos.domain.CashMovement;
import vn.taphoa.pos.repo.CashMovementRepository;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@Service
public class CashMovementService {
    private final CashMovementRepository movements;

    public CashMovementService(CashMovementRepository movements) {
        this.movements = movements;
    }

    @Transactional
    public MovementView expense(ExpenseRequest r, String username) {
        CashMovement m = new CashMovement();
        m.setReference("OUT-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        m.setDirection("OUT");
        m.setMovementType(r.category().trim().toUpperCase());
        m.setAmount(r.amount());
        m.setDescription(r.description().trim());
        m.setStaffUsername(username);
        return map(movements.save(m));
    }

    @Transactional(readOnly = true)
    public List<MovementView> list(boolean owner, String username) {
        return (owner ? movements.findTop300ByOrderByCreatedAtDesc() : movements.findTop300ByStaffUsernameOrderByCreatedAtDesc(username)).stream().map(this::map).toList();
    }

    public void saleIncome(Long saleId, String reference, BigDecimal amount, String username, String type) {
        if (movements.existsBySaleIdAndMovementType(saleId, type)) return;
        CashMovement m = new CashMovement();
        m.setReference("IN-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        m.setDirection("IN");
        m.setMovementType(type);
        m.setAmount(amount);
        m.setDescription("Thanh toán hóa đơn " + reference);
        m.setStaffUsername(username);
        m.setSaleId(saleId);
        movements.save(m);
    }

    public void refund(Long saleId, String reference, BigDecimal amount, String username) {
        CashMovement m = new CashMovement();
        m.setReference("REF-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        m.setDirection("OUT");
        m.setMovementType("REFUND");
        m.setAmount(amount);
        m.setDescription("Hoàn tiền hóa đơn " + reference);
        m.setStaffUsername(username);
        m.setSaleId(saleId);
        movements.save(m);
    }

    public MovementView map(CashMovement m) {
        return new MovementView(m.getId(), m.getReference(), m.getDirection(), m.getMovementType(), m.getAmount(), m.getDescription(), m.getStaffUsername(), m.getSaleId(), m.getCreatedAt());
    }
}
