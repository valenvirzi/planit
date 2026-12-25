package com.valhalla.e2e;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.is;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.microsoft.playwright.CDPSession;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.BoundingBox;

/**
 * Dedos de verdad sobre un mapa en medio de una pagina ({@code lib/map-gestures.js}). Los toques
 * entran por CDP y no como eventos sinteticos: asi el navegador decide quien se queda con el gesto,
 * con sus reglas de scroll.
 */
final class MapTouch {

  private final Page page;
  private final String map;
  private final CDPSession hand;

  MapTouch(Page page, String mapSelector) {
    this.page = page;
    this.map = mapSelector;
    this.hand = page.context().newCDPSession(page);
  }

  void assertOneFingerScrollsThePageAndTwoMoveTheMap() {
    page.waitForSelector(map + " .leaflet-marker-icon");

    BoundingBox box = centerTheMap();
    double x = box.x + box.width / 2;
    double y = box.y + box.height / 2;
    double scrollBefore = scrollY();
    double pinBefore = pinInsideTheMap();
    touch("touchStart", x, y);
    for (int step = 1; step <= 10; step++) {
      touch("touchMove", x, y + step * 12);
    }
    touch("touchEnd");
    awaitScrollEnd();
    assertThat("un dedo desplaza la pagina", scrollBefore - scrollY(), greaterThan(60.0));
    assertThat("un dedo no mueve el mapa", pinInsideTheMap(), is(pinBefore));

    box = centerTheMap();
    x = box.x + box.width / 2;
    y = box.y + box.height / 2;
    scrollBefore = scrollY();
    page.evaluate(
      "() => { window.scrolls = [];" +
      " document.addEventListener('touchmove', (event) => window.scrolls.push(" +
      " `${event.touches.length} dedos, y ${window.scrollY}, cancelable ${event.cancelable}`)); }"
    );
    touch("touchStart", x - 40, y, x + 40, y);
    for (int step = 1; step <= 10; step++) {
      touch("touchMove", x - 40, y + step * 6, x + 40, y + step * 6);
      awaitFrames(2);
    }
    touch("touchEnd");
    awaitScrollEnd();
    assertThat("dos dedos mueven el mapa", pinInsideTheMap(), greaterThan(pinBefore + 30));
    assertThat(
      "dos dedos no desplazan la pagina: " + page.evaluate("() => window.scrolls.join(' | ')"),
      scrollY(),
      is(scrollBefore)
    );
  }

  private BoundingBox centerTheMap() {
    page
      .locator(map)
      .evaluate("map => map.scrollIntoView({ block: 'center', behavior: 'instant' })");
    awaitScrollEnd();
    return page.locator(map).boundingBox();
  }

  private double scrollY() {
    return ((Number) page.evaluate("() => window.scrollY")).doubleValue();
  }

  /** Al soltar el dedo el navegador puede seguir desplazando la pagina unos cuadros mas. */
  private void awaitScrollEnd() {
    page.evaluate(
      "() => new Promise((done) => { let last = window.scrollY; let still = 0;" +
      " const check = () => { still = window.scrollY === last ? still + 1 : 0; last = window.scrollY;" +
      " if (still >= 15) done(); else requestAnimationFrame(check); };" +
      " requestAnimationFrame(check); })"
    );
  }

  private void awaitFrames(int frames) {
    page.evaluate(
      "frames => new Promise((done) => { const next = (left) =>" +
      " left ? requestAnimationFrame(() => next(left - 1)) : done(); next(frames); })",
      frames
    );
  }

  /**
   * Alto del primer pin dentro del mapa: cambia si se mueve el mapa, no si se desplaza la pagina.
   * Los dos bordes se leen juntos.
   */
  private double pinInsideTheMap() {
    Object offset = page.evaluate(
      "map => { const top = (selector) => document.querySelector(selector).getBoundingClientRect().top;" +
      " return Math.round(top(map + ' .leaflet-marker-icon') - top(map)); }",
      map
    );
    return ((Number) offset).doubleValue();
  }

  /** Un toque, con un punto (x, y) por dedo. */
  private void touch(String type, double... coordinates) {
    JsonArray points = new JsonArray();
    for (int finger = 0; finger < coordinates.length / 2; finger++) {
      JsonObject point = new JsonObject();
      point.addProperty("x", coordinates[2 * finger]);
      point.addProperty("y", coordinates[2 * finger + 1]);
      point.addProperty("id", finger);
      points.add(point);
    }
    JsonObject event = new JsonObject();
    event.addProperty("type", type);
    event.add("touchPoints", points);
    hand.send("Input.dispatchTouchEvent", event);
  }
}
