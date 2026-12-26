package com.valhalla.presentation.plan;

import static com.valhalla.presentation.shared.SuccessRedirects.confirmed;

import com.valhalla.domain.place.PlaceRepository;
import com.valhalla.domain.plan.Plan;
import com.valhalla.domain.plan.PlanDiscovery;
import com.valhalla.domain.plan.PlanService;
import com.valhalla.domain.plan.SurprisePlanService;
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

/** [SURPRISE] "Sorprendeme": preguntas mínimas, plan privado generado y otra sugerencia después. */
@Controller
@RequestMapping("/plans")
public class SurprisePlanController {

  private static final String VIEW_SURPRISE = "pages/plans/surprise";
  private static final String REDIRECT_PLAN_DETAIL = "redirect:/plans/";
  private static final String FORM_ATTR = "surpriseForm";
  private static final String TODAY_ATTR = "today";
  private static final String NOTICE_ATTR = "surpriseNotice";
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
    LocalDate today = PlanDiscovery.today(clock);
    form.setDate(today.plusDays(7));
    form.setStyle("mixto");
    ModelAndView view = new ModelAndView(VIEW_SURPRISE, Map.of(FORM_ATTR, form));
    view.addObject(TODAY_ATTR, today.toString());
    return view;
  }

  @PostMapping("/surprise")
  public ModelAndView createSurprise(
    @Valid @ModelAttribute(FORM_ATTR) SurpriseRequest form,
    BindingResult bindingResult,
    Authentication authentication
  ) {
    // "Hoy" es el de Buenos Aires, el mismo que ofrece el campo: @FutureOrPresent usa el del servidor.
    if (form.getDate() != null && form.getDate().isBefore(PlanDiscovery.today(clock))) {
      bindingResult.rejectValue("date", "date", "La fecha no puede ser anterior a hoy");
    }
    if (bindingResult.hasErrors()) {
      return surpriseView(form, bindingResult);
    }
    try {
      Plan draft = SurprisePlanFactory.build(form, placeRepository.findAll());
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
      case CHANGED -> confirmed(detail + ITINERARY, "Cambiamos las paradas del plan por otras.");
      case CHANGED_WITH_FEWER_STOPS -> confirmed(
        detail + ITINERARY,
        "Cambiamos las paradas. Ahora son menos, para no repetir lugares ni pasarnos del presupuesto."
      );
      case NO_OTHER_PLACES -> {
        redirectAttributes.addFlashAttribute(
          NOTICE_ATTR,
          "No cambiamos nada: no hay otros lugares para el estilo y el presupuesto de este plan."
        );
        yield new ModelAndView(detail);
      }
      case WOULD_LOSE_EDITS -> {
        redirectAttributes.addFlashAttribute(
          NOTICE_ATTR,
          "No cambiamos nada: hay paradas agregadas, notas, horarios o duraciones que se perderían. " +
          "Si igual querés otras, volvé a tocar “Otra sugerencia”."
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
    view.addObject(TODAY_ATTR, PlanDiscovery.today(clock).toString());
    return view;
  }
}
