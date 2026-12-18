package tech.eyadsharkawy.ledgerlock.fees;

import org.springframework.data.jpa.repository.JpaRepository;

interface FeeRuleRepository extends JpaRepository<FeeRuleEntity, Integer> {}
