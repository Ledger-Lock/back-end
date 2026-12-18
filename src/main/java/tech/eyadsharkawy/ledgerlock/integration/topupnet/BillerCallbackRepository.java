package tech.eyadsharkawy.ledgerlock.integration.topupnet;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface BillerCallbackRepository extends JpaRepository<BillerCallbackEntity, UUID> {

  boolean existsByDedupeKey(String dedupeKey);

  Optional<BillerCallbackEntity> findByDedupeKey(String dedupeKey);

  List<BillerCallbackEntity> findByReference(String reference);
}
