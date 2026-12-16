package tech.eyadsharkawy.ledgerlock.integration.electroco;

import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** HMAC-SHA256 signing and constant-time verification helper for ElectroCo v2. */
public final class HmacSigner {

  private static final String ALGORITHM = "HmacSHA256";

  private HmacSigner() {}

  /** Computes the lowercase hex HMAC-SHA256 signature of {@code data} using {@code key}. */
  public static String sign(String key, String data) {
    if (key == null || key.isBlank()) {
      throw new IllegalStateException("ElectroCo HMAC key must not be blank");
    }
    try {
      Mac mac = Mac.getInstance(ALGORITHM);
      mac.init(new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), ALGORITHM));
      return HexFormat.of().formatHex(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException | InvalidKeyException ex) {
      throw new IllegalStateException("Cannot compute HMAC", ex);
    }
  }

  /** Verifies {@code signature} against the expected HMAC-SHA256 digest in constant time. */
  public static boolean verify(String key, String data, String signature) {
    if (signature == null || key == null || key.isBlank()) {
      return false;
    }
    return MessageDigest.isEqual(
        sign(key, data).getBytes(StandardCharsets.UTF_8),
        signature.getBytes(StandardCharsets.UTF_8));
  }
}
