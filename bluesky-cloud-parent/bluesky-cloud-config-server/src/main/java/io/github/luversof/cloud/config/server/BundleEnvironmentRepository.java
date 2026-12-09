package io.github.luversof.cloud.config.server;

import java.util.ArrayList;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.cloud.config.environment.Environment;
import org.springframework.cloud.config.server.environment.EnvironmentRepository;
import org.springframework.cloud.config.server.environment.JdbcEnvironmentRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.Ordered;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.util.StringUtils;

/**
 * 앱 이름 앞에 그 앱의 Bundle 을 순서대로 끼워 JDBC 저장소에 넘긴다(docs/design/config-admin.md 2절).
 *
 * <p>{@code bluesky-project} 가 Bundle {@code a, b} 를 가지면 {@code a,b,bluesky-project} 로 묻는다. JDBC
 * 저장소는 뒤에 적은 이름을 먼저 두므로 앱 &gt; b &gt; a &gt; application 순이 되고, profile 붙은 값이 모두 profile 없는 값 위에
 * 온다.
 */
public class BundleEnvironmentRepository implements EnvironmentRepository, Ordered {

  static final String SQL =
      "SELECT bundle FROM config_bundle WHERE application = ? ORDER BY position, bundle";

  private final EnvironmentRepository delegate;

  private final JdbcTemplate jdbc;

  private final int order;

  public BundleEnvironmentRepository(JdbcEnvironmentRepository delegate, JdbcTemplate jdbc) {
    this.delegate = delegate;
    this.jdbc = jdbc;
    this.order = delegate.getOrder();
  }

  @Override
  public Environment findOne(String application, String profile, String label) {
    var names = new ArrayList<String>();
    for (var name : StringUtils.commaDelimitedListToStringArray(application)) {
      names.addAll(jdbc.queryForList(SQL, String.class, name.trim()));
      names.add(name.trim());
    }
    var environment =
        delegate.findOne(StringUtils.collectionToCommaDelimitedString(names), profile, label);
    environment.setName(application);
    return environment;
  }

  @Override
  public int getOrder() {
    return order;
  }

  /** JDBC 저장소 빈을 감싼다(그 빈은 덮어쓸 수 있는 조건이 없다). */
  @Configuration(proxyBeanMethods = false)
  @Profile("jdbc")
  static class BundleConfiguration {

    @Bean
    static BeanPostProcessor bundleEnvironmentRepositoryWrapper(ObjectProvider<JdbcTemplate> jdbc) {
      return new BeanPostProcessor() {
        @Override
        public Object postProcessAfterInitialization(Object bean, String beanName) {
          return bean instanceof JdbcEnvironmentRepository repository
              ? new BundleEnvironmentRepository(repository, jdbc.getObject())
              : bean;
        }
      };
    }
  }
}
