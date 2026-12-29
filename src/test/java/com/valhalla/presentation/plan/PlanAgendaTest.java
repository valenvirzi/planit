package com.valhalla.presentation.plan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.valhalla.domain.plan.Plan;
import com.valhalla.domain.planplace.PlanPlace;
import com.valhalla.domain.user.User;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;

/** El orden y los grupos de Mis planes. */
class PlanAgendaTest {

  private static final LocalDate TODAY = LocalDate.of(2026, 12, 25);
  private static final Clock NOON = Clock.fixed(
    TODAY.atTime(12, 0).toInstant(ZoneOffset.UTC),
    ZoneOffset.UTC
  );

  @Test
  void loProximoVaPorFechaYHoraSinImportarDeQuienEs() {
    Plan late = plan("Cena", "2026-12-31", "21:00");
    Plan early = plan("Desayuno", "2026-12-31", "09:00");
    Plan noTime = plan("Paseo", "2026-12-31", null);
    Plan today = plan("Hoy", "2026-12-25", "08:00");

    PlanAgenda agenda = agenda(List.of(late, noTime, today), List.of(early));

    assertEquals(List.of("Hoy", "Desayuno", "Cena", "Paseo"), names(agenda.upcoming()));
    assertTrue(agenda.past().isEmpty());
  }

  @Test
  void loPasadoVaDelMasRecienteAlMasViejo() {
    Plan old = plan("Viejo", "2025-03-01", "10:00");
    Plan recent = plan("Reciente", "2026-12-20", "10:00");
    Plan recentNight = plan("Reciente de noche", "2026-12-20", "22:00");

    PlanAgenda agenda = agenda(List.of(old, recent, recentNight), List.of());

    assertEquals(List.of("Reciente de noche", "Reciente", "Viejo"), names(agenda.past()));
    assertTrue(agenda.upcoming().isEmpty());
  }

  @Test
  void unPlanDeVariosDiasSigueEntreLosProximosHastaSuUltimoDia() {
    Plan ongoing = plan("Finde largo", "2026-12-24", "10:00");
    PlanPlace lastStop = new PlanPlace();
    lastStop.setVisitDate(TODAY);
    ongoing.addPlanPlace(lastStop);

    PlanAgenda agenda = agenda(List.of(ongoing), List.of());

    assertEquals(List.of("Finde largo"), names(agenda.upcoming()));
  }

  @Test
  void unPlanSinFechaTieneSuPropioGrupo() {
    PlanAgenda agenda = agenda(List.of(plan("Algún día", null, null)), List.of());

    assertEquals(List.of("Algún día"), names(agenda.undated()));
    assertTrue(agenda.upcoming().isEmpty());
    assertTrue(agenda.past().isEmpty());
    assertFalse(agenda.isEmpty());
  }

  @Test
  void soloLosPlanesAjenosDicenQuienOrganizaYNuncaConElCorreo() {
    User lucia = new User();
    lucia.setEmail("lucia@test.com");
    lucia.setFirstName("Lucía");
    lucia.setLastName("Peralta");
    Plan own = plan("A propio", "2026-12-31", null);
    own.setAdministrator(lucia);
    Plan shared = plan("B compartido", "2026-12-31", null);
    shared.setAdministrator(lucia);
    User unnamed = new User();
    unnamed.setEmail("anonima@test.com");
    Plan byUnnamed = plan("C sin nombre", "2026-12-31", null);
    byUnnamed.setAdministrator(unnamed);
    Plan ownerless = plan("D sin organizador", "2026-12-31", null);

    List<PlanAgenda.Card> cards = agenda(List.of(own), List.of(shared, byUnnamed, ownerless))
      .upcoming();

    assertEquals(
      List.of(true, false, false, false),
      cards.stream().map(PlanAgenda.Card::owned).toList()
    );
    assertEquals("Organiza Lucía Peralta", cards.get(1).participation());
    assertEquals("Participás en este plan", cards.get(2).participation());
    assertEquals("Participás en este plan", cards.get(3).participation());
  }

  private static PlanAgenda agenda(List<Plan> own, List<Plan> participating) {
    return PlanAgenda.of(own, participating, plan -> plan.isPast(NOON));
  }

  private static List<String> names(List<PlanAgenda.Card> cards) {
    return cards.stream().map(card -> card.plan().getName()).toList();
  }

  private static Plan plan(String name, String date, String time) {
    Plan plan = new Plan();
    plan.setName(name);
    plan.setEventDate(date == null ? null : LocalDate.parse(date));
    plan.setEventTime(time == null ? null : LocalTime.parse(time));
    return plan;
  }
}
