package com.valhalla.presentation.notification;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;

import jakarta.servlet.http.Cookie;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

/** Hace cuánto fue cada aviso. "Ahora" es el viernes 25/12/2026 a las 15:00 en Buenos Aires. */
public class NotificationTimesTest {

  private static final Instant NOW = Instant.parse("2026-12-25T18:00:00Z");

  private final NotificationTimes times = readingFrom("America/Argentina/Buenos_Aires");

  @Test
  public void U40_menosDeUnMinutoEsRecien() {
    assertThat(this.times.ago(NOW.minusSeconds(59)), is("Recién"));
    // El reloj de la base puede ir apenas adelantado.
    assertThat(this.times.ago(NOW.plusSeconds(5)), is("Recién"));
  }

  @Test
  public void U41_menosDeUnDiaSeCuentaEnMinutosYHoras() {
    assertThat(this.times.ago(NOW.minusSeconds(60)), is("Hace 1 min"));
    assertThat(this.times.ago(NOW.minusSeconds(59 * 60 + 59)), is("Hace 59 min"));
    assertThat(this.times.ago(NOW.minusSeconds(3600)), is("Hace 1 h"));
    // Fue ayer a la tarde, pero no pasó un día: las horas dicen más.
    assertThat(this.times.ago(NOW.minusSeconds(24 * 3600 - 1)), is("Hace 23 h"));
  }

  @Test
  public void U42_desdeUnDiaSeCuentanDiasDelCalendarioDeQuienLee() {
    assertThat(this.times.ago(at("2026-12-24T15:00:00-03:00")), is("Ayer"));
    // En UTC las 00:30 y las 23:30 del 24 caen en días distintos; en Buenos Aires son el mismo.
    assertThat(this.times.ago(at("2026-12-24T00:30:00-03:00")), is("Ayer"));
    assertThat(this.times.ago(at("2026-12-23T23:30:00-03:00")), is("Hace 2 días"));
    assertThat(this.times.ago(at("2026-12-19T00:00:00-03:00")), is("Hace 6 días"));
  }

  @Test
  public void U43_desdeUnaSemanaEsLaFechaYElAnioSoloSiCambia() {
    assertThat(this.times.ago(at("2026-12-18T23:59:00-03:00")), is("18 de diciembre"));
    assertThat(this.times.ago(at("2025-12-31T22:30:00-03:00")), is("31 de diciembre de 2025"));
  }

  @Test
  public void U44_laFechaCompletaLlevaDiaYHoraDeQuienLee() {
    assertThat(
      this.times.full(at("2026-12-24T22:05:00-03:00")),
      is("Jueves 24 de diciembre de 2026, 22:05")
    );
  }

  @Test
  public void U45_elMismoAvisoCaeEnElDiaDeCadaUno() {
    NotificationTimes inTokyo = readingFrom("Asia/Tokyo");

    assertThat(inTokyo.ago(at("2026-12-24T00:30:00-03:00")), is("Hace 2 días"));
    assertThat(
      inTokyo.full(at("2026-12-24T22:05:00-03:00")),
      is("Viernes 25 de diciembre de 2026, 10:05")
    );
  }

  /** Sin una zona que exista, la de la ciudad que se le muestra: Nueva York. */
  @Test
  public void U46_unaZonaInventadaNoRompeLaPagina() {
    assertThat(
      readingFrom("Marte/Olimpo").full(at("2026-12-24T22:05:00-03:00")),
      is("Jueves 24 de diciembre de 2026, 20:05")
    );
  }

  private static NotificationTimes readingFrom(String zone) {
    MockHttpServletRequest request = new MockHttpServletRequest();
    request.setCookies(new Cookie("planit-time-zone", zone));
    return new NotificationTimes(Clock.fixed(NOW, ZoneOffset.UTC), request);
  }

  private static Instant at(String isoWithOffset) {
    return OffsetDateTime.parse(isoWithOffset).toInstant();
  }
}
