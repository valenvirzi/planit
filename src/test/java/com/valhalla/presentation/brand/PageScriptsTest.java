package com.valhalla.presentation.brand;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.not;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Qué scripts pide cada página, leído de los templates y de los {@code import} de los módulos: cada
 * una baja lo que usa y nada más. Sin navegador, así una lista desactualizada se nota enseguida.
 */
public class PageScriptsTest {

  private static final Path WEBAPP = Path.of("src/main/webapp");
  private static final Path TEMPLATES = WEBAPP.resolve("WEB-INF/templates");
  private static final Path SCRIPTS = WEBAPP.resolve("resources/core/js");
  private static final Path LAYOUT = TEMPLATES.resolve("layouts/base.html");
  private static final String VUE = "vue.global.prod.js";

  private static final Pattern SCRIPT = Pattern.compile("(?s)<script\\b([^>]*)>(.*?)</script>");
  private static final Pattern SCRIPT_ADDRESS = Pattern.compile("src=\"@\\{/js/([^}]+)\\}\"");
  private static final Pattern IMPORT = Pattern.compile(
    "(?m)^(?:import\\s+|import [^;]*?from |\\} from )'(\\.[^']+)'"
  );

  @Test
  void onlyThePagesThatMountAnAppLoadVueAndTheyLoadItFirst() {
    List<String> offenders = new ArrayList<>();
    for (Path page : pages()) {
      String html = withoutComments(read(page));
      int vue = html.indexOf("th:src=\"@{/js/" + VUE + "}\"");
      int firstUse = firstScriptThatReadsVue(html);
      if (firstUse >= 0 && (vue < 0 || vue > firstUse)) {
        offenders.add(page + ": usa Vue y no lo carga antes");
      }
      if (firstUse < 0 && vue >= 0) {
        offenders.add(page + ": carga Vue y no lo usa");
      }
      String markup = SCRIPT.matcher(html).replaceAll("");
      if (firstUse < 0 && (markup.contains("v-cloak") || markup.contains("{{"))) {
        offenders.add(page + ": espera a Vue y ningún script lo usa");
      }
    }
    assertThat(String.join("\n", offenders), offenders, empty());
    assertThat("el layout no lo carga para todas", read(LAYOUT), not(containsString("/js/" + VUE)));
  }

  /**
   * Una dirección escrita a mano se queda sin la versión que {@code @{...}} le pone a las demás: el
   * mismo módulo entraría dos veces a la página, cada uno con su estado.
   */
  @Test
  void everyAddressGoesThroughTheTemplateEngine() {
    Pattern bare = Pattern.compile("(?:src|href)=\"/(?:js|css)/[^\"]*\"|['\"`]/js/[^'\"`]*");
    List<String> offenders = new ArrayList<>();
    for (Path source : sources()) {
      Matcher address = bare.matcher(withoutComments(read(source)));
      while (address.find()) {
        offenders.add(source + ": " + address.group());
      }
    }
    assertThat(String.join("\n", offenders), offenders, empty());
  }

  /** Dónde empieza el primer script de la página que lee {@code Vue}, propio o importado; o -1. */
  private static int firstScriptThatReadsVue(String html) {
    Matcher script = SCRIPT.matcher(html);
    while (script.find()) {
      Matcher address = SCRIPT_ADDRESS.matcher(script.group(1));
      boolean reads = address.find()
        ? !address.group(1).equals(VUE) &&
        !isVendored(address.group(1)) &&
        withImports(address.group(1)).stream().anyMatch(PageScriptsTest::readsVue)
        : mentionsVue(script.group(2));
      if (reads) {
        return script.start();
      }
    }
    return -1;
  }

  private static boolean readsVue(String script) {
    return mentionsVue(read(SCRIPTS.resolve(script)));
  }

  private static boolean mentionsVue(String code) {
    return Pattern
      .compile("\\bVue\\b")
      .matcher(code.replaceAll("(?s)/\\*.*?\\*/", "").replaceAll("(?m)//.*$", ""))
      .find();
  }

  private static boolean isVendored(String script) {
    return Set.of(VUE, "tailwind-browser.js", "lucide.min.js", "leaflet.js").contains(script);
  }

  /** Un script y todos los que trae, los de sus imports incluidos. */
  private static Set<String> withImports(String script) {
    Set<String> found = new TreeSet<>();
    collect(script, found);
    return found;
  }

  private static void collect(String script, Set<String> found) {
    if (!found.add(script)) {
      return;
    }
    Matcher imported = IMPORT.matcher(read(SCRIPTS.resolve(script)));
    while (imported.find()) {
      Path target = Path.of(script).resolveSibling(imported.group(1)).normalize();
      collect(target.toString().replace('\\', '/'), found);
    }
  }

  private static List<Path> pages() {
    return files(TEMPLATES.resolve("pages"), ".html");
  }

  /** Los templates y los scripts propios; los vendorizados quedan afuera. */
  private static List<Path> sources() {
    List<Path> sources = new ArrayList<>(files(TEMPLATES, ".html"));
    for (Path script : files(SCRIPTS, ".js")) {
      if (!isVendored(script.getFileName().toString())) {
        sources.add(script);
      }
    }
    return sources;
  }

  private static List<Path> files(Path directory, String extension) {
    try (Stream<Path> paths = Files.walk(directory)) {
      return paths.filter(path -> path.toString().endsWith(extension)).sorted().toList();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static String withoutComments(String html) {
    return html.replaceAll("(?s)<!--.*?-->", "");
  }

  private static String read(Path path) {
    try {
      return Files.readString(path, StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
