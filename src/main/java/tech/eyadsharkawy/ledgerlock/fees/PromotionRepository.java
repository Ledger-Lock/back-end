package tech.eyadsharkawy.ledgerlock.fees;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface PromotionRepository extends JpaRepository<PromotionEntity, UUID> {

  List<PromotionEntity> findAllByOrderByStartsAtAsc();
}
