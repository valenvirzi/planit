package com.valhalla.e2e.views;

import com.microsoft.playwright.Page;

/** Where the mailed link leads: the form for the new password, or the notice that it expired. */
public class ResetPasswordPage extends WebPage {

  public ResetPasswordPage(Page page, String token) {
    super(page, "/auth/reset-password?token=" + token);
  }

  public String getHeading() {
    return this.getElementText("main h1").trim();
  }

  public String getDescription() {
    return this.getElementText("main h1 + p").replaceAll("\\s+", " ").trim();
  }

  public String getFieldError() {
    return this.getElementText("#confirmPassword-error").trim();
  }

  public void choosePassword(String password, String confirmation) {
    this.typeIntoElement("#newPassword", password);
    this.typeIntoElement("#confirmPassword", confirmation);
    this.clickElement("#btn-reset");
  }

  public void clickAskAgain() {
    this.clickElement("#ask-again");
  }
}
