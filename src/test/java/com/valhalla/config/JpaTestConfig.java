package com.valhalla.config;

import com.valhalla.infrastructure.email.RecordingPasswordResetNotifier;
import java.util.Properties;
import javax.sql.DataSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.SyncTaskExecutor;
import org.springframework.core.task.TaskExecutor;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.core.session.SessionRegistryImpl;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/** Test JPA configuration: in-memory HSQLDB; only the DataSource and dialect differ. */
@Configuration
public class JpaTestConfig extends BaseJpaConfig {

  /**
   * The service implementations live in {@code com.valhalla.infrastructure}, which this context
   * component-scans, and they all need an encoder. Production gets it from {@code SecurityConfig},
   * which a JPA-only test does not load.
   */
  @Bean
  public PasswordEncoder passwordEncoder() {
    return new BCryptPasswordEncoder(4);
  }

  /** Same reason as the encoder: closing the sessions of a user lives in infrastructure. */
  @Bean
  public SessionRegistry sessionRegistry() {
    return new SessionRegistryImpl();
  }

  /** [AUT] The mail goes out before the request ends, so a test can read it right away. */
  @Bean
  public TaskExecutor mailExecutor() {
    return new SyncTaskExecutor();
  }

  @Bean
  public RecordingPasswordResetNotifier passwordResetNotifier() {
    return new RecordingPasswordResetNotifier();
  }

  @Bean
  @Override
  public MutableClock clock() {
    return new MutableClock();
  }

  @Bean
  public DataSource dataSource() {
    DriverManagerDataSource dataSource = new DriverManagerDataSource();
    dataSource.setDriverClassName("org.hsqldb.jdbcDriver");
    dataSource.setUrl("jdbc:hsqldb:mem:db_");
    dataSource.setUsername("sa");
    dataSource.setPassword("");
    return dataSource;
  }

  @Override
  protected Properties jpaProperties() {
    Properties properties = new Properties();
    properties.setProperty("hibernate.hbm2ddl.auto", "create");
    return properties;
  }
}
