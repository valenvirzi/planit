package com.valhalla.infrastructure.email;

import com.valhalla.domain.user.PasswordResetNotifier;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/** The mailbox of the tests: keeps what would have been sent, so a test can open the link. */
public class RecordingPasswordResetNotifier implements PasswordResetNotifier {

  public record ResetMail(String recipient, String token, Duration validity) {}

  private final List<ResetMail> links = new ArrayList<>();
  private final List<String> changes = new ArrayList<>();

  @Override
  public void sendResetLink(String recipient, String token, Duration validity) {
    links.add(new ResetMail(recipient, token, validity));
  }

  @Override
  public void sendPasswordChanged(String recipient) {
    changes.add(recipient);
  }

  public List<ResetMail> linksFor(String recipient) {
    return links.stream().filter(mail -> mail.recipient().equals(recipient)).toList();
  }

  public String lastTokenFor(String recipient) {
    return linksFor(recipient).getLast().token();
  }

  public long changesFor(String recipient) {
    return changes.stream().filter(recipient::equals).count();
  }
}
