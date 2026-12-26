package com.valhalla.infrastructure;

import com.valhalla.domain.place.Place;
import com.valhalla.domain.place.PlaceCategory;
import com.valhalla.domain.place.PlaceRepository;
import com.valhalla.domain.plan.PlanScheduleCalculator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationListener;
import org.springframework.context.event.ContextRefreshedEvent;
import org.springframework.stereotype.Component;

@Component
public class PlaceDataSeeder implements ApplicationListener<ContextRefreshedEvent> {

  private static final Logger LOGGER = Logger.getLogger(PlaceDataSeeder.class.getName());
  private final PlaceRepository placeRepository;
  private boolean seeded;

  /** Los puntos salen de OpenStreetMap; PlaceDataSeederTest los compara con el. */
  private static final List<PlaceData> PLACES = List.of(
    new PlaceData(
      "El Sanjuanino",
      "Empanadas portenas clasicas y comida del norte",
      PlaceCategory.RESTAURANT,
      "Posadas 1515",
      -34.58727,
      -58.38739
    ),
    new PlaceData(
      "La Viruta",
      "Milonga de tango y escuela de baile en Palermo",
      PlaceCategory.NIGHTLIFE,
      "Armenia 1366",
      -34.59163,
      -58.43087
    ),
    new PlaceData(
      "MALBA",
      "Museo de Arte Latinoamericano de Buenos Aires",
      PlaceCategory.MUSEUM,
      "Av. Figueroa Alcorta 3415",
      -34.57688,
      -58.40339
    ),
    new PlaceData(
      "Plaza Serrano",
      "Plaza con feria de artesanos los domingos",
      PlaceCategory.SHOPPING,
      "Serrano y Honduras, Palermo",
      -34.58876,
      -58.43017
    ),
    new PlaceData(
      "Cafe Tortoni",
      "El cafe mas antiguo de Buenos Aires (1858)",
      PlaceCategory.CAFE,
      "Av. de Mayo 825",
      -34.60869,
      -58.37811
    ),
    new PlaceData(
      "Parque Tres de Febrero",
      "Gran parque con lagos y areas verdes",
      PlaceCategory.PARK,
      "Av. Iraola y Av. Pedro Montt, Palermo",
      -34.57292,
      -58.4157
    ),
    new PlaceData(
      "El Ateneo Grand Splendid",
      "Libreria en un antiguo teatro",
      PlaceCategory.CULTURE,
      "Av. Santa Fe 1860",
      -34.59598,
      -58.39426
    ),
    new PlaceData(
      "Cerveceria General San Martin",
      "Cerveceria artesanal con shows en vivo",
      PlaceCategory.BAR,
      "Av. Corrientes 1475",
      -34.60395,
      -58.38755
    ),
    new PlaceData(
      "Planetario Galileo Galilei",
      "Planetario ubicado en el Parque Tres de Febrero",
      PlaceCategory.CULTURE,
      "Av. Sarmiento y Belisario Roldán",
      -34.56965,
      -58.41172
    ),
    new PlaceData(
      "Parrilla Don Julio",
      "Parrilla galardonada a nivel internacional",
      PlaceCategory.RESTAURANT,
      "Guatemala 4699",
      -34.58632,
      -58.42433
    ),
    new PlaceData(
      "Obelisco de Buenos Aires",
      "Monumento emblematico en el cruce de la Avenida 9 de Julio y Corrientes",
      PlaceCategory.OTHER,
      "Av. 9 de Julio y Corrientes",
      -34.60371,
      -58.38163
    ),
    new PlaceData(
      "Estadio Monumental",
      "Estadio de River Plate en el barrio de Belgrano",
      PlaceCategory.SPORT,
      "Av. Figueroa Alcorta 7597",
      -34.5453,
      -58.4497
    )
  );

  /** Los dos bares del plan de muestra de {@link DemoInteractionSeeder}. */
  static final Location BAR_IDEAL = new Location("Suipacha 384", -34.60389, -58.37973);
  static final Location CONFITERIA_DEL_MOLINO = new Location(
    "Av. Rivadavia 1801",
    -34.60907,
    -58.39217
  );

  /** Donde ubicaban a cada lugar las bases sembradas antes de corregir direcciones y puntos. */
  private static final Map<String, Location> FORMER_LOCATIONS = Map.ofEntries(
    Map.entry("El Sanjuanino", new Location("Av. del Libertador 1234", -34.5895, -58.4095)),
    Map.entry("La Viruta", new Location("Armenia 1366", -34.6025, -58.4185)),
    Map.entry("MALBA", new Location("Av. Figueroa Alcorta 3415", -34.5833, -58.3928)),
    Map.entry("Plaza Serrano", new Location("Plaza Cortazar, Palermo", -34.5818, -58.4187)),
    Map.entry("Cafe Tortoni", new Location("Av. de Mayo 825", -34.6083, -58.3722)),
    Map.entry("Parque Tres de Febrero", new Location("Palermo", -34.5747, -58.4103)),
    Map.entry("El Ateneo Grand Splendid", new Location("Av. Santa Fe 1860", -34.5967, -58.3817)),
    Map.entry(
      "Cerveceria General San Martin",
      new Location("Av. Corrientes 1475", -34.6033, -58.3817)
    ),
    Map.entry("Planetario Galileo Galilei", new Location("Av. Sarmiento s/n", -34.5725, -58.4172)),
    Map.entry("Parrilla Don Julio", new Location("Guatemala 4699", -34.5892, -58.4262)),
    Map.entry(
      "Obelisco de Buenos Aires",
      new Location("Av. 9 de Julio y Corrientes", -34.6054, -58.3815)
    ),
    Map.entry(DemoInteractionSeeder.BAR_IDEAL, new Location("Buenos Aires", -34.6037, -58.3816)),
    Map.entry(
      DemoInteractionSeeder.CONFITERIA_DEL_MOLINO,
      new Location("Buenos Aires", -34.6037, -58.3816)
    )
  );

  @Autowired
  public PlaceDataSeeder(PlaceRepository placeRepository) {
    this.placeRepository = placeRepository;
  }

  @Override
  public synchronized void onApplicationEvent(ContextRefreshedEvent event) {
    ensureSeeded();
  }

  /**
   * Idempotente: carga el catalogo si esta vacio, y si no solo corrige las ubicaciones que el
   * catalogo anterior tenia mal. Es publico porque el seeder del feed
   * [PPV] puede llegar a correr antes que este (el orden de los listeners no esta garantizado)
   * y necesita los lugares ya cargados para armar los itinerarios.
   */
  public synchronized void ensureSeeded() {
    if (seeded) {
      return;
    }
    seeded = true;
    if (placeRepository.count() > 0) {
      correctFormerLocations();
      return;
    }
    PLACES.forEach(this::savePlace);
    LOGGER.info("Place seed data loaded");
  }

  /**
   * Solo toca una fila con el nombre, la direccion y el punto que dejaba el catalogo anterior: si
   * alguien edito uno de los tres desde el ABM, manda lo que escribio.
   */
  private void correctFormerLocations() {
    Map<String, Location> current = currentLocations();
    int corrected = 0;
    for (Place place : placeRepository.findAll()) {
      Location former = FORMER_LOCATIONS.get(place.getName());
      if (former == null || !former.equals(Location.of(place))) {
        continue;
      }
      current.get(place.getName()).applyTo(place);
      placeRepository.save(place);
      corrected++;
    }
    if (corrected > 0 && LOGGER.isLoggable(Level.INFO)) {
      LOGGER.info("Place locations corrected: " + corrected);
    }
  }

  private static Map<String, Location> currentLocations() {
    Map<String, Location> locations = new HashMap<>();
    PLACES.forEach(data -> locations.put(data.name(), data.location()));
    locations.put(DemoInteractionSeeder.BAR_IDEAL, BAR_IDEAL);
    locations.put(DemoInteractionSeeder.CONFITERIA_DEL_MOLINO, CONFITERIA_DEL_MOLINO);
    return locations;
  }

  private void savePlace(PlaceData data) {
    Place place = new Place();
    place.setName(data.name());
    place.setDescription(data.description());
    place.setCategory(data.category());
    // [SCH] El catalogo nace con la duracion tipica de su categoria; despues se edita desde el ABM.
    place.setDefaultDurationMinutes(PlanScheduleCalculator.defaultDurationMinutes(data.category()));
    data.location().applyTo(place);
    place.setImageUrl(data.imageUrl()); // null en todo el dataset: la vista cae al placeholder
    placeRepository.save(place);
  }

  /** Direccion y punto van juntos: el pin tiene que caer donde dice la direccion. */
  record Location(String address, Double latitude, Double longitude) {
    static Location of(Place place) {
      return new Location(place.getAddress(), place.getLatitude(), place.getLongitude());
    }

    void applyTo(Place place) {
      place.setAddress(address);
      place.setLatitude(latitude);
      place.setLongitude(longitude);
    }
  }

  private record PlaceData(
    String name,
    String description,
    PlaceCategory category,
    String address,
    double latitude,
    double longitude,
    String imageUrl
  ) {
    /** Los 10 lugares originales no cargan imagen: el placeholder es el default (U-09). */
    PlaceData(
      String name,
      String description,
      PlaceCategory category,
      String address,
      double latitude,
      double longitude
    ) {
      this(name, description, category, address, latitude, longitude, null);
    }

    Location location() {
      return new Location(address, latitude, longitude);
    }
  }
}
