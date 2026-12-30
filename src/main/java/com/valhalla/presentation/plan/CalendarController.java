package com.valhalla.presentation.plan;

import com.valhalla.domain.place.City;
import com.valhalla.domain.plan.Plan;
import com.valhalla.domain.plan.PlanService;
import com.valhalla.language.Languages;
import com.valhalla.language.Texts;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.ModelMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

@Controller
public class CalendarController {

  private final PlanService planService;
  private final Clock clock;

  public CalendarController(PlanService planService, Clock clock) {
    this.planService = planService;
    this.clock = clock;
  }

  @GetMapping("/plans/calendar")
  public ModelAndView calendar(
    Authentication authentication,
    @RequestParam(required = false) String month,
    @RequestParam(name = "date", required = false) String requestedDay,
    City visitorCity
  ) {
    LocalDate today = visitorCity.today(this.clock);
    YearMonth selected = resolveMonth(month, today);
    String email = authentication.getName();
    List<Plan> plans = Stream
      .concat(
        planService.getPlansByUserEmail(email).stream(),
        planService.getParticipantPlans(email).stream()
      )
      .distinct()
      .sorted(Comparator.comparing(Plan::getName))
      .toList();
    Map<LocalDate, List<PlanCalendarEntry>> entriesByDate = plans
      .stream()
      .flatMap(plan -> PlanCalendarEntry.of(plan).stream())
      .sorted(PlanCalendarEntry.BY_TIME)
      .collect(Collectors.groupingBy(PlanCalendarEntry::date));
    Map<String, Object> model = new ModelMap();
    LocalDate activeDate = resolveDate(requestedDay, selected, today);
    model.put("selectedDate", activeDate);
    model.put("selectedEntries", entriesByDate.getOrDefault(activeDate, List.of()));
    model.put("selectedMonth", selected.toString());
    model.put("days", calendarDays(selected, today, entriesByDate));
    model.put(
      "monthLabel",
      selected.format(
        DateTimeFormatter.ofPattern(Texts.get("calendar.date.month"), Languages.current())
      )
    );
    model.put("previousMonth", selected.minusMonths(1).toString());
    model.put("nextMonth", selected.plusMonths(1).toString());
    model.put("hasPlans", !plans.isEmpty());
    model.put(
      "undatedPlans",
      plans.stream().filter(plan -> PlanCalendarEntry.of(plan).isEmpty()).toList()
    );
    return new ModelAndView("pages/plans/calendar", model);
  }

  private static YearMonth resolveMonth(String month, LocalDate today) {
    if (month != null) {
      try {
        YearMonth requested = YearMonth.parse(month);
        if (requested.getYear() >= 1900 && requested.getYear() <= 9998) {
          return requested;
        }
      } catch (java.time.format.DateTimeParseException ignored) {
        return YearMonth.from(today);
      }
    }
    return YearMonth.from(today);
  }

  private static LocalDate resolveDate(String requestedDay, YearMonth selected, LocalDate today) {
    LocalDate fallback = selected.equals(YearMonth.from(today)) ? today : selected.atDay(1);
    if (requestedDay != null) {
      try {
        LocalDate requestedDate = LocalDate.parse(requestedDay);
        if (YearMonth.from(requestedDate).equals(selected)) {
          return requestedDate;
        }
      } catch (java.time.format.DateTimeParseException ignored) {
        return fallback;
      }
    }
    return fallback;
  }

  private static List<CalendarDay> calendarDays(
    YearMonth selected,
    LocalDate today,
    Map<LocalDate, List<PlanCalendarEntry>> entriesByDate
  ) {
    LocalDate first = selected.atDay(1);
    LocalDate start = first.minusDays(first.getDayOfWeek().getValue() - 1L);
    int cells = ((first.getDayOfWeek().getValue() - 1 + selected.lengthOfMonth() + 6) / 7) * 7;
    return IntStream
      .range(0, cells)
      .mapToObj(offset -> {
        LocalDate date = start.plusDays(offset);
        return new CalendarDay(
          date,
          YearMonth.from(date).equals(selected),
          date.equals(today),
          entriesByDate.getOrDefault(date, List.of())
        );
      })
      .toList();
  }

  public record CalendarDay(
    LocalDate date,
    boolean currentMonth,
    boolean today,
    List<PlanCalendarEntry> entries
  ) {
    /** Cuántos planes entran con nombre en una celda antes de resumir el resto. */
    private static final int CELL_LINES = 2;

    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm");

    /** Los que se leen en la celda: con más de dos, el segundo renglón es para "+N más". */
    public List<PlanCalendarEntry> shown() {
      return entries.size() > CELL_LINES ? entries.subList(0, CELL_LINES - 1) : entries;
    }

    public int hidden() {
      return entries.size() - shown().size();
    }

    /** Lo que hay ese día, dicho entero: en la celda los nombres se cortan. */
    public String summary() {
      if (entries.isEmpty()) {
        return Texts.get("calendar.day.empty");
      }
      String list = entries.stream().map(CalendarDay::describe).collect(Collectors.joining(", "));
      return Texts.get("calendar.day.summary", entries.size(), list);
    }

    private static String describe(PlanCalendarEntry entry) {
      String time = entry.time() == null ? "" : CLOCK.format(entry.time()) + " ";
      String day = entry.dayLabel() == null ? "" : " (" + entry.dayLabel() + ")";
      return time + entry.plan().getName() + day;
    }
  }
}
