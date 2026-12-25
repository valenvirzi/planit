package com.valhalla.e2e.views;

import com.microsoft.playwright.Page;

/** Password recovery request form (AC-07) and the answer it turns into (AC-08). */
public class ForgotPasswordPage extends WebPage {

  public ForgotPasswordPage(Page page) {
    super(page, "/auth/forgot-password");
  }

  public void typeEmail(String email) {
    this.typeIntoElement("#email", email);
  }

  public void clickRecover() {
    this.clickElement("#btn-recover");
  }

  public String getSentMessage() {
    return this.getElementText("#recovery-sent").replaceAll("\\s+", " ").trim();
  }
}
