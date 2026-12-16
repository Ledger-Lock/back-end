package tech.eyadsharkawy.ledgerlock.fees;

import java.math.BigDecimal;
import java.util.Set;

interface FeeStrategy {

  Set<ServiceCategory> supportedCategories();

  BigDecimal calculate(BigDecimal billAmount);
}
