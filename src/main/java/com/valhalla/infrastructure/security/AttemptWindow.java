package com.valhalla.infrastructure.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

/**
 * Cuenta intentos por clave en una ventana fija que empieza con el primero. Vive en memoria: la app es
 * un solo proceso, y reiniciarla solo perdona lo contado hasta ahí.
 */
class AttemptWindow {

  /** Con más claves que estas se descartan las vencidas, para que la memoria no crezca sin techo. */
  static final int CLEANUP_SIZE = 10_000;

  private record Window(Instant start, int count) {}

  private final Map<String, Window> windows = new HashMap<>();
  private final int limit;
  private final Duration length;
  private final Clock clock;

  AttemptWindow(int limit, Duration length, Clock clock) {
    this.limit = limit;
    this.length = length;
    this.clock = clock;
  }

  /** Anota un intento y dice si entra en el límite. */
  synchronized boolean allows(String key) {
    Instant now = clock.instant();
    if (windows.size() >= CLEANUP_SIZE) {
      windows.values().removeIf(window -> isOver(window, now));
    }
    Window current = windows.get(key);
    Window next = current == null || isOver(current, now)
      ? new Window(now, 1)
      : new Window(current.start(), current.count() + 1);
    windows.put(key, next);
    return next.count() <= limit;
  }

  synchronized int size() {
    return windows.size();
  }

  private boolean isOver(Window window, Instant now) {
    return !now.isBefore(window.start().plus(length));
  }
}
