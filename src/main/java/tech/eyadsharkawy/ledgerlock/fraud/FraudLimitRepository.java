package tech.eyadsharkawy.ledgerlock.fraud;

import org.springframework.data.jpa.repository.JpaRepository;

interface FraudLimitRepository extends JpaRepository<FraudLimitEntity, Integer> {}
