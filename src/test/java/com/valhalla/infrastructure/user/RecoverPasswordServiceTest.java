package com.valhalla.infrastructure.user;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.valhalla.domain.user.PasswordReset;
import com.valhalla.domain.user.PasswordResetNotifier;
import com.valhalla.infrastructure.security.UserSessions;
import com.valhalla.language.Languages;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.mail.MailSendException;

/**
 * What the service does outside the request. The rules of the link
 * itself run against a real database in {@code integration/PasswordRecoveryTest}.
 */
public class RecoverPasswordServiceTest {

  private static final String EMAIL = "recuperable@unlam.edu.ar";
  private static final String TOKEN = "un-token";
  private static final String PASSWORD = "la-nueva-clave";

  private final List<Runnable> queue = new ArrayList<>();
  private final List<String> log = new ArrayList<>();
  private final Logger logger = Logger.getLogger(RecoverPasswordService.class.getName());
  private final Handler recorder = new Handler() {
    @Override
    public void publish(LogRecord record) {
      log.add(record.getMessage());
    }

    @Override
    public void flush() {}

    @Override
    public void close() {}
  };

  private PasswordResetTokens tokens;
  private PasswordResetNotifier notifier;
  private UserSessions sessions;
  private RecoverPasswordService service;

  @BeforeEach
  public void init() {
    tokens = mock(PasswordResetTokens.class);
    notifier = mock(PasswordResetNotifier.class);
    sessions = mock(UserSessions.class);
    service = new RecoverPasswordService(tokens, notifier, sessions, queue::add);
    logger.addHandler(recorder);
  }

  @AfterEach
  public void stopRecording() {
    logger.removeHandler(recorder);
  }

  /** Por eso la respuesta tarda lo mismo con cualquier correo: la request no llega a mirarlo. */
  @Test
  public void shouldNotLookTheEmailUpWithinTheRequest() {
    service.requestLink(EMAIL);

    assertThat(queue, hasSize(1));
    verifyNoInteractions(tokens, notifier);

    when(tokens.issue(EMAIL)).thenReturn(Optional.of(TOKEN));
    queue.getFirst().run();
    verify(notifier).sendResetLink(EMAIL, TOKEN, PasswordReset.VALIDITY);
  }

  @Test
  public void shouldLogAFailedMailWithoutTheLinkOrTheRecipient() {
    when(tokens.issue(EMAIL)).thenReturn(Optional.of(TOKEN));
    doThrow(new MailSendException("552 <" + EMAIL + "> rechazado: ...?token=" + TOKEN))
      .when(notifier)
      .sendResetLink(any(), any(), any());

    service.requestLink(EMAIL);
    queue.getFirst().run();

    assertThat(log, hasSize(1));
    assertThat(log.getFirst(), containsString("552"));
    assertThat(log.getFirst(), not(containsString(TOKEN)));
    assertThat(log.getFirst(), not(containsString(EMAIL)));
  }

  @Test
  public void shouldKeepAFailureOfTheBackgroundWorkAwayFromThePerson() {
    when(tokens.issue(EMAIL)).thenThrow(new IllegalStateException("base caída, " + EMAIL));

    service.requestLink(EMAIL);
    queue.getFirst().run();

    assertThat(log, hasSize(1));
    assertThat(log.getFirst(), not(containsString(EMAIL)));
  }

  @Test
  public void shouldAnswerAsUsualWhenTheMailQueueIsFull() {
    service =
      new RecoverPasswordService(
        tokens,
        notifier,
        sessions,
        task -> {
          throw new TaskRejectedException("cola llena");
        }
      );

    service.requestLink(EMAIL);

    assertThat(log, hasSize(1));
  }

  @Test
  public void shouldCloseTheSessionsEvenIfTheNoticeCannotBeSent() {
    when(tokens.redeem(TOKEN, PASSWORD)).thenReturn(Optional.of(EMAIL));
    doThrow(new MailSendException("sin conexión")).when(notifier).sendPasswordChanged(EMAIL);

    boolean changed = service.resetPassword(TOKEN, PASSWORD);
    queue.getFirst().run();

    assertThat(changed, is(true));
    verify(sessions).closeAllOf(EMAIL);
  }

  @Test
  public void shouldChangeNothingWithALinkThatNoLongerWorks() {
    when(tokens.redeem(TOKEN, PASSWORD)).thenReturn(Optional.empty());

    assertThat(service.resetPassword(TOKEN, PASSWORD), is(false));

    verifyNoInteractions(sessions, notifier);
  }

  /** El correo sale en otro hilo: tiene que conservar el idioma que tenía el pedido. */
  @Test
  public void shouldCarryTheRequestLanguageToTheMailQueue() {
    AtomicReference<Locale> seen = new AtomicReference<>();
    when(tokens.issue(EMAIL)).thenReturn(Optional.of(TOKEN));
    org.mockito.Mockito
      .doAnswer(invocation -> {
        seen.set(Languages.current());
        return null;
      })
      .when(notifier)
      .sendResetLink(EMAIL, TOKEN, PasswordReset.VALIDITY);

    LocaleContextHolder.setLocale(Languages.ENGLISH);
    try {
      service.requestLink(EMAIL);
    } finally {
      LocaleContextHolder.resetLocaleContext();
    }

    queue.getFirst().run();

    assertThat(seen.get(), is(Languages.ENGLISH));
    assertThat(LocaleContextHolder.getLocaleContext(), is(org.hamcrest.Matchers.nullValue()));
  }
}
