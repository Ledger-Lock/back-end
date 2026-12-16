package tech.eyadsharkawy.ledgerlock.catalog;

/** Communication protocol used to integrate with a biller. */
public enum BillerProtocol {
  REST_JSON,
  SOAP_XML,
  ASYNC_REST,
  BATCH_CSV
}
