package tech.eyadsharkawy.ledgerlock.fraud;

/** Supplies the active fraud limits and velocity policy for risk evaluation. */
public interface FraudPolicyProvider {

  /** Returns the currently active fraud policy (database override or static configuration). */
  FraudProperties currentPolicy();
}
