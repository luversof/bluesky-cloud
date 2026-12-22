package io.github.luversof.cloud.config.admin;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.security.crypto.encrypt.TextEncryptor;
import org.springframework.stereotype.Service;

import io.github.luversof.boot.security.crypto.encrypt.DelegatingTextEncryptor;
import io.github.luversof.boot.security.crypto.factory.TextEncryptorFactories;

/**
 * 암호값을 풀어 보여 주고, 새 값을 앱이 직접 푸는 형식으로 만든다. 저장 값은 늘 암호문 그대로다 - 푼 값은 화면에서만 읽는다.
 *
 * <ul>
 *   <li>{@code {cipher}...}: Config Server 가 keystore 로 풀어 평문으로 내려준다(옛 방식).
 *   <li>{@code {text}...} 등 bluesky-boot-crypto 형식: Config Server 는 그대로 내려주고 앱이 푼다. 키는 {@code
 *       BLUESKY_BOOT_CRYPTO_CONFIG} 가 가리키는 설정에 있다(앱과 같아야 한다).
 * </ul>
 */
@Service
public class CipherService {

  private static final String PREFIX = "{cipher}";

  /** 푼 값 또는 풀지 못한 까닭. */
  public record Decrypted(String key, String value, String error) {}

  private final TextEncryptor textEncryptor;

  private final DelegatingTextEncryptor blueskyEncryptor =
      TextEncryptorFactories.getDelegatingTextEncryptor();

  /** spring-cloud-context 가 encrypt.* 설정으로 만들어 올려 두는 빈(키가 없으면 늘 실패하는 구현). */
  public CipherService(@Qualifier("textEncryptor") TextEncryptor textEncryptor) {
    this.textEncryptor = textEncryptor;
  }

  /** 암호값({cipher} 또는 bluesky-boot-crypto 형식)만 키 순으로. */
  public List<Decrypted> decrypt(Map<String, String> values) {
    var result = new ArrayList<Decrypted>();
    values.entrySet().stream()
        .filter(entry -> entry.getValue() != null && isEncrypted(entry.getValue()))
        .sorted(Map.Entry.comparingByKey())
        .forEach(entry -> {
          try {
            result.add(new Decrypted(entry.getKey(), decrypt(entry.getValue()), null));
          } catch (RuntimeException exception) {
            result.add(new Decrypted(entry.getKey(), null, String.valueOf(exception.getMessage())));
          }
        });
    return result;
  }

  /** 앱이 직접 푸는 기본 형식({text}...)으로 암호화한다. */
  public String encrypt(String plain) {
    return blueskyEncryptor.encrypt(plain);
  }

  /** 키 설정을 읽지 못하면 암호값으로 본다. 그 까닭은 풀 때 다시 나서 {@link Decrypted#error} 에 남는다. */
  private boolean isEncrypted(String value) {
    try {
      return value.startsWith(PREFIX) || blueskyEncryptor.isEncrypted(value);
    } catch (RuntimeException _) {
      return true;
    }
  }

  private String decrypt(String value) {
    return value.startsWith(PREFIX)
        ? textEncryptor.decrypt(value.substring(PREFIX.length()))
        : blueskyEncryptor.decrypt(value);
  }
}
