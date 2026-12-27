package com.valhalla.infrastructure.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Cuenta intentos por clave en una ventana fija que empieza con el primero. Vive en memoria: la app es
 * un solo proceso, y reiniciarla solo perdona lo contado hasta ahí.
 */
class AttemptWindow {

  /** Techo de memoria: con más claves que estas se olvida la que empezó antes. */
  static final int MAX_KEYS = 10_000;

  private record Window(Instant start, int count) {}

  /** En el orden en que empezó cada ventana: las vencidas están siempre al principio. */
  private final Map<String, Window> windows = new LinkedHashMap<>();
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
    forgetTheOver(now);
    Window current = windows.get(key);
    Window next = current == null
      ? new Window(now, 1)
      : new Window(current.start(), current.count() + 1);
    windows.put(key, next);
    if (windows.size() > MAX_KEYS) {
      windows.remove(windows.keySet().iterator().next());
    }
    return next.count() <= limit;
  }

  synchronized int size() {
    return windows.size();
  }

  private void forgetTheOver(Instant now) {
    Iterator<Window> oldestFirst = windows.values().iterator();
    while (oldestFirst.hasNext() && !now.isBefore(oldestFirst.next().start().plus(length))) {
      oldestFirst.remove();
    }
  }
}
