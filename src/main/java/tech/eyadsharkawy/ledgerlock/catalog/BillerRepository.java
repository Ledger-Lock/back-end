package tech.eyadsharkawy.ledgerlock.catalog;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface BillerRepository extends JpaRepository<BillerEntity, UUID> {

  Optional<BillerEntity> findByCode(String code);

  boolean existsByCode(String code);

  List<BillerEntity> findByActiveTrueOrderByCode();

  List<BillerEntity> findAllByOrderByCode();
}
