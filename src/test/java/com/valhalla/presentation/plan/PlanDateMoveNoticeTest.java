package com.valhalla.presentation.plan;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;

import com.valhalla.domain.plan.PlanDateMove;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** [SCH] Lo que se le cuenta a quien cambió la fecha del plan. */
class PlanDateMoveNoticeTest {

  @Test
  void sinParadasFijadasQuedaLaConfirmacionDeSiempre() {
    assertThat(PlanDateMoveNotice.after("Listo.", PlanDateMove.NONE), is("Listo."));
    assertThat(notice(7), is("Listo."));
  }

  @Test
  void enUnSoloDiaDiceCuantasYCual() {
    assertThat(notice(7, "2027-02-13"), is("Listo. La parada con horario fijo pasó al 13/02."));
    assertThat(
      notice(7, "2027-02-13", "2027-02-13"),
      is("Listo. Las 2 paradas con horario fijo pasaron al 13/02.")
    );
  }

  @Test
  void enVariosDiasDiceCuantoSeCorrieronYDondeQuedaron() {
    assertThat(
      notice(-7, "2027-02-07", "2027-02-06", "2027-02-07"),
      is("Listo. Las 3 paradas con horario fijo se corrieron 7 días: ahora van del 06/02 al 07/02.")
    );
    assertThat(
      notice(1, "2027-02-14", "2027-02-15"),
      is("Listo. Las 2 paradas con horario fijo se corrieron 1 día: ahora van del 14/02 al 15/02.")
    );
  }

  @Test
  void diceElAnioSiLasFechasDeAntesYDeAhoraNoCaenTodasEnElMismo() {
    assertThat(
      notice(365, "2028-02-13"),
      is("Listo. La parada con horario fijo pasó al 13/02/2028.")
    );
    assertThat(
      notice(1, "2027-12-31", "2028-01-01"),
      is(
        "Listo. Las 2 paradas con horario fijo se corrieron 1 día: ahora van del 31/12/2027 al" +
        " 01/01/2028."
      )
    );
    // Del 01/01/2027 al 02/01/2027, un día para atrás.
    assertThat(
      notice(-1, "2026-12-31", "2027-01-01"),
      is(
        "Listo. Las 2 paradas con horario fijo se corrieron 1 día: ahora van del 31/12/2026 al" +
        " 01/01/2027."
      )
    );
    // Del 31/12/2026 al 01/01/2027, un día para adelante: ahora caen en un año, antes en dos.
    assertThat(
      notice(1, "2027-01-01", "2027-01-02"),
      is(
        "Listo. Las 2 paradas con horario fijo se corrieron 1 día: ahora van del 01/01/2027 al" +
        " 02/01/2027."
      )
    );
  }

  private static String notice(long days, String... dates) {
    List<LocalDate> stops = Stream.of(dates).map(LocalDate::parse).toList();
    return PlanDateMoveNotice.after("Listo.", new PlanDateMove(days, stops));
  }
}
