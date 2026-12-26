package vn.taphoa.pos.repo;

import org.springframework.data.jpa.repository.JpaRepository;
import vn.taphoa.pos.domain.StoreUser;

import java.util.Optional;

public interface StoreUserRepository extends JpaRepository<StoreUser, Long> {
    Optional<StoreUser> findByUsernameIgnoreCase(String username);

    boolean existsByUsernameIgnoreCase(String username);
}
