package com.valhalla.presentation.plan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.valhalla.domain.place.City;
import com.valhalla.domain.plan.Plan;
import com.valhalla.domain.plan.PlanService;
import com.valhalla.domain.planplace.PlanPlace;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.core.Authentication;
import org.springframework.web.servlet.ModelAndView;

class CalendarControllerTest {

  private static final String EMAIL = "calendar@test.com";
  // En UTC ya es 1 de enero; en Buenos Aires son las 23:30 del 31.
  private static final Clock CLOCK = Clock.fixed(
    Instant.parse("2027-01-01T02:30:00Z"),
    ZoneOffset.UTC
  );
  private static final LocalDate TODAY = LocalDate.of(2026, 12, 31);
  private static final String THIS_MONTH = "2026-12";

  private PlanService service;
  private Authentication authentication;
  private CalendarController controller;

  @BeforeEach
  void setUp() {
    service = mock(PlanService.class);
    authentication = mock(Authentication.class);
    when(authentication.getName()).thenReturn(EMAIL);
    controller = new CalendarController(service, CLOCK);
  }

  @Test
  void defaultsToTodayAndQueriesOnlyTheAuthenticatedUser() {
    ModelAndView view = controller.calendar(authentication, null, null, City.BUENOS_AIRES);
    assertEquals("pages/plans/calendar", view.getViewName());
    assertEquals(TODAY, view.getModel().get("selectedDate"));
    assertEquals(THIS_MONTH, view.getModel().get("selectedMonth"));
    assertEquals(false, view.getModel().get("hasPlans"));
    assertEquals(List.of(), view.getModel().get("undatedPlans"));
    verify(service).getPlansByUserEmail(EMAIL);
    verify(service).getParticipantPlans(EMAIL);
    assertEquals(
      List.of(TODAY),
      days(view)
        .stream()
        .filter(CalendarController.CalendarDay::today)
        .map(CalendarController.CalendarDay::date)
        .toList()
    );
  }

  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(
    strings = { "invalid", "2026-13", "2026-00", "2026-10-01", "1899-12", "+10000-01", "9999-01" }
  )
  void invalidMonthsFallBackToCurrentMonth(String month) {
    ModelAndView view = controller.calendar(authentication, month, null, City.BUENOS_AIRES);
    assertEquals(THIS_MONTH, view.getModel().get("selectedMonth"));
    assertEquals(TODAY, view.getModel().get("selectedDate"));
  }

  @ParameterizedTest
  @CsvSource(
    {
      "2024-02,35,2024-01-29,2024-03-03,29",
      "2021-02,28,2021-02-01,2021-02-28,28",
      "2026-08,42,2026-07-27,2026-09-06,31",
    }
  )
  void rendersCompleteMondayToSundayWeeks(
    String month,
    int cells,
    LocalDate start,
    LocalDate end,
    int monthDays
  ) {
    ModelAndView view = controller.calendar(authentication, month, null, City.BUENOS_AIRES);
    List<CalendarController.CalendarDay> days = days(view);
    assertEquals(cells, days.size());
    assertEquals(start, days.getFirst().date());
    assertEquals(end, days.getLast().date());
    assertEquals(DayOfWeek.MONDAY, days.getFirst().date().getDayOfWeek());
    assertEquals(DayOfWeek.SUNDAY, days.getLast().date().getDayOfWeek());
    assertEquals(
      monthDays,
      days.stream().filter(CalendarController.CalendarDay::currentMonth).count()
    );
    for (int index = 1; index < days.size(); index++) {
      assertEquals(days.get(index - 1).date().plusDays(1), days.get(index).date());
    }
  }

  @ParameterizedTest
  @CsvSource(
    {
      "2026-01,2025-12,2026-02",
      "2026-12,2026-11,2027-01",
      "1900-01,1899-12,1900-02",
      "9998-12,9998-11,9999-01",
    }
  )
  void navigationHandlesYearChangesAndSupportedBoundaries(
    String month,
    String previous,
    String next
  ) {
    ModelAndView view = controller.calendar(authentication, month, null, City.BUENOS_AIRES);
    assertEquals(previous, view.getModel().get("previousMonth"));
    assertEquals(next, view.getModel().get("nextMonth"));
  }

  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(strings = { "invalid", "2024-02-30", "2024-03-01", "2024-01-31" })
  void invalidOrOutsideDatesFallBackToFirstDay(String date) {
    ModelAndView view = controller.calendar(authentication, "2024-02", date, City.BUENOS_AIRES);
    assertEquals(LocalDate.of(2024, 2, 1), view.getModel().get("selectedDate"));
  }

  @Test
  void invalidCurrentMonthDateFallsBackToToday() {
    ModelAndView view = controller.calendar(
      authentication,
      THIS_MONTH,
      "invalid",
      City.BUENOS_AIRES
    );
    assertEquals(TODAY, view.getModel().get("selectedDate"));
  }

  @Test
  void acceptsLeapDayAndFormatsSpanishLabels() {
    ModelAndView view = controller.calendar(
      authentication,
      "2024-02",
      "2024-02-29",
      City.BUENOS_AIRES
    );
    assertEquals(LocalDate.of(2024, 2, 29), view.getModel().get("selectedDate"));
    assertEquals("febrero 2024", view.getModel().get("monthLabel"));
  }

  @Test
  void combinesOwnedAndParticipatingPlansWithoutDuplicatingAndSeparatesUndatedPlans() {
    Plan owned = plan("Zoológico", "2024-02-29");
    Plan shared = plan("Museo", "2024-02-29");
    Plan undated = plan("Sin fecha", null);
    Plan otherDay = plan("Otro día", "2024-02-15");
    Plan outside = plan("Otro mes", "2024-04-01");
    when(service.getPlansByUserEmail(EMAIL)).thenReturn(List.of(owned, undated, otherDay, outside));
    when(service.getParticipantPlans(EMAIL)).thenReturn(List.of(shared, owned));
    ModelAndView view = controller.calendar(
      authentication,
      "2024-02",
      "2024-02-29",
      City.BUENOS_AIRES
    );
    assertEquals(true, view.getModel().get("hasPlans"));
    assertEquals(List.of(shared, owned), plansOf(selected(view)));
    assertEquals(List.of(undated), view.getModel().get("undatedPlans"));
    assertEquals(List.of(shared, owned), plansOn(view, "2024-02-29"));
    assertEquals(List.of(otherDay), plansOn(view, "2024-02-15"));
    assertEquals(
      3,
      days(view).stream().mapToInt(day -> day.entries().size()).sum(),
      "ni el plan sin fecha ni el de otro mes entran en la grilla"
    );
  }

  @Test
  void marksEveryDayWithStopsEvenWhenThePlanStartedTheMonthBefore() {
    Plan weekend = plan("Finde en Palermo", "2026-12-31");
    weekend.setEventTime(LocalTime.of(10, 0));
    weekend.addPlanPlace(stop("2026-12-31", "10:00"));
    weekend.addPlanPlace(stop("2027-01-01", "15:00"));
    weekend.addPlanPlace(stop("2027-01-08", "11:00"));
    when(service.getPlansByUserEmail(EMAIL)).thenReturn(List.of(weekend));

    ModelAndView view = controller.calendar(
      authentication,
      "2027-01",
      "2027-01-01",
      City.BUENOS_AIRES
    );

    assertEquals(
      List.of("2026-12-31", "2027-01-01", "2027-01-08"),
      days(view)
        .stream()
        .filter(day -> !day.entries().isEmpty())
        .map(day -> day.date().toString())
        .toList()
    );
    PlanCalendarEntry secondDay = selected(view).getFirst();
    assertEquals(LocalTime.of(15, 0), secondDay.time());
    assertEquals("Día 2 de 3", secondDay.dayLabel());
  }

  @Test
  void ordersTheDayByTimeAndLeavesPlansWithoutTimeLast() {
    Plan noTime = plan("Almuerzo", "2024-02-29");
    Plan night = plan("Bar", "2024-02-29");
    night.setEventTime(LocalTime.of(21, 0));
    Plan morning = plan("Zoológico", "2024-02-29");
    morning.setEventTime(LocalTime.of(9, 0));
    when(service.getPlansByUserEmail(EMAIL)).thenReturn(List.of(noTime, night, morning));

    ModelAndView view = controller.calendar(
      authentication,
      "2024-02",
      "2024-02-29",
      City.BUENOS_AIRES
    );

    assertEquals(List.of(morning, night, noTime), plansOf(selected(view)));
  }

  @Test
  void cellNamesTwoPlansAndSummarisesTheRestWithoutHidingThemFromTheLabel() {
    Plan first = plan("Museo", "2024-02-29");
    first.setEventTime(LocalTime.of(9, 5));
    Plan second = plan("Parque", "2024-02-29");
    Plan third = plan("Teatro", "2024-02-29");

    CalendarController.CalendarDay empty = day();
    assertEquals("sin planes", empty.summary());
    assertEquals(0, empty.hidden());

    CalendarController.CalendarDay one = day(first);
    assertEquals("1 plan: 09:05 Museo", one.summary());
    assertEquals(1, one.shown().size());

    CalendarController.CalendarDay two = day(first, second);
    assertEquals("2 planes: 09:05 Museo, Parque", two.summary());
    assertEquals(2, two.shown().size());
    assertEquals(0, two.hidden());

    CalendarController.CalendarDay three = day(first, second, third);
    assertEquals("3 planes: 09:05 Museo, Parque, Teatro", three.summary());
    assertEquals(1, three.shown().size());
    assertEquals(2, three.hidden());
  }

  private static CalendarController.CalendarDay day(Plan... plans) {
    LocalDate date = LocalDate.of(2024, 2, 29);
    return new CalendarController.CalendarDay(
      date,
      true,
      false,
      Stream.of(plans).flatMap(plan -> PlanCalendarEntry.of(plan).stream()).toList()
    );
  }

  private static PlanPlace stop(String date, String time) {
    PlanPlace stop = new PlanPlace();
    stop.setVisitDate(LocalDate.parse(date));
    stop.setVisitTime(LocalTime.parse(time));
    return stop;
  }

  private static List<Plan> plansOf(List<PlanCalendarEntry> entries) {
    return entries.stream().map(PlanCalendarEntry::plan).toList();
  }

  private List<Plan> plansOn(ModelAndView view, String date) {
    return days(view)
      .stream()
      .filter(day -> day.date().equals(LocalDate.parse(date)))
      .flatMap(day -> plansOf(day.entries()).stream())
      .toList();
  }

  @SuppressWarnings("unchecked")
  private List<PlanCalendarEntry> selected(ModelAndView view) {
    return (List<PlanCalendarEntry>) view.getModel().get("selectedEntries");
  }

  @SuppressWarnings("unchecked")
  private List<CalendarController.CalendarDay> days(ModelAndView view) {
    return (List<CalendarController.CalendarDay>) view.getModel().get("days");
  }

  private Plan plan(String name, String date) {
    Plan plan = new Plan();
    plan.setName(name);
    plan.setEventDate(date == null ? null : LocalDate.parse(date));
    return plan;
  }
}
