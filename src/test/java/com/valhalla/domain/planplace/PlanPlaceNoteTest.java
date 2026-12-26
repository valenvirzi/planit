package com.valhalla.domain.planplace;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;

import com.valhalla.domain.plan.Plan;
import com.valhalla.domain.user.User;
import org.junit.jupiter.api.Test;

/** 13-PVP AC-02: la nota de una parada la leen quien creo el plan y quienes participan. */
public class PlanPlaceNoteTest {

  private static final String NOTE = "Tocar timbre en el 2B";

  @Test
  public void onlyWhoGoesReadsTheNote() {
    Plan plan = new Plan();
    plan.setAdministrator(user("duenio@test.com"));
    plan.getParticipants().add(user("va@test.com"));
    PlanPlace stop = stop();
    plan.addPlanPlace(stop);

    assertThat(stop.getDescriptionFor("duenio@test.com"), is(NOTE));
    assertThat(stop.getDescriptionFor("va@test.com"), is(NOTE));
    assertThat(stop.getDescriptionFor("otra@test.com"), is(nullValue()));
    assertThat(stop.getDescriptionFor(null), is(nullValue()));
  }

  @Test
  public void aStopWithoutPlanShowsItsNoteToNobody() {
    assertThat(stop().getDescriptionFor("duenio@test.com"), is(nullValue()));
  }

  private static PlanPlace stop() {
    PlanPlace stop = new PlanPlace();
    stop.setDescription(NOTE);
    return stop;
  }

  private static User user(String email) {
    User user = new User();
    user.setEmail(email);
    return user;
  }
}
