package com.valhalla.presentation.plan;

import static com.valhalla.presentation.shared.SuccessRedirects.confirmed;

import com.valhalla.domain.place.City;
import com.valhalla.domain.place.PlaceRepository;
import com.valhalla.domain.plan.Plan;
import com.valhalla.domain.plan.PlanService;
import com.valhalla.domain.plan.SurprisePlanService;
import com.valhalla.language.Texts;
import jakarta.validation.Valid;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** "Sorprendeme": preguntas mínimas, plan privado generado y otra sugerencia después. */
@Controller
@RequestMapping("/plans")
public class SurprisePlanController {

  private static final String VIEW_SURPRISE = "pages/plans/surprise";
  private static final String REDIRECT_PLAN_DETAIL = "redirect:/plans/";
  private static final String FORM_ATTR = "surpriseForm";
  private static final String TODAY_ATTR = "today";
  private static final String CURRENCY_ATTR = "currency";
  private static final String NOTICE_ATTR = "surpriseNotice";
  private static final City CITY = City.ORIGINAL;
  private static final String ITINERARY = "#itinerary-heading";

  private final PlanService planService;
  private final PlaceRepository placeRepository;
  private final SurprisePlanService surprisePlanService;
  private final Clock clock;

  @Autowired
  public SurprisePlanController(
    PlanService planService,
    PlaceRepository placeRepository,
    SurprisePlanService surprisePlanService,
    Clock clock
  ) {
    this.planService = planService;
    this.placeRepository = placeRepository;
    this.surprisePlanService = surprisePlanService;
    this.clock = clock;
  }

  @GetMapping("/surprise")
  public ModelAndView surpriseForm() {
    SurpriseRequest form = new SurpriseRequest();
    LocalDate today = CITY.today(clock);
    form.setDate(today.plusDays(7));
    form.setStyle("mixto");
    ModelAndView view = new ModelAndView(VIEW_SURPRISE, Map.of(FORM_ATTR, form));
    view.addObject(TODAY_ATTR, today.toString());
    view.addObject(CURRENCY_ATTR, CITY.getCurrency());
    return view;
  }

  @PostMapping("/surprise")
  public ModelAndView createSurprise(
    @Valid @ModelAttribute(FORM_ATTR) SurpriseRequest form,
    BindingResult bindingResult,
    Authentication authentication
  ) {
    // "Hoy" es el de la ciudad, el mismo que ofrece el campo: @FutureOrPresent usa el del servidor.
    if (form.getDate() != null && form.getDate().isBefore(CITY.today(clock))) {
      bindingResult.rejectValue("date", "date", Texts.get("surprise.date.past"));
    }
    if (bindingResult.hasErrors()) {
      return surpriseView(form, bindingResult);
    }
    try {
      Plan draft = SurprisePlanFactory.build(form, CITY, placeRepository.findAll());
      Plan created = planService.createPlan(draft, authentication.getName());
      return new ModelAndView(REDIRECT_PLAN_DETAIL + created.getId());
    } catch (IllegalArgumentException e) {
      bindingResult.rejectValue("budget", "budget", e.getMessage());
      return surpriseView(form, bindingResult);
    }
  }

  /**
   * "Otra sugerencia" desde el detalle. Si cambió algo se vuelve al recorrido, que es lo nuevo; si
   * no, el motivo queda al lado del botón.
   */
  @PostMapping("/{id}/surprise")
  public ModelAndView suggestOtherStops(
    @PathVariable UUID id,
    @RequestParam(defaultValue = "false") boolean discardEdits,
    Authentication authentication,
    RedirectAttributes redirectAttributes
  ) {
    String detail = REDIRECT_PLAN_DETAIL + id;
    return switch (
      surprisePlanService.suggestOtherStops(id, discardEdits, authentication.getName())
    ) {
      case CHANGED -> confirmed(detail + ITINERARY, Texts.get("surprise.suggest.changed"));
      case CHANGED_WITH_FEWER_STOPS -> confirmed(
        detail + ITINERARY,
        Texts.get("surprise.suggest.changed-fewer")
      );
      case NO_OTHER_PLACES -> {
        redirectAttributes.addFlashAttribute(
          NOTICE_ATTR,
          Texts.get("surprise.suggest.no-other-places")
        );
        yield new ModelAndView(detail);
      }
      case WOULD_LOSE_EDITS -> {
        redirectAttributes.addFlashAttribute(
          NOTICE_ATTR,
          Texts.get("surprise.suggest.would-lose-edits")
        );
        yield new ModelAndView(detail);
      }
    };
  }

  private ModelAndView surpriseView(SurpriseRequest form, BindingResult bindingResult) {
    ModelAndView view = new ModelAndView(VIEW_SURPRISE);
    view.addObject(FORM_ATTR, form);
    view.addObject(
      org.springframework.validation.BindingResult.MODEL_KEY_PREFIX + FORM_ATTR,
      bindingResult
    );
    view.addObject(TODAY_ATTR, CITY.today(clock).toString());
    view.addObject(CURRENCY_ATTR, CITY.getCurrency());
    return view;
  }
}
