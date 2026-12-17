package tech.eyadsharkawy.ledgerlock.integration.mock;

import io.swagger.v3.oas.annotations.Hidden;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tech.eyadsharkawy.ledgerlock.integration.mock.MockBillerControl.Behavior;

@Hidden
@RestController
@RequestMapping("/mock/control")
@ConditionalOnProperty(prefix = "ledgerlock.mock", name = "enabled", havingValue = "true")
class MockControlController {

  private final MockBillerControl control;

  MockControlController(MockBillerControl control) {
    this.control = control;
  }

  @PostMapping("/{biller}")
  void set(@PathVariable String biller, @RequestBody Behavior behavior) {
    control.set(biller.toUpperCase(), behavior);
  }

  @DeleteMapping
  void reset() {
    control.reset();
  }
}
