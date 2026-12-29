package com.valhalla.domain.exception;

import com.valhalla.language.Texts;

public class VisitDurationOutOfRangeException extends IllegalArgumentException {

  private static final long serialVersionUID = 1L;

  public VisitDurationOutOfRangeException() {
    super(Texts.get("plan.error.duration-out-of-range"));
  }
}
