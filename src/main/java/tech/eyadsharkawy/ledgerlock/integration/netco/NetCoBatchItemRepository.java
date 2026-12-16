package tech.eyadsharkawy.ledgerlock.integration.netco;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface NetCoBatchItemRepository extends JpaRepository<NetCoBatchItemEntity, UUID> {

  Optional<NetCoBatchItemEntity> findByReference(String reference);

  List<NetCoBatchItemEntity> findByStatusOrderByCreatedAtAsc(NetCoItemStatus status);

  List<NetCoBatchItemEntity> findAllByOrderByCreatedAtAsc();
}
