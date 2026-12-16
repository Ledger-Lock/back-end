package tech.eyadsharkawy.ledgerlock.integration.mock;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Controls simulated latency, refusals, and duplicate callbacks on built-in mock billers. */
@Component
@ConditionalOnProperty(prefix = "ledgerlock.mock", name = "enabled", havingValue = "true")
public class MockBillerControl {

  /** Simulated behavior configuration for one mock biller. */
  public record Behavior(
      long delayMs, boolean refuse, String errorCode, boolean duplicateCallback) {
    public static final Behavior NORMAL = new Behavior(0, false, null, false);
  }

  private final Map<String, Behavior> behaviors = new ConcurrentHashMap<>();

  /** Returns the active behavior for {@code billerCode}, defaulting to {@link Behavior#NORMAL}. */
  public Behavior get(String billerCode) {
    return behaviors.getOrDefault(billerCode, Behavior.NORMAL);
  }

  /** Overrides the simulated behavior for {@code billerCode}. */
  public void set(String billerCode, Behavior behavior) {
    behaviors.put(billerCode, behavior);
  }

  /** Clears all configured mock biller overrides. */
  public void reset() {
    behaviors.clear();
  }

  /** Applies the configured delay for {@code billerCode} and returns its active behavior. */
  public Behavior apply(String billerCode) {
    Behavior behavior = get(billerCode);
    if (behavior.delayMs() > 0) {
      try {
        Thread.sleep(behavior.delayMs());
      } catch (InterruptedException ex) {
        Thread.currentThread().interrupt();
      }
    }
    return behavior;
  }
}
