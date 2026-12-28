package com.valhalla.infrastructure.email;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.instanceOf;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.valhalla.domain.user.PasswordResetNotifier;
import com.valhalla.language.Languages;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.mail.MailSender;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mock.env.MockEnvironment;

/** The mails of the recovery, and what happens without SMTP. */
public class PasswordResetNotifierTest {

  private static final String RECIPIENT = "persona@test.com";
  private static final String TOKEN = "un-token";
  private static final Duration VALIDITY = Duration.ofMinutes(30);
  private static final String LOCAL = "http://localhost:8150";

  private final List<LogRecord> log = new ArrayList<>();
  private final Logger logger = Logger.getLogger(LoggingPasswordResetNotifier.class.getName());
  private final Handler recorder = new Handler() {
    @Override
    public void publish(LogRecord record) {
      log.add(record);
    }

    @Override
    public void flush() {}

    @Override
    public void close() {}
  };

  @BeforeEach
  public void startRecording() {
    logger.addHandler(recorder);
  }

  @AfterEach
  public void stopRecording() {
    logger.removeHandler(recorder);
  }

  @Test
  public void shouldLogTheLinkInDevelopment() {
    withoutSmtp(LOCAL, true).sendResetLink(RECIPIENT, TOKEN, VALIDITY);

    assertThat(log, hasSize(1));
    assertThat(
      log.getFirst().getMessage(),
      containsString(LOCAL + "/auth/reset-password?token=" + TOKEN)
    );
    assertThat(log.getFirst().getMessage(), not(containsString(RECIPIENT)));
  }

  @Test
  public void shouldOnlyWarnOutsideDevelopment() {
    withoutSmtp(LOCAL, false).sendResetLink(RECIPIENT, TOKEN, VALIDITY);
    withoutSmtp("https://planit.test", true).sendResetLink(RECIPIENT, TOKEN, VALIDITY);
    // El nombre local tiene que ser el host entero, no el comienzo de otro.
    withoutSmtp("http://localhost.planit.test", true).sendResetLink(RECIPIENT, TOKEN, VALIDITY);

    assertThat(log, hasSize(3));
    for (LogRecord record : log) {
      assertThat(record.getLevel(), is(Level.WARNING));
      assertThat(record.getMessage(), containsString("SMTP_HOST"));
      assertThat(record.getMessage(), not(containsString(TOKEN)));
      assertThat(record.getMessage(), not(containsString(RECIPIENT)));
    }
  }

  @Test
  public void shouldLeaveNoPersonalDataWhenTheNoticeIsNotSent() {
    withoutSmtp(LOCAL, true).sendPasswordChanged(RECIPIENT);

    assertThat(log.getFirst().getMessage(), not(containsString(RECIPIENT)));
  }

  @Test
  public void shouldMailTheLinkOfTheConfiguredAddress() {
    SimpleMailMessage mail = mailSentBy(smtp -> smtp.sendResetLink(RECIPIENT, TOKEN, VALIDITY));

    assertThat(mail.getTo(), is(new String[] { RECIPIENT }));
    assertThat(mail.getFrom(), is("planit@test.com"));
    assertThat(
      mail.getText(),
      containsString("https://planit.test/auth/reset-password?token=" + TOKEN + "\n")
    );
    assertThat(mail.getText(), containsString("Vence en 30 minutos y sirve una sola vez."));
  }

  @Test
  public void shouldTellThatThePasswordChanged() {
    SimpleMailMessage mail = mailSentBy(smtp -> smtp.sendPasswordChanged(RECIPIENT));

    assertThat(mail.getSubject(), is("Tu contraseña de PlanIt cambió"));
    assertThat(mail.getText(), containsString("https://planit.test/auth/forgot-password"));
  }

  @Test
  public void shouldMailInEnglishWhenThatIsTheRequestLanguage() {
    LocaleContextHolder.setLocale(Languages.ENGLISH);
    try {
      SimpleMailMessage reset = mailSentBy(smtp -> smtp.sendResetLink(RECIPIENT, TOKEN, VALIDITY));
      SimpleMailMessage changed = mailSentBy(smtp -> smtp.sendPasswordChanged(RECIPIENT));

      assertThat(reset.getSubject(), is("Choose a new password for PlanIt"));
      assertThat(reset.getText(), containsString("It expires in 30 minutes and works once."));
      assertThat(changed.getSubject(), is("Your PlanIt password changed"));
    } finally {
      LocaleContextHolder.resetLocaleContext();
    }
  }

  @Test
  public void shouldUseSmtpAsSoonAsThereIsAServer() {
    MockEnvironment environment = new MockEnvironment()
      .withProperty("SMTP_HOST", "smtp.test")
      .withProperty("APP_BASE_URL", LOCAL);

    assertThat(
      new EmailConfiguration(environment, true).passwordResetNotifier(),
      instanceOf(SmtpPasswordResetNotifier.class)
    );
  }

  private static PasswordResetNotifier withoutSmtp(String baseUrl, boolean servedFromSources) {
    MockEnvironment environment = new MockEnvironment().withProperty("APP_BASE_URL", baseUrl);
    return new EmailConfiguration(environment, servedFromSources).passwordResetNotifier();
  }

  private static SimpleMailMessage mailSentBy(
    java.util.function.Consumer<PasswordResetNotifier> action
  ) {
    MailSender sender = mock(MailSender.class);
    action.accept(new SmtpPasswordResetNotifier(sender, "planit@test.com", "https://planit.test"));
    ArgumentCaptor<SimpleMailMessage> mail = ArgumentCaptor.forClass(SimpleMailMessage.class);
    verify(sender).send(mail.capture());
    return mail.getValue();
  }
}
