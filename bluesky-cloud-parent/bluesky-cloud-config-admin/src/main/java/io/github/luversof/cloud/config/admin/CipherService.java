package io.github.luversof.cloud.config.admin;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.security.crypto.encrypt.TextEncryptor;
import org.springframework.stereotype.Service;

/**
 * {@code {cipher}} 값을 Config Server 와 같은 keystore 로 풀어 보여 준다. 저장 값은 늘 암호문 그대로다 - 푼 값은 화면에서만 읽는다.
 */
@Service
public class CipherService {

  private static final String PREFIX = "{cipher}";

  /** 푼 값 또는 풀지 못한 까닭. */
  public record Decrypted(String key, String value, String error) {}

  private final TextEncryptor textEncryptor;

  /** spring-cloud-context 가 encrypt.* 설정으로 만들어 올려 두는 빈(키가 없으면 늘 실패하는 구현). */
  public CipherService(@Qualifier("textEncryptor") TextEncryptor textEncryptor) {
    this.textEncryptor = textEncryptor;
  }

  /** {cipher} 로 시작하는 값만 키 순으로. */
  public List<Decrypted> decrypt(Map<String, String> values) {
    var result = new ArrayList<Decrypted>();
    values.entrySet().stream()
        .filter(entry -> entry.getValue() != null && entry.getValue().startsWith(PREFIX))
        .sorted(Map.Entry.comparingByKey())
        .forEach(entry -> {
          try {
            result.add(
                new Decrypted(
                    entry.getKey(),
                    textEncryptor.decrypt(entry.getValue().substring(PREFIX.length())),
                    null));
          } catch (RuntimeException exception) {
            result.add(new Decrypted(entry.getKey(), null, String.valueOf(exception.getMessage())));
          }
        });
    return result;
  }
}
