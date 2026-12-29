package com.valhalla.integration;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.valhalla.domain.place.City;
import com.valhalla.domain.plan.Plan;
import com.valhalla.domain.plan.PlanBudget;
import com.valhalla.domain.plan.PlanRepository;
import com.valhalla.domain.plan.PlanService;
import com.valhalla.domain.user.User;
import com.valhalla.domain.user.UserRepository;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

@WebIntegrationTest
@Transactional
public class PlanBudgetIntegrationTest {

  @Autowired
  private WebApplicationContext context;

  @Autowired
  private PlanRepository plans;

  @Autowired
  private UserRepository users;

  @Autowired
  private PlanService service;

  @Autowired
  private EntityManager em;

  private MockMvc mvc;
  private UUID id;

  @BeforeEach
  public void setUp() {
    mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    Plan plan = new Plan();
    plan.setName("Budget plan");
    plan.setIsPublic(true);
    plan.setAdministrator(createUser("owner@budget.test"));
    User editor = createUser("editor@budget.test");
    plan.getParticipants().add(editor);
    plan.getEditors().add(editor);
    plan.getParticipants().add(createUser("member@budget.test"));
    id = plans.save(plan).getId();
  }

  @Test
  public void ownerAndEditorSavePersistedRangeAndClone() throws Exception {
    for (String role : new String[] { "owner", "editor" }) {
      mvc
        .perform(
          post("/plans/{id}/budget", id)
            .with(user(role + "@budget.test"))
            .with(csrf())
            .param("minimum", "1000.50")
            .param("maximum", "2000")
            .param("notes", "Food and tickets")
        )
        .andExpect(status().is3xxRedirection());
      em.flush();
      em.clear();
      assertEquals(
        0,
        plans
          .findById(id)
          .orElseThrow()
          .getBudget()
          .getMinimum()
          .compareTo(new BigDecimal("1000.50"))
      );
    }
    mvc
      .perform(get("/plans/{id}", id).with(user("member@budget.test")))
      .andExpect(status().isOk())
      .andExpect(content().string(containsString("Presupuesto del plan: ")))
      .andExpect(content().string(not(containsString("Tu presupuesto"))));
    mvc
      .perform(get("/plans/{id}", id).with(user("owner@budget.test")))
      .andExpect(content().string(containsString("Tu presupuesto: ")));
    mvc
      .perform(get("/plans/{id}/public", id))
      .andExpect(status().isOk())
      .andExpect(content().string(containsString("ARS 1.000 a 2.000</strong> por persona")))
      .andExpect(content().string(not(containsString("Tu presupuesto"))))
      .andExpect(content().string(containsString("Food and tickets")));
    // Los importes son de la ciudad del plan, y su copia sigue en la misma.
    Plan inRome = plans.findById(id).orElseThrow();
    inRome.setCity(City.ROME);
    plans.save(inRome);
    mvc
      .perform(get("/plans/{id}/public", id))
      .andExpect(content().string(containsString("EUR 1.000 a 2.000</strong> por persona")));
    mvc
      .perform(get("/plans/{id}", id).with(user("owner@budget.test")))
      .andExpect(content().string(containsString("EUR por persona, para todo el recorrido.")))
      .andExpect(content().string(containsString("\"RESTAURANT\":22")))
      .andExpect(content().string(containsString("\"BUS\":2")));
    Plan copy = service.clonePlan(id, "member@budget.test");
    assertEquals(City.ROME, copy.getCity());
    assertEquals("Food and tickets", copy.getBudget().getNotes());
  }

  @Test
  public void thePublicViewShowsTheBudgetOnlyWhenItSaysSomething() throws Exception {
    String withoutBudget = publicViewWith(new PlanBudget());
    assertFalse(withoutBudget.contains("id=\"presupuesto\""));
    assertFalse(withoutBudget.contains("Sin estimar"));

    String onlyNotes = publicViewWith(new PlanBudget(null, null, "Cada quien paga lo suyo"));
    assertTrue(onlyNotes.contains("Cada quien paga lo suyo"));
    assertFalse(onlyNotes.contains("por persona"));

    // Un plan sorpresa publicado: el rango, el total del grupo y nada de como se armo.
    String surprise = publicViewWith(
      new PlanBudget(
        new BigDecimal("10000.00"),
        new BigDecimal("25000.00"),
        "Sorprendeme: estilo mixto, presupuesto $25000 por persona",
        4
      )
    );
    assertTrue(surprise.contains("ARS 10.000 a 25.000</strong> por persona"));
    assertTrue(surprise.contains("Para 4 personas: ARS 40.000 a 100.000"));
    assertFalse(surprise.contains("Sorprendeme:"));
    assertFalse(surprise.contains("Plan sorpresa"));

    // La indicacion para ajustarlo queda en el detalle, que es donde se puede.
    mvc
      .perform(get("/plans/{id}", id).with(user("owner@budget.test")))
      .andExpect(content().string(containsString("reordenar las paradas")));
  }

  private String publicViewWith(PlanBudget budget) throws Exception {
    Plan plan = plans.findById(id).orElseThrow();
    plan.setBudget(budget);
    plans.save(plan);
    return mvc
      .perform(get("/plans/{id}/public", id))
      .andExpect(status().isOk())
      .andReturn()
      .getResponse()
      .getContentAsString();
  }

  @Test
  public void invalidInputsRenderErrorsWithoutSaving() throws Exception {
    for (String[] values : new String[][] {
      { "20", "10" },
      { "-1", "10" },
      { "1.001", "10" },
      { "1", "" },
      { "bad", "10" },
      { "1", "10000000000" },
    }) {
      mvc
        .perform(
          post("/plans/{id}/budget", id)
            .with(user("owner@budget.test"))
            .with(csrf())
            .param("minimum", values[0])
            .param("maximum", values[1])
        )
        .andExpect(status().isOk())
        .andExpect(model().attributeHasErrors("budgetForm"));
      assertFalse(plans.findById(id).orElseThrow().getBudget().isEstimated());
    }
  }

  @Test
  public void memberCannotWriteAndCsrfIsRequired() throws Exception {
    mvc
      .perform(
        post("/plans/{id}/budget", id)
          .with(user("member@budget.test"))
          .with(csrf())
          .param("minimum", "1")
          .param("maximum", "2")
      )
      .andExpect(status().isNotFound());
    mvc
      .perform(post("/plans/{id}/budget", id).with(user("owner@budget.test")))
      .andExpect(status().isForbidden());
    assertFalse(plans.findById(id).orElseThrow().getBudget().isEstimated());
  }

  @Test
  public void zeroMeansFreeAndEmptyClearsEstimate() throws Exception {
    mvc
      .perform(
        post("/plans/{id}/budget", id)
          .with(user("owner@budget.test"))
          .with(csrf())
          .param("minimum", "0")
          .param("maximum", "0")
      )
      .andExpect(status().is3xxRedirection());
    assertTrue(plans.findById(id).orElseThrow().getBudget().isEstimated());
    assertFalse(plans.findById(id).orElseThrow().getBudget().isRange());
    mvc
      .perform(
        post("/plans/{id}/budget", id)
          .with(user("editor@budget.test"))
          .with(csrf())
          .param("minimum", "")
          .param("maximum", "")
      )
      .andExpect(status().is3xxRedirection());
    assertFalse(plans.findById(id).orElseThrow().getBudget().isEstimated());
  }

  private User createUser(String email) {
    User user = new User();
    user.setEmail(email);
    user.setPassword("password123");
    user.setRole("USER");
    users.save(user);
    return user;
  }
}
