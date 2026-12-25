package com.valhalla.infrastructure.email;

import com.valhalla.domain.plan.EmailNotifier;
import com.valhalla.domain.user.PasswordResetNotifier;
import java.nio.file.Files;
import java.nio.file.Path;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.task.TaskExecutor;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

@Configuration
public class EmailConfiguration {

  /** La misma señal que prende la recarga en vivo: jetty:run sirviendo el código fuente. */
  private static final Path DEV_TEMPLATES_DIR = Path.of("src/main/webapp/WEB-INF/templates");

  private static final String LOCAL_ORIGIN = "https?://(?:localhost|127\\.0\\.0\\.1)(?::\\d+)?";

  private static final int MAIL_THREADS = 2;
  private static final int MAIL_QUEUE = 100;

  private final Environment environment;
  private final boolean servedFromSources;

  @Autowired
  public EmailConfiguration(Environment environment) {
    this(environment, Files.exists(DEV_TEMPLATES_DIR));
  }

  EmailConfiguration(Environment environment, boolean servedFromSources) {
    this.environment = environment;
    this.servedFromSources = servedFromSources;
  }

  private String env(String name, String fallback) {
    String value = environment.getProperty(name);
    return value == null || value.isBlank() ? fallback : value;
  }

  @Bean
  public EmailNotifier emailNotifier() {
    if (!hasSmtp()) return new LoggingEmailNotifier();
    JavaMailSenderImpl sender = mailSender();
    String origin = origin();
    return (recipient, planId, token) -> {
      SimpleMailMessage message = new SimpleMailMessage();
      message.setFrom(from());
      message.setTo(recipient);
      message.setSubject("Invitación a un plan en PlanIt");
      message.setText(
        "Recibiste una invitación. Iniciá sesión con esta cuenta para aceptarla: " +
        origin +
        "/plans/" +
        planId +
        "/invitations/" +
        token +
        "/accept"
      );
      sender.send(message);
    };
  }

  /**
   * [AUT] Sin SMTP, el link de recuperación se registra solo en desarrollo, y tienen que cumplirse
   * las dos condiciones: la app corre desde el código fuente y APP_BASE_URL apunta a esta máquina.
   * Un despliegue con una dirección real no lo registra, aunque se levante con jetty:run.
   */
  @Bean
  public PasswordResetNotifier passwordResetNotifier() {
    if (hasSmtp()) return new SmtpPasswordResetNotifier(mailSender(), from(), origin());
    return new LoggingPasswordResetNotifier(
      baseUrl(),
      servedFromSources && baseUrl().matches(LOCAL_ORIGIN)
    );
  }

  /** Los correos que no se mandan dentro de una request. La cola tiene techo. */
  @Bean
  public TaskExecutor mailExecutor() {
    ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
    executor.setCorePoolSize(MAIL_THREADS);
    executor.setMaxPoolSize(MAIL_THREADS);
    executor.setQueueCapacity(MAIL_QUEUE);
    executor.setThreadNamePrefix("mail-");
    return executor;
  }

  private boolean hasSmtp() {
    return !env("SMTP_HOST", "").isEmpty();
  }

  private String from() {
    return env("SMTP_FROM", "planit@localhost");
  }

  private String baseUrl() {
    return env("APP_BASE_URL", "http://localhost:8080").replaceAll("/+$", "");
  }

  private String origin() {
    String origin = baseUrl();
    if (!origin.matches("https?://[^\\s]+")) throw new IllegalArgumentException(
      "APP_BASE_URL inválida"
    );
    return origin;
  }

  private JavaMailSenderImpl mailSender() {
    JavaMailSenderImpl sender = new JavaMailSenderImpl();
    sender.setHost(env("SMTP_HOST", ""));
    sender.setPort(Integer.parseInt(env("SMTP_PORT", "587")));
    sender.setUsername(env("SMTP_USERNAME", ""));
    sender.setPassword(env("SMTP_PASSWORD", ""));
    var properties = sender.getJavaMailProperties();
    properties.setProperty("mail.smtp.auth", env("SMTP_AUTH", "true"));
    properties.setProperty("mail.smtp.starttls.enable", env("SMTP_STARTTLS", "true"));
    properties.setProperty("mail.smtp.ssl.enable", env("SMTP_SSL", "false"));
    properties.setProperty("mail.smtp.connectiontimeout", "5000");
    properties.setProperty("mail.smtp.timeout", "5000");
    properties.setProperty("mail.smtp.writetimeout", "5000");
    return sender;
  }
}
