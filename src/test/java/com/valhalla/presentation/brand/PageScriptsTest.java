package com.valhalla.presentation.brand;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.is;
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
    "\\b(?:from|import)\\s*\\(?\\s*['\"](\\.{1,2}/[^'\"]+)['\"]"
  );
  private static final Pattern ENTRY = Pattern.compile(
    "<script[^>]*type=\"module\"[^>]*src=\"@\\{/js/([^}]+)\\}\""
  );
  private static final Pattern PRELOAD = Pattern.compile(
    "<link[^>]*rel=\"modulepreload\"[^>]*href=\"@\\{/js/([^}]+)\\}\""
  );
  private static final Pattern COMPONENT = Pattern.compile("~\\{(components/[\\w-]+)");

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
      if (
        vue >= 0 && html.startsWith("defer", html.indexOf(' ', vue) + 1) && inlineReadsVue(html)
      ) {
        offenders.add(page + ": un script escrito en la página corre antes que Vue con defer");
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
   * Sin la lista, el navegador descubre los imports de a uno: baja un módulo, lo lee y recién ahí
   * pide los que trae. Los que ya anuncia el layout no se repiten en la página.
   */
  @Test
  void everyPageAnnouncesTheModulesItsScriptsImport() {
    Set<String> layoutEntries = modules(ENTRY, List.of(LAYOUT));
    Set<String> layoutImports = importsOf(layoutEntries);
    assertThat("el layout", modules(PRELOAD, List.of(LAYOUT)), is(layoutImports));

    List<String> offenders = new ArrayList<>();
    for (Path page : pages()) {
      List<Path> templates = withComponents(page);
      Set<String> expected = importsOf(modules(ENTRY, templates));
      expected.removeAll(layoutEntries);
      expected.removeAll(layoutImports);
      Set<String> announced = modules(PRELOAD, templates);
      if (!announced.equals(expected)) {
        offenders.add(page + ": anuncia " + announced + " y sus scripts importan " + expected);
      }
    }
    assertThat(String.join("\n", offenders), offenders, empty());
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

  /** Lo que nombran los tags de esos templates, en el orden alfabético de un conjunto. */
  private static Set<String> modules(Pattern tag, List<Path> templates) {
    Set<String> found = new TreeSet<>();
    for (Path template : templates) {
      Matcher matcher = tag.matcher(withoutComments(read(template)));
      while (matcher.find()) {
        assertThat(template + " repite " + matcher.group(1), found.add(matcher.group(1)), is(true));
      }
    }
    return found;
  }

  private static Set<String> importsOf(Set<String> entries) {
    Set<String> imports = new TreeSet<>();
    entries.forEach(entry -> imports.addAll(withImports(entry)));
    imports.removeAll(entries);
    return imports;
  }

  /** La página y los componentes que incluye, que pueden traer su propio script. */
  private static List<Path> withComponents(Path page) {
    List<Path> templates = new ArrayList<>(List.of(page));
    for (int i = 0; i < templates.size(); i++) {
      Matcher component = COMPONENT.matcher(withoutComments(read(templates.get(i))));
      while (component.find()) {
        Path included = TEMPLATES.resolve(component.group(1) + ".html");
        if (!templates.contains(included)) {
          templates.add(included);
        }
      }
    }
    return templates;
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

  private static boolean inlineReadsVue(String html) {
    return SCRIPT
      .matcher(html)
      .results()
      .anyMatch(script -> !script.group(1).contains("src=") && mentionsVue(script.group(2)));
  }

  private static boolean readsVue(String script) {
    return mentionsVue(read(SCRIPTS.resolve(script)));
  }

  private static boolean mentionsVue(String code) {
    return Pattern.compile("\\bVue\\b").matcher(codeOnly(code)).find();
  }

  private static String codeOnly(String code) {
    return code.replaceAll("(?s)/\\*.*?\\*/", "").replaceAll("(?m)//.*$", "");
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
    Matcher imported = IMPORT.matcher(codeOnly(read(SCRIPTS.resolve(script))));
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
