package tech.eyadsharkawy.ledgerlock.integration;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;
import tech.eyadsharkawy.ledgerlock.catalog.BillerNotFoundException;

/** Registry/factory that resolves a {@link BillerAdapter} bean by catalog biller code. */
@Component
public class BillerAdapterFactory {

  private final Map<String, BillerAdapter> adapters = new HashMap<>();

  /** Registers all discovered {@link BillerAdapter} beans and rejects duplicate biller codes. */
  public BillerAdapterFactory(List<BillerAdapter> allAdapters) {
    for (BillerAdapter adapter : allAdapters) {
      String key = adapter.billerCode().toUpperCase();
      if (adapters.put(key, adapter) != null) {
        throw new IllegalStateException("Two adapters registered for biller " + key);
      }
    }
  }

  /** Resolves the adapter registered for {@code billerCode}, ignoring case. */
  public BillerAdapter forBiller(String billerCode) {
    String key = billerCode == null ? "" : billerCode.trim().toUpperCase();
    BillerAdapter adapter = adapters.get(key);
    if (adapter == null) {
      throw new BillerNotFoundException("No integration adapter for biller " + billerCode);
    }
    return adapter;
  }
}
