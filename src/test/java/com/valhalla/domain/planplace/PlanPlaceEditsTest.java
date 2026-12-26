package com.valhalla.domain.planplace;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.valhalla.domain.place.Place;
import com.valhalla.domain.place.PlaceCategory;
import com.valhalla.domain.plan.TransportMode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Que cuenta como cargado a mano en una parada: es lo que se avisa antes de cambiarla por otra. */
class PlanPlaceEditsTest {

  private PlanPlace stop;

  @BeforeEach
  void init() {
    Place museum = new Place();
    museum.setCategory(PlaceCategory.MUSEUM);
    stop = new PlanPlace();
    stop.setPlace(museum);
  }

  @Test
  void unaParadaRecienPuestaNoTieneNada() {
    assertFalse(stop.hasEdits());
    stop.setDescription("  ");
    assertFalse(stop.hasEdits());
  }

  @Test
  void laDuracionQueLeTocaAlLugarNoLaCargoNadie() {
    stop.setDurationMinutes(90);
    assertFalse(stop.hasEdits());
    stop.getPlace().setDefaultDurationMinutes(40);
    assertTrue(stop.hasEdits());
    stop.setDurationMinutes(40);
    assertFalse(stop.hasEdits());
  }

  @Test
  void cuentanLaNotaElHorarioFijadoYElTraslado() {
    stop.setDescription("Entradas a nombre de Ana");
    assertTrue(stop.hasEdits());
    stop.setDescription(null);
    stop.setTimePinned(true);
    assertTrue(stop.hasEdits());
    stop.setTimePinned(false);
    stop.setTransportModeToNext(TransportMode.CAR);
    assertTrue(stop.hasEdits());
    stop.setTransportModeToNext(null);
    stop.setTravelMinutesToNext(12);
    assertTrue(stop.hasEdits());
  }
}
