# [PLC] Explorar Lugares + Ficha

> Trello: https://trello.com/c/mPp6mZml/3-plc-explorar-lugares-ficha
> **Note:** This is an SDD proposal. Implementation may change based on team decisions.

## Objetivo

El sistema muestra un mapa interactivo de Buenos Aires con markers por cada lugar. Sidebar sincronizada. Filtros por categoria. Ficha de lugar completa con imagen, descripcion, direccion y mapa embebido.

## Pre-requisitos

- [LOG] completed (Spring Security configured)
- Leaflet.js loaded (CDN)
- Vue.js loaded (CDN)

## Criterios de Aceptacion

| # | Criterio |
|---|----------|
| AC-01 | El mapa carga centrado en Buenos Aires con tiles de OpenStreetMap |
| AC-02 | Todos los lugares se muestran como markers en el mapa |
| AC-03 | Cada marker tiene un color segun su categoria |
| AC-04 | Al hacer click en un marker se muestra un popup con nombre, categoria y los links "Cómo llegar" y "Ver ficha", y los detalles del lugar (nombre, categoria, direccion, horarios, descripcion, imagen) se muestran en el panel lateral de `/explore` sin navegar. Los horarios se leen en palabras ("Lun a vie 08:00 a 20:00"); un formato que no se reconoce se muestra tal cual |
| AC-05 | La sidebar muestra las cards de lugares sincronizadas con el mapa |
| AC-06 | Filtrar por categoria actualiza los markers y la sidebar |
| AC-07 | Buscar por nombre, dirección o categoría (sin distinguir acentos ni mayúsculas, todas las palabras) filtra los markers y la sidebar |
| AC-08 | Al hacer click en una card de la sidebar, el mapa centra en ese lugar |
| AC-11 | El seeder carga 10 lugares de Buenos Aires al iniciar la app |
| AC-12 | El endpoint GET /api/places retorna todos los lugares en JSON |
| AC-13 | El endpoint GET /api/places?category=X filtra por categoria |
| AC-14 | GET /places retorna la vista con la lista de lugares |
| AC-15 | El detalle de un lugar recibe el foco en su titulo al abrirse, desde una card o un marker, con mouse o teclado. Escape o la cruz lo cierran y devuelven el foco a donde estaba. Con el menu, un dialogo o el wizard abiertos, Escape cierra solo esa capa; si el detalle tapa al wizard, cierra el detalle. Con el foco en el mapa y un globo abierto, el primer Escape cierra solo el globo |
| AC-16 | Los botones de zoom y el credito de OpenStreetMap quedan a la vista: encima de la barra de pestañas en celular y sin paneles que los tapen. Entre 768 y 1279px el detalle ocupa el lugar del panel Planes; desde 1280px va a la derecha. "Crear un plan" desde el detalle deja a la vista el formulario con el foco en el nombre: debajo de 1280px cierra el detalle, y en celular pasa a la pestaña Planes |
| AC-17 | La ficha publica `/places/{id}` tiene nombre, categoria, direccion, foto, descripcion, mapa y los planes publicos que vienen con ese lugar. Su accion principal es "Sumar a un plan"; "Compartir" y "Ver más lugares" (a `/explore`) la acompañan. Un id que no existe responde 404 con "No encontramos este lugar" |
| AC-18 | "Sumar a un plan" abre `/explore?place={id}` con el detalle de ese lugar ya abierto, el foco en su titulo y el selector de plan a mano (05-APL-FE AC-01), en celular y en desktop. Sin sesion pasa por el login, o por el registro, y vuelve ahi. Cerrar el detalle lleva el foco a su pin y saca `place` de la URL; Atras vuelve a la ficha. Un id que no existe deja el explorador como siempre y avisa "No encontramos ese lugar. Puede que ya no esté en PlanIt." |
| AC-19 | "Cómo llegar" abre Google Maps con el mismo destino en la ficha, el explorador, el detalle del plan y la vista publica: nombre y direccion. Sin direccion usa las coordenadas; sin ninguna de las dos no hay link |
| AC-20 | `/explore?create` abre la creacion de un plan apenas carga: el formulario a la vista, en celular en la pestaña Planes, y el foco en el nombre (en pantallas tactiles, en el paso). Es el destino de "Crear plan" en el feed, en su estado vacio, en "Mis planes" y, sin sesion, en el panel Planes. Sin sesion pasa por el login, o por el registro, y vuelve ahi. Recargar conserva el formulario y lo que se habia cargado (05-APL-FE, AC-18); cerrarlo saca `create` de la URL y Atras vuelve a la pagina anterior. Con `place` el lugar se muestra al lado desde 1280px, sin tomar el foco; debajo de ese ancho, o si no existe, solo se ve el formulario. `/explore` sin `create` no cambia |
| AC-21 | En todo mapa del sitio el pin de un lugar se llama como el lugar, Enter y Espacio abren su globo, y Escape lo cierra y deja el foco en el pin. Si el globo se cierra con el foco adentro, el foco tambien vuelve al pin. Los textos propios de Leaflet estan en español |
| AC-22 | En la ficha, con pantalla tactil, un dedo sobre el mapa desplaza la pagina y dos lo mueven; un texto debajo lo dice. Con mouse no cambia nada |
| AC-23 | Sobre cualquier parte del mapa, en claro y en oscuro y sin recargar al cambiar de tema, el credito llega a 4.5:1 y el foco de pines, zoom, cruz del globo, links del credito y mapa a 3:1. La cruz del globo se lee a 3:1 o mas sobre su tarjeta en los dos temas, tambien con el mouse encima |
| AC-24 | Sin JavaScript, `/explore` muestra su titulo, dice "El mapa necesita JavaScript." y linkea a "Ver planes públicos" (`/for-you`). Con JavaScript no cambia nada: hay un solo `h1` |

## Escenarios de Test

### Tests Unitarios (`presentation/place/PlaceControllerTest.java`)

| # | Test | AC que cubre |
|---|------|-------------|
| U-01 | `listPlaces()` sin argumentos retorna la vista de explorar | AC-14 |
| U-02 | `listPlaces()` no pone `places` ni `categories` en el modelo: el listado lo pide el JS a `/api/places` | AC-14 |
| U-03 | `listPlaces()` arma `defaultPlanSettings` y `today` para el panel de alta de plan | AC-14 |
| U-12 | `createPlan()` con sesion devuelve la vista de explorar | AC-20 |
| U-13 | `createPlan()` sin sesion redirige al login con la vuelta a `/explore?create` | AC-20 |
| U-14 | `createPlan()` conserva `place` en la vuelta solo si es un id | AC-20 |

### Tests Unitarios (`presentation/place/DirectionsTest.java`)

| # | Test | AC que cubre |
|---|------|-------------|
| U-11 | El destino es nombre y direccion, con comillas, `&` y `#` escapados; sin direccion, las coordenadas; sin nada, ninguno | AC-19 |

### Tests Unitarios (`domain/place/PlaceServiceImplTest.java`)

| # | Test | AC que cubre |
|---|------|-------------|
| U-06 | `getAllPlaces()` retorna todos los lugares | AC-02 |
| U-07 | `getPlacesByCategory()` retorna filtrados | AC-06 |
| U-08 | `searchPlaces()` retorna por nombre | AC-07 |
| U-09 | `getPlaceById()` con id existente retorna el lugar | AC-04 |
| U-10 | `getPlaceById()` con id inexistente retorna empty | AC-04 |

### Tests de Integracion (`integration/PlaceControllerTest.java`)

| # | Test | AC que cubre |
|---|------|-------------|
| I-01 | `GET /places` retorna 200, la vista y ningun catalogo en el modelo | AC-14 |
| I-02 | `GET /places?category=RESTAURANT` retorna 200: el filtro por categoria es del cliente | AC-06 |
| I-03 | `GET /places?search=Don` retorna 200: la busqueda por nombre es del cliente | AC-07 |

### Tests de Integracion (`integration/PlaceShareIntegrationTest.java`)

| # | Test | AC que cubre |
|---|------|-------------|
| I-12 | La ficha linkea a Google Maps con nombre y direccion, con coordenadas si no hay direccion, y sin link si no hay ninguna | AC-19 |
| I-13 | "Sumar a un plan" va a `/explore?place={id}` con sesion y al login con esa vuelta sin ella | AC-17, AC-18 |
| I-14 | Un lugar que no existe responde 404 con su titulo | AC-17 |
| I-15 | `GET /explore?create` sin sesion redirige al login con la vuelta; con sesion, y con un `place` cualquiera, responde 200 | AC-20 |
| I-16 | Sin sesion, "Crear plan" del panel Planes linkea al login con la vuelta a la creacion | AC-20 |

### Tests de Integracion (`integration/PlaceRestControllerTest.java`)

| # | Test | AC que cubre |
|---|------|-------------|
| I-06 | `GET /api/places` retorna 200 y JSON array | AC-12 |
| I-07 | `GET /api/places?category=RESTAURANT` retorna filtrados | AC-13 |
| I-08 | `GET /api/places?search=Don` retorna filtrados | AC-13 |

### Tests de Integracion (`infrastructure/PlaceRepositoryTest.java`)

| # | Test | AC que cubre |
|---|------|-------------|
| I-09 | `findAll()` retorna todos los lugares del seeder | AC-11 |
| I-10 | `findByCategory()` retorna solo los de esa categoria | AC-11 |
| I-11 | `findByNameContainingIgnoreCase()` retorna por nombre parcial | AC-11 |

### E2E (minimos)

| # | Test | Flujo | AC que cubre |
|---|------|-------|-------------|
| E-01 | `PlacesViewE2E` | Ir a /places, verificar mapa y markers, filtrar por categoria | AC-01, AC-02, AC-03, AC-06 |
| E-02 | `PlacesViewE2E.shouldShowDetailsFromMarkerWithoutLeavingPlacesPage` | Click en marker: popup con sus dos links, panel lateral con los detalles, la URL no cambia | AC-04 |
| E-03 | `PlacesViewE2E.shouldCenterSelectedCardAndShowClosablePlaceDetails` | Click en card: el mapa centra y el panel muestra imagen, direccion y descripcion | AC-04, AC-08 |
| E-04 | `PlacesViewE2E.theDetailTakesTheFocusAndEscapeClosesOnlyTheTopLayer` | Con teclado: abrir desde una card y desde un marker, Escape con el menu abierto y sin el, foco de vuelta; con el globo tambien abierto, Escape cierra de a uno | AC-15 |
| E-05 | `PlanPickerE2E.E05_createFromTheDetailShowsTheFormWhenBothShareTheColumn` | Sin planes, "Crear un plan" desde el detalle a 1024 y a 390: el detalle se cierra y el campo del nombre queda a la vista con el foco | AC-16 |
| E-06 | `PlaceShareE2E.addingThePlaceSurvivesTheRegistrationAndOpensItInExplore` | En un telefono y sin cuenta: ficha, "Sumar a un plan", registro y el lugar abierto en `/explore` | AC-18 |
| E-07 | `PlaceShareE2E.theOpenedPlaceClosesIntoItsPinAndGoesBackToTheSheet` | Con sesion: se agrega al plan, Escape lleva el foco al pin y limpia la URL, Atras vuelve a la ficha | AC-18 |
| E-08 | `PlaceShareE2E.anUnknownPlaceLeavesTheExplorerUsable` | Un id que no existe y uno que no es un id: aviso y explorador entero | AC-18 |
| E-09 | `PlacesViewE2E.shouldShowTheOpeningHoursInWords` | Los horarios guardados con el formato de OpenStreetMap se leen en palabras | AC-04 |
| E-10 | `CreatePlanLinkE2E.fromTheFeedTheFormTakesTheFocusAndCancelStaysInExplore` | Del feed con teclado al nombre del plan; cancelar limpia la URL y Atras vuelve al feed | AC-20 |
| E-11 | `CreatePlanLinkE2E.reloadingKeepsTheFormAndWhatWasTyped` | Recargar vuelve a mostrar el formulario, con lo que se habia cargado | AC-20 |
| E-12 | `CreatePlanLinkE2E.aNewAccountLandsOnTheFormOnAPhone` | En un telefono de 320px y sin cuenta: feed, registro y el formulario a la vista | AC-20 |
| E-13 | `CreatePlanLinkE2E.aPlaceInTheUrlNeverTakesTheFocusFromTheForm` | Con un lugar, con uno que no existe y a 1024px | AC-20 |
| E-14 | `PlaceShareE2E.thePinIsNamedAndItsPopupWorksWithTheKeyboard` | El pin de la ficha por su nombre: Enter, Espacio (tambien despues de arrastrar el mapa), Escape y la cruz del globo, con el foco de vuelta; en oscuro, el color de la cruz con y sin el mouse encima | AC-21, AC-23 |
| E-15 | `PlaceShareE2E.oneFingerOverTheMapScrollsThePageAndTwoMoveTheMap` | A 320px y con el dedo: uno desplaza la pagina, dos mueven el mapa, y el aviso a la vista | AC-22 |
| E-17 | `PlacesViewE2E.shouldExplainItselfWithoutJavaScript` | Con JavaScript, un solo titulo y ningun aviso; sin JavaScript, el titulo, el aviso y el link que lleva al feed | AC-24 |
| E-16 | `ExploreDarkContrastE2E.theMapCreditAndTheFocusRingReadInBothThemes` | Credito y anillo de foco contra agua, tierra y parques, cambiando el tema sin recargar | AC-23 |

## Notas / decisiones de diseño

- **En `/explore` el lugar se lee en un panel lateral, no en otra pagina.** Los detalles van en un
  `<aside aria-label="Detalle de ...">` dentro de la misma pagina: el mapa es la pantalla de
  exploracion, y salir de ella pierde el filtro, la posicion del mapa y el scroll de la sidebar.
- **La ficha `/places/{id}` es para compartir.** Se abre sin sesion desde un link y su siguiente
  paso es volver al explorador con ese lugar abierto (AC-18): el selector de plan vive en un solo
  lado.
- **`?create` vive en la URL solo mientras el formulario esta abierto** (AC-20): recargar lo vuelve
  a mostrar y cerrarlo deja `/explore`. Es el unico parametro que pide sesion, porque crear la pide.
  Al cargar en una pantalla tactil el foco va al paso y no al campo, para no abrir el teclado sobre
  una pagina que todavia no se leyo; es la regla de `autofocus` del layout.
- **El destino de "Cómo llegar" sale del texto y no de la coordenada**, que en un
  lugar cargado a mano puede estar corrida; el nombre desambigua direcciones vagas. La regla esta una vez por
  lenguaje: `Directions` en las plantillas del servidor y `directionsUrl` (`lib/places-map.js`) en
  el navegador.
- **Trello**: el check `PLC-010` de la card PLC figura COMPLETE por un archivo que no existe.
  Queda obsoleto — el trabajo real es el panel lateral, no un template de detalle.
- **El servidor no filtra ni lista**: `PlaceController.listPlaces` no consulta el catalogo. Arma
  `defaultPlanSettings` y `today` (los usa el panel de alta de plan) y devuelve el template; los
  lugares, el filtro por categoria y la busqueda los resuelve `pages/places/list.html` contra
  `/api/places`. El `?category=`/`?search=` de la URL sigue entrando sin error, pero el servidor
  lo ignora. Antes habia una lectura completa de la tabla `places` por visita cuyo resultado
  ningun template leia.

## Referencia de Implementacion

> Los pasos a continuación son guía de implementación, no reemplazan los acceptance criteria de arriba.

### 1. Create Place entity

File: `src/main/java/com/valhalla/domain/place/Place.java`

```java
package com.valhalla.domain.place;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;

@Entity
@Table(name = "places")
public class Place {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank(message = "Name is required")
    @Column(nullable = false)
    private String name;

    @Column(columnDefinition = "TEXT")
    private String description;

    @NotBlank(message = "Category is required")
    @Column(nullable = false)
    private String category;

    private String address;

    @Column(name = "image_url")
    private String imageUrl;

    private Double latitude;
    private Double longitude;

    // Getters and setters
}
```

### 2. Create PlaceRepository

File: `src/main/java/com/valhalla/domain/place/PlaceRepository.java`

```java
package com.valhalla.domain.place;

import java.util.List;
import java.util.Optional;

public interface PlaceRepository {
    List<Place> findAll();
    Optional<Place> findById(Long id);
    List<Place> findByCategory(String category);
    List<Place> findByNameContainingIgnoreCase(String name);
}
```

### 3. Create PlaceService

File: `src/main/java/com/valhalla/domain/place/PlaceService.java`

```java
package com.valhalla.domain.place;

import java.util.List;
import java.util.Optional;

public interface PlaceService {
    List<Place> getAllPlaces();
    Optional<Place> getPlaceById(Long id);
    List<Place> getPlacesByCategory(String category);
    List<Place> searchPlaces(String query);
}
```

File: `src/main/java/com/valhalla/domain/place/PlaceServiceImpl.java`

```java
package com.valhalla.domain.place;

import java.util.List;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class PlaceServiceImpl implements PlaceService {

    private final PlaceRepository placeRepository;

    @Autowired
    public PlaceServiceImpl(PlaceRepository placeRepository) {
        this.placeRepository = placeRepository;
    }

    @Override
    public List<Place> getAllPlaces() {
        return placeRepository.findAll();
    }

    @Override
    public Optional<Place> getPlaceById(Long id) {
        return placeRepository.findById(id);
    }

    @Override
    public List<Place> getPlacesByCategory(String category) {
        return placeRepository.findByCategory(category);
    }

    @Override
    public List<Place> searchPlaces(String query) {
        return placeRepository.findByNameContainingIgnoreCase(query);
    }
}
```

### 4. Create JPA Repository

File: `src/main/java/com/valhalla/infrastructure/place/JpaPlaceRepository.java`

```java
package com.valhalla.infrastructure.place;

import com.valhalla.domain.place.Place;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface JpaPlaceRepository extends JpaRepository<Place, Long> {
    List<Place> findByCategory(String category);
    List<Place> findByNameContainingIgnoreCase(String name);
}
```

### 5. Create PlaceRepositoryImpl

File: `src/main/java/com/valhalla/infrastructure/place/PlaceRepositoryImpl.java`

```java
package com.valhalla.infrastructure.place;

import com.valhalla.domain.place.Place;
import com.valhalla.domain.place.PlaceRepository;
import java.util.List;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;

@Repository
public class PlaceRepositoryImpl implements PlaceRepository {

    private final JpaPlaceRepository jpaPlaceRepository;

    @Autowired
    public PlaceRepositoryImpl(JpaPlaceRepository jpaPlaceRepository) {
        this.jpaPlaceRepository = jpaPlaceRepository;
    }

    @Override
    public List<Place> findAll() {
        return jpaPlaceRepository.findAll();
    }

    @Override
    public Optional<Place> findById(Long id) {
        return jpaPlaceRepository.findById(id);
    }

    @Override
    public List<Place> findByCategory(String category) {
        return jpaPlaceRepository.findByCategory(category);
    }

    @Override
    public List<Place> findByNameContainingIgnoreCase(String name) {
        return jpaPlaceRepository.findByNameContainingIgnoreCase(name);
    }
}
```

### 6. Create PlaceController

File: `src/main/java/com/valhalla/presentation/place/PlaceController.java`

```java
package com.valhalla.presentation.place;

import com.valhalla.domain.place.Place;
import com.valhalla.domain.place.PlaceService;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.ModelMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

@Controller
@RequestMapping("/places")
public class PlaceController {

    private final PlaceService placeService;

    @Autowired
    public PlaceController(PlaceService placeService) {
        this.placeService = placeService;
    }

    @GetMapping
    public ModelAndView listPlaces(
        @RequestParam(required = false) String category,
        @RequestParam(required = false) String search
    ) {
        Map<String, Object> model = new ModelMap();
        List<Place> places;

        if (category != null && !category.isEmpty()) {
            places = placeService.getPlacesByCategory(category);
        } else if (search != null && !search.isEmpty()) {
            places = placeService.searchPlaces(search);
        } else {
            places = placeService.getAllPlaces();
        }

        model.put("places", places);
        return new ModelAndView("pages/places/list", model);
    }

    @GetMapping("/{id}")
    public ModelAndView placeDetail(@PathVariable Long id) {
        Map<String, Object> model = new ModelMap();
        placeService.getPlaceById(id).ifPresent(place -> model.put("place", place));
        return new ModelAndView("pages/places/detail", model);
    }
}
```

### 7. Create Place REST endpoint

File: `src/main/java/com/valhalla/presentation/place/PlaceRestController.java`

```java
package com.valhalla.presentation.place;

import com.valhalla.domain.place.Place;
import com.valhalla.domain.place.PlaceService;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/places")
public class PlaceRestController {

    private final PlaceService placeService;

    @Autowired
    public PlaceRestController(PlaceService placeService) {
        this.placeService = placeService;
    }

    @GetMapping
    public List<Place> listPlaces(
        @RequestParam(required = false) String category,
        @RequestParam(required = false) String search
    ) {
        if (category != null && !category.isEmpty()) {
            return placeService.getPlacesByCategory(category);
        } else if (search != null && !search.isEmpty()) {
            return placeService.searchPlaces(search);
        }
        return placeService.getAllPlaces();
    }
}
```

### 8. Create Seeder

File: `src/main/java/com/valhalla/infrastructure/PlaceDataSeeder.java`

```java
package com.valhalla.infrastructure;

import com.valhalla.domain.place.Place;
import com.valhalla.domain.place.PlaceRepository;
import java.util.logging.Logger;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationListener;
import org.springframework.context.event.ContextRefreshedEvent;
import org.springframework.stereotype.Component;

@Component
public class PlaceDataSeeder implements ApplicationListener<ContextRefreshedEvent> {

    private static final Logger LOGGER = Logger.getLogger(PlaceDataSeeder.class.getName());
    private final PlaceRepository placeRepository;
    private boolean seeded = false;

    @Autowired
    public PlaceDataSeeder(PlaceRepository placeRepository) {
        this.placeRepository = placeRepository;
    }

    @Override
    public synchronized void onApplicationEvent(ContextRefreshedEvent event) {
        if (seeded || placeRepository.count() > 0) return;
        seeded = true;
        savePlace("El Sanjuanino", "Classic porteno empanadas and northern food",
            "RESTAURANT", "Posadas 1515", -34.58727, -58.38739);
        savePlace("La Viruta", "Tango milonga and dance school in Palermo",
            "NIGHTLIFE", "Armenia 1366", -34.59163, -58.43087);
        savePlace("MALBA", "Museum of Latin American Art of Buenos Aires",
            "MUSEUM", "Av. Figueroa Alcorta 3415", -34.57688, -58.40339);
        savePlace("Plaza Serrano", "Plaza with artisan market on Sundays",
            "SHOPPING", "Serrano y Honduras, Palermo", -34.58876, -58.43017);
        savePlace("Cafe Tortoni", "Oldest cafe in Buenos Aires (1858)",
            "CAFE", "Av. de Mayo 825", -34.60869, -58.37811);
        savePlace("Parque Tres de Febrero", "Large park with lakes and green areas",
            "PARK", "Av. Iraola y Av. Pedro Montt, Palermo", -34.57292, -58.4157);
        savePlace("El Ateneo Grand Splendid", "Bookstore in a former theater",
            "CULTURE", "Av. Santa Fe 1860", -34.59598, -58.39426);
        savePlace("Cerveceria General San Martin", "Craft brewery with live shows",
            "BAR", "Av. Corrientes 1475", -34.60395, -58.38755);
        savePlace("Planetario Galileo Galilei", "Planetarium in Parque Tres de Febrero",
            "CULTURE", "Av. Sarmiento y Belisario Roldán", -34.56965, -58.41172);
        savePlace("Parrilla Don Julio", "Internationally award-winning grill",
            "RESTAURANT", "Guatemala 4699", -34.58632, -58.42433);
        LOGGER.info("Place seed data loaded");
    }

    private void savePlace(String name, String description, String category,
                           String address, double lat, double lng) {
        Place place = new Place();
        place.setName(name);
        place.setDescription(description);
        place.setCategory(category);
        place.setAddress(address);
        place.setLatitude(lat);
        place.setLongitude(lng);
        placeRepository.save(place);
    }
}
```

### 9. Create list template with Vue.js + Leaflet

File: `src/main/webapp/WEB-INF/templates/pages/places/list.html`

```html
<!DOCTYPE html>
<html xmlns:th="http://www.thymeleaf.org">
<head>
    <meta charset="UTF-8">
    <title>Explore Places</title>
    <script src="https://cdn.tailwindcss.com"></script>
    <script src="https://unpkg.com/vue@3/dist/vue.global.js"></script>
    <link rel="stylesheet" href="https://unpkg.com/leaflet@1.9.4/dist/leaflet.css" />
    <script src="https://unpkg.com/leaflet@1.9.4/dist/leaflet.js"></script>
</head>
<body class="bg-gray-100">
    <div th:replace="~{fragments/header :: header}"></div>

    <div id="app" class="flex h-[calc(100vh-64px)]">
        <aside class="w-96 overflow-y-auto bg-white border-r">
            <div class="p-4">
                <h2 class="text-xl font-bold mb-4">Places</h2>

                <div class="space-y-2 mb-4">
                    <select v-model="selectedCategory" @change="filterPlaces"
                            class="w-full px-3 py-2 border rounded focus:outline-none focus:border-blue-500">
                        <option value="">All categories</option>
                        <option value="RESTAURANT">Restaurant</option>
                        <option value="BAR">Bar</option>
                        <option value="CAFE">Cafe</option>
                        <option value="MUSEUM">Museum</option>
                        <option value="PARK">Park</option>
                        <option value="SHOPPING">Shopping</option>
                        <option value="NIGHTLIFE">Nightlife</option>
                        <option value="CULTURE">Culture</option>
                    </select>

                    <input v-model="searchQuery" @input="filterPlaces" type="text"
                           placeholder="Search..."
                           class="w-full px-3 py-2 border rounded focus:outline-none focus:border-blue-500">
                </div>

                <div class="space-y-2">
                    <div v-for="place in filteredPlaces" :key="place.id"
                         @click="focusPlace(place)"
                         class="p-3 border rounded cursor-pointer hover:bg-gray-50">
                        <h3 class="font-medium">{{ place.name }}</h3>
                        <span class="inline-block px-2 py-0.5 text-xs text-white bg-blue-500 rounded">
                            {{ place.category }}
                        </span>
                        <p class="text-sm text-gray-600 mt-1">{{ place.description }}</p>
                        <a :href="'/places/' + place.id" class="text-blue-500 text-sm hover:underline">
                            View details
                        </a>
                    </div>
                </div>
            </div>
        </aside>

        <div id="map" class="flex-1"></div>
    </div>

    <script>
        const { createApp, ref, onMounted, computed } = Vue;

        createApp({
            setup() {
                const places = ref([]);
                const selectedCategory = ref('');
                const searchQuery = ref('');
                let map = null;
                let markers = [];

                const categoryColors = {
                    'RESTAURANT': '#e74c3c',
                    'BAR': '#9b59b6',
                    'CAFE': '#e67e22',
                    'MUSEUM': '#3498db',
                    'PARK': '#2ecc71',
                    'SHOPPING': '#f39c12',
                    'NIGHTLIFE': '#1abc9c',
                    'CULTURE': '#34495e'
                };

                const filteredPlaces = computed(() => {
                    return places.value;
                });

                onMounted(async () => {
                    map = L.map('map').setView([-34.6037, -58.3816], 13);
                    L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
                        attribution: '&copy; OpenStreetMap contributors'
                    }).addTo(map);

                    const response = await fetch('/api/places');
                    places.value = await response.json();
                    addMarkers();
                });

                function addMarkers() {
                    markers.forEach(m => map.removeLayer(m));
                    markers = [];

                    places.value.forEach(place => {
                        if (place.latitude && place.longitude) {
                            const color = categoryColors[place.category] || '#3498db';
                            const marker = L.circleMarker([place.latitude, place.longitude], {
                                radius: 8, fillColor: color, color: '#fff',
                                weight: 2, fillOpacity: 0.8
                            }).addTo(map);

                            marker.bindPopup(
                                '<strong>' + place.name + '</strong><br>' + place.category + '<br>' +
                                '<a href="/places/' + place.id + '">View details</a>'
                            );
                            marker.placeData = place;
                            markers.push(marker);
                        }
                    });
                }

                async function filterPlaces() {
                    let url = '/api/places?';
                    if (selectedCategory.value) url += 'category=' + selectedCategory.value + '&';
                    if (searchQuery.value) url += 'search=' + searchQuery.value;

                    const response = await fetch(url);
                    places.value = await response.json();
                    addMarkers();
                }

                function focusPlace(place) {
                    if (place.latitude && place.longitude) {
                        map.setView([place.latitude, place.longitude], 16);
                    }
                }

                return { places, selectedCategory, searchQuery, filteredPlaces,
                         filterPlaces, focusPlace };
            }
        }).mount('#app');
    </script>
</body>
</html>
```

## Archivos a crear

| File | Action |
|------|--------|
| `domain/place/Place.java` | Create (with @NotBlank validation) |
| `domain/place/PlaceRepository.java` | Create |
| `domain/place/PlaceService.java` | Create |
| `domain/place/PlaceServiceImpl.java` | Create |
| `infrastructure/place/JpaPlaceRepository.java` | Create |
| `infrastructure/place/PlaceRepositoryImpl.java` | Create |
| `presentation/place/PlaceController.java` | Create |
| `presentation/place/PlaceRestController.java` | Create |
| `infrastructure/PlaceDataSeeder.java` | Create |
| `templates/pages/places/list.html` | Create (con panel lateral de detalles del lugar) |
