package tech.eyadsharkawy.ledgerlock.fees;

import tech.eyadsharkawy.ledgerlock.fees.FeeConfigDtos.FeePolicy;

interface FeePolicyProvider {

  FeePolicy currentPolicy();
}
