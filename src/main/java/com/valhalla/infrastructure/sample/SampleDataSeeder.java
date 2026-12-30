package com.valhalla.infrastructure.sample;

import com.valhalla.domain.follow.Follow;
import com.valhalla.domain.follow.FollowRepository;
import com.valhalla.domain.place.City;
import com.valhalla.domain.place.Place;
import com.valhalla.domain.place.PlaceRepository;
import com.valhalla.domain.plan.Plan;
import com.valhalla.domain.plan.PlanService;
import com.valhalla.domain.planplace.PlanPlace;
import com.valhalla.domain.rating.PlanRating;
import com.valhalla.domain.rating.PlanRatingRepository;
import com.valhalla.domain.user.User;
import com.valhalla.domain.user.UserRepository;
import com.valhalla.domain.user.UserService;
import com.valhalla.infrastructure.sample.SampleCity.SamplePlace;
import com.valhalla.infrastructure.sample.SampleCity.SamplePlan;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.TemporalAdjusters;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.springframework.context.ApplicationListener;
import org.springframework.context.event.ContextRefreshedEvent;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Llena una base vacía con lugares reales de cada ciudad. Con {@code -Dseed.demoPlans=true} suma
 * gente inventada y sus planes públicos, para que nadie entre a un sitio vacío.
 *
 * <p>Una base que ya tiene lugares no se toca: lo que haya cambiado un admin queda como está.
 */
@Component
public class SampleDataSeeder implements ApplicationListener<ContextRefreshedEvent> {

  private static final Logger LOGGER = Logger.getLogger(SampleDataSeeder.class.getName());

  private static final String PLANS_PROPERTY = "seed.demoPlans";
  private static final String PLANS_ENV = "SEED_DEMO_PLANS";

  /** Días de aviso que tiene, como poco, el plan más cercano. */
  private static final int DAYS_AHEAD = 3;

  /** Un nombre que se usa en {@code people} con la persona que es. */
  private record Person(String id, String firstName, String lastName) {
    String email() {
      return id + "@planit.demo";
    }
  }

  private static final List<Person> PEOPLE = List.of(
    new Person("lucia", "Lucía", "Peralta"),
    new Person("mateo", "Mateo", "Ríos"),
    new Person("emma", "Emma", "Clarke"),
    new Person("daniel", "Daniel", "Brooks"),
    new Person("camille", "Camille", "Laurent"),
    new Person("kenji", "Kenji", "Mori"),
    new Person("beatriz", "Beatriz", "Souza"),
    new Person("elif", "Elif", "Demir")
  );

  /** Cada quien sigue al que le sigue en la lista y al de más allá. */
  private static final List<Integer> FOLLOWED = List.of(1, 3);

  private final PlaceRepository placeRepository;
  private final PlanService planService;
  private final PlanRatingRepository planRatingRepository;
  private final UserService userService;
  private final UserRepository userRepository;
  private final FollowRepository followRepository;
  private final Clock clock;
  private final TransactionTemplate transaction;

  private boolean seeded;

  public SampleDataSeeder(
    PlaceRepository placeRepository,
    PlanService planService,
    PlanRatingRepository planRatingRepository,
    UserService userService,
    UserRepository userRepository,
    FollowRepository followRepository,
    Clock clock,
    PlatformTransactionManager transactionManager
  ) {
    this.placeRepository = placeRepository;
    this.planService = planService;
    this.planRatingRepository = planRatingRepository;
    this.userService = userService;
    this.userRepository = userRepository;
    this.followRepository = followRepository;
    this.clock = clock;
    this.transaction = new TransactionTemplate(transactionManager);
  }

  /** Las muestras con gente y planes se piden aparte: las suites y un arranque común no las quieren. */
  public boolean plansRequested() {
    String fallback = System.getenv().getOrDefault(PLANS_ENV, "false");
    return Boolean.parseBoolean(System.getProperty(PLANS_PROPERTY, fallback));
  }

  @Override
  public synchronized void onApplicationEvent(ContextRefreshedEvent event) {
    if (seeded) {
      return;
    }
    seeded = true;
    // Todo o nada: una carga a medias dejaría lugares, y el próximo arranque ya no la completaría.
    transaction.executeWithoutResult(status -> {
      if (placeRepository.count() == 0) {
        seed();
      }
    });
  }

  private void seed() {
    Map<String, User> people = plansRequested() ? savePeople() : Map.of();
    int plans = 0;
    for (City city : City.values()) {
      SampleCity sample = SampleCity.of(city);
      Map<String, Place> places = savePlaces(city, sample.places());
      if (!people.isEmpty()) {
        savePlans(city, sample.plans(), places, people);
        plans += sample.plans().size();
      }
    }
    // Al final: publicar avisa a los seguidores, y nadie quiere empezar con cuarenta avisos.
    saveFollows(people);
    if (LOGGER.isLoggable(Level.INFO)) {
      LOGGER.info(
        "Sample data loaded: " + placeRepository.count() + " places, " + plans + " plans"
      );
    }
  }

  private Map<String, User> savePeople() {
    Map<String, User> people = new HashMap<>();
    for (Person person : PEOPLE) {
      // Vaciar el catálogo no borra a la gente de la carga anterior.
      if (userRepository.findByEmail(person.email()).isEmpty()) {
        // Nadie entra con estas cuentas: la contraseña no se guarda en ningún lado.
        userService.create(
          person.email(),
          UUID.randomUUID().toString(),
          "USER",
          person.firstName(),
          person.lastName()
        );
      }
      people.put(person.id(), userRepository.findByEmail(person.email()).orElseThrow());
    }
    return people;
  }

  private Map<String, Place> savePlaces(City city, List<SamplePlace> samples) {
    Map<String, Place> places = new HashMap<>();
    for (SamplePlace sample : samples) {
      Place place = sample.toPlace(city);
      placeRepository.save(place);
      places.put(sample.id(), place);
    }
    return places;
  }

  private void savePlans(
    City city,
    List<SamplePlan> samples,
    Map<String, Place> places,
    Map<String, User> people
  ) {
    LocalDate soon = city.today(clock).plusDays(DAYS_AHEAD);
    for (int i = 0; i < samples.size(); i++) {
      SamplePlan sample = samples.get(i);
      LocalDate date = soon.with(TemporalAdjusters.nextOrSame(sample.weekday())).plusWeeks(i);
      Plan plan = toPlan(sample, city, date, places);
      List<User> members = sample.people().stream().map(people::get).toList();
      List<User> guests = members.stream().skip(1).toList();
      plan.getParticipants().addAll(guests);
      Plan saved = members.isEmpty()
        ? planService.createAdminPlan(plan)
        : planService.createPlan(plan, members.get(0).getEmail());
      for (int rater = 0; rater < sample.ratings().size(); rater++) {
        planRatingRepository.save(
          new PlanRating(saved, guests.get(rater), sample.ratings().get(rater))
        );
      }
    }
  }

  private static Plan toPlan(
    SamplePlan sample,
    City city,
    LocalDate date,
    Map<String, Place> places
  ) {
    Plan plan = new Plan();
    plan.setName(sample.name().es());
    plan.setDescription(sample.description().es());
    plan.translate(sample.name().en(), sample.description().en());
    plan.setCity(city);
    plan.setEventDate(date);
    plan.setEventTime(LocalTime.parse(sample.startTime()));
    plan.setTransportMode(sample.transportMode());
    plan.setIsPublic(true);
    int order = 1;
    for (String stop : sample.stops()) {
      PlanPlace entry = new PlanPlace();
      entry.setPlace(places.get(stop));
      entry.setSortOrder(order);
      plan.addPlanPlace(entry);
      order++;
    }
    return plan;
  }

  private void saveFollows(Map<String, User> people) {
    if (people.isEmpty()) {
      return;
    }
    for (int i = 0; i < PEOPLE.size(); i++) {
      for (int distance : FOLLOWED) {
        User follower = people.get(PEOPLE.get(i).id());
        User followed = people.get(PEOPLE.get((i + distance) % PEOPLE.size()).id());
        if (!followRepository.existsByFollowerIdAndFollowedId(follower.getId(), followed.getId())) {
          followRepository.save(new Follow(follower, followed));
        }
      }
    }
  }
}
