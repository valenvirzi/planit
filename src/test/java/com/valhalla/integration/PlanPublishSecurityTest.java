package com.valhalla.integration;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.valhalla.domain.user.User;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

/** [STD] `POST /api/plans/{id}/publish`: quién puede hacer público un plan al compartirlo. */
class PlanPublishSecurityTest extends PlanPlaceWebFixture {

  @Test
  void theOwnerPublishesWithoutChangingAnythingElse() throws Exception {
    publishAs("apl@test.com").andExpect(status().isOk());

    var stored = plans.findById(plan.getId()).orElseThrow();
    assertTrue(stored.getIsPublic());
    assertEquals("Itinerary", stored.getName());
  }

  @Test
  void anEditorPublishesAndAPlainParticipantCannot() throws Exception {
    User guest = new User();
    guest.setEmail("guest@test.com");
    guest.setPassword("password");
    guest.setRole("USER");
    users.save(guest);
    plan.getParticipants().add(guest);
    plans.save(plan);

    publishAs("guest@test.com")
      .andExpect(status().isNotFound())
      .andExpect(jsonValue("/error", "El plan ya no existe o no tenés permiso para cambiarlo."));
    assertFalse(plans.findById(plan.getId()).orElseThrow().getIsPublic());

    plan.getEditors().add(guest);
    plans.save(plan);
    publishAs("guest@test.com").andExpect(status().isOk());
    assertTrue(plans.findById(plan.getId()).orElseThrow().getIsPublic());
  }

  @Test
  void strangersAndRequestsWithoutTokenAreRejected() throws Exception {
    publishAs("other@test.com").andExpect(status().isNotFound());
    mvc
      .perform(post("/api/plans/" + plan.getId() + "/publish").with(user("apl@test.com")))
      .andExpect(status().isForbidden());
    assertFalse(plans.findById(plan.getId()).orElseThrow().getIsPublic());
  }

  private ResultActions publishAs(String email) throws Exception {
    return mvc.perform(
      post("/api/plans/" + plan.getId() + "/publish").with(user(email)).with(csrf())
    );
  }
}
