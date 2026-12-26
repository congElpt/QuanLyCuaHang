package vn.taphoa.pos.api;

import jakarta.validation.Valid;
import java.util.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import vn.taphoa.pos.service.*;
import vn.taphoa.pos.api.PortalDto.*;

@RestController @RequestMapping("/api/v1/admin")
public class AdminPortalController {
 private final JdbcTemplate db;private final RefundService refunds;private final ShiftLedgerService ledger;private final ProductService products;private final PasswordEncoder passwords;
 public AdminPortalController(JdbcTemplate db,RefundService refunds,ShiftLedgerService ledger,ProductService products,PasswordEncoder passwords){this.db=db;this.refunds=refunds;this.ledger=ledger;this.products=products;this.passwords=passwords;}
 @GetMapping("/dashboard") public Map<String,Object> dashboard(){
  var result=new HashMap<String,Object>();
  String today="created_at >= date_trunc('day',now() at time zone 'Asia/Ho_Chi_Minh') at time zone 'Asia/Ho_Chi_Minh'";
  result.put("revenueToday",db.queryForObject("select coalesce(sum(amount),0) from payment_transactions where tx_type='SALE_IN' and "+today,java.math.BigDecimal.class));
  result.put("refundsToday",db.queryForObject("select -coalesce(sum(amount),0) from payment_transactions where tx_type='REFUND_OUT' and "+today,java.math.BigDecimal.class));
  result.put("openAlerts",db.queryForObject("select count(*) from risk_alerts where status in ('OPEN','INVESTIGATING')",Long.class));
  result.put("redAlerts",db.queryForObject("select count(*) from risk_alerts where severity in ('HIGH','CRITICAL') and status in ('OPEN','INVESTIGATING')",Long.class));
  result.put("flaggedShifts",db.queryForObject("select count(*) from shifts where status='FLAGGED'",Long.class));
  result.put("recentTransactions",db.queryForList("select p.*,s.code from payment_transactions p join sales s on s.id=p.sale_id order by p.id desc limit 10"));return result;
 }
 @GetMapping("/alerts") public List<Map<String,Object>> alerts(@RequestParam(required=false) String severity,@RequestParam(required=false) String rule,@RequestParam(required=false) String status){return db.queryForList("select a.*,s.code from risk_alerts a left join sales s on s.id=a.sale_id where (cast(? as varchar) is null or severity=?) and (cast(? as varchar) is null or rule_code=?) and (cast(? as varchar) is null or a.status=?) order by a.id desc",severity,severity,rule,rule,status,status);}
 @PatchMapping("/alerts/{id}") @Transactional public void alert(@PathVariable long id,@Valid @RequestBody AlertStatus r,Authentication a){if(db.update("update risk_alerts set status=?,resolved_at=case when ? in ('RESOLVED','DISMISSED') then now() else null end,resolved_by=? where id=?",r.status(),r.status(),a.getName(),id)!=1)throw new IllegalArgumentException("Không tìm thấy cảnh báo.");ledger.audit(a.getName(),"ALERT_STATUS","ALERT",id,r.status());}
 @GetMapping("/refund-approvals") public List<Map<String,Object>> refunds(@RequestParam(required=false) String status){return db.queryForList("select r.*,s.code,s.payment_method,sh.status as shift_status from refunds r join sales s on s.id=r.sale_id join shifts sh on sh.id=r.shift_id where (cast(? as varchar) is null or r.status=?) order by r.id desc",status,status);}
 @PostMapping("/refund-approvals/{id}/decision") public Map<String,Object> decide(@PathVariable long id,@Valid @RequestBody Decision r,Authentication a){return refunds.decide(id,r.approve(),r.reason(),a.getName());}
 @GetMapping("/shifts") public List<Map<String,Object>> shifts(){return db.queryForList("select s.*,(select count(*) from sales o where o.shift_id=s.id and o.status='PENDING_PAYMENT') as pending_qr,(select count(*) from refunds r where r.shift_id=s.id and r.status='PENDING_APPROVAL') as pending_refunds,coalesce(s.expected_cash,s.opening_cash+(select coalesce(sum(p.amount),0) from payment_transactions p where p.shift_id=s.id and p.payment_method='CASH')) as system_cash from shifts s order by id desc");}
 @GetMapping("/staff") public List<Map<String,Object>> staff(){return db.queryForList("select id,username,full_name,is_locked,enabled,failed_attempts,created_at from store_users where role='CASHIER' order by username");}
 @PostMapping("/staff") @Transactional public void createStaff(@Valid @RequestBody StaffCreate r,Authentication a){Long id=db.queryForObject("insert into store_users(username,full_name,password_hash,role) values(?,?,?,'CASHIER') returning id",Long.class,r.employeeCode(),r.fullName(),passwords.encode(r.pin()));ledger.audit(a.getName(),"STAFF_CREATED","STAFF",id,r.employeeCode());}
 @PatchMapping("/staff/{id}") @Transactional public void updateStaff(@PathVariable long id,@Valid @RequestBody StaffUpdate r,Authentication a){
  var users=db.queryForList("select id from store_users where id=? and role='CASHIER' for update",id);if(users.isEmpty())throw new IllegalArgumentException("Không tìm thấy thu ngân.");
  if(r.pin()!=null)db.update("update store_users set password_hash=?,token_version=token_version+1,failed_attempts=0 where id=?",passwords.encode(r.pin()),id);
  if(r.locked()!=null)db.update("update store_users set is_locked=?,failed_attempts=0,token_version=token_version+1 where id=?",r.locked(),id);
  ledger.audit(a.getName(),"STAFF_UPDATED","STAFF",id,"PIN reset="+(r.pin()!=null)+"; locked="+r.locked());
 }
 @GetMapping("/products") public List<Dto.ProductView> products(@RequestParam(required=false) String q){return products.list(q,true);}
 @PostMapping("/products") @Transactional public Dto.ProductView product(@Valid @RequestBody Dto.ProductRequest r,Authentication a){var p=products.create(r);ledger.audit(a.getName(),"PRODUCT_CREATED","PRODUCT",p.id(),p.sku());return p;}
 @PutMapping("/products/{id}") @Transactional public Dto.ProductView product(@PathVariable long id,@Valid @RequestBody Dto.ProductRequest r,Authentication a){var p=products.update(id,r);ledger.audit(a.getName(),"PRODUCT_UPDATED","PRODUCT",id,p.sku());return p;}
 @GetMapping("/audit") public List<Map<String,Object>> audit(){return db.queryForList("select * from audit_logs order by id desc limit 1000");}
 @GetMapping("/transactions") public List<Map<String,Object>> transactions(){return db.queryForList("select * from payment_transactions order by id desc limit 1000");}
}
