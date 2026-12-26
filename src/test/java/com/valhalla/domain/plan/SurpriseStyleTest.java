package com.valhalla.domain.plan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.valhalla.domain.place.PlaceCategory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class SurpriseStyleTest {

  @ParameterizedTest
  @CsvSource(
    {
      "gastronomia, 25000, GASTRONOMIA",
      "cultura, 0, CULTURA",
      "aire_libre, 1500.5, AIRE_LIBRE",
      "mixto, 1500.55, MIXTO",
    }
  )
  void reconoceLasNotasDeUnPlanSorpresaViejo(String text, String amount, SurpriseStyle expected) {
    assertEquals(
      expected,
      SurpriseStyle.fromOldNotes(
        "Sorprendeme: estilo " + text + ", presupuesto $" + amount + " por persona"
      )
    );
  }

  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(
    strings = {
      "Traer abrigo",
      "Sorprendeme: con algo rico",
      "Sorprendeme: estilo mixto",
      "Sorprendeme: estilo playa, presupuesto $100 por persona",
      "Sorprendeme: estilo mixto, presupuesto $100 por persona y traer abrigo",
      "sorprendeme: estilo mixto, presupuesto $100 por persona",
    }
  )
  void cualquierOtraNotaLaEscribioUnaPersona(String notes) {
    assertNull(SurpriseStyle.fromOldNotes(notes));
  }

  @Test
  void elEstiloDelFormularioQueNoExisteValeMixto() {
    assertEquals(SurpriseStyle.AIRE_LIBRE, SurpriseStyle.of("aire_libre"));
    assertEquals(SurpriseStyle.MIXTO, SurpriseStyle.of("playa"));
    assertEquals(SurpriseStyle.MIXTO, SurpriseStyle.of(null));
  }

  @Test
  void cadaEstiloDiceQueLugaresVan() {
    assertTrue(SurpriseStyle.CULTURA.includes(PlaceCategory.MUSEUM));
    assertFalse(SurpriseStyle.CULTURA.includes(PlaceCategory.BAR));
    assertTrue(SurpriseStyle.MIXTO.includes(PlaceCategory.BAR));
    assertFalse(SurpriseStyle.MIXTO.includes(null));
    assertEquals("Plan sorpresa · aire libre", SurpriseStyle.AIRE_LIBRE.getDescription());
  }
}
