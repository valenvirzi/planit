package com.valhalla.presentation.security;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.attoparser.ParseException;
import org.attoparser.config.ParseConfiguration;
import org.attoparser.simple.AbstractSimpleMarkupHandler;
import org.attoparser.simple.SimpleMarkupParser;
import org.junit.jupiter.api.Test;

/**
 * [SEC] Vue compila como template el HTML que encuentra adentro de su raíz. Si ahí el servidor
 * imprime texto escrito por otra persona, un nombre con llaves dobles deja de ser texto y pasa a
 * ser código que corre en el navegador de quien mira la página: el escape de Thymeleaf no alcanza,
 * porque las llaves no son un carácter especial de HTML. {@code v-pre} le dice a Vue que no
 * compile ese elemento.
 *
 * <p>La regla se prueba sobre las fuentes y no admite excepciones por "este texto es seguro": todo
 * lo que sale de {@code th:text} adentro de una raíz de Vue lleva {@code v-pre} en el elemento o
 * en un ancestro. Un elemento que además tiene directivas de Vue pone el texto en un {@code span}
 * de adentro, porque {@code v-pre} también las apaga.
 */
public class VueServerTextTest {

  private static final Path WEBAPP = Path.of("src/main/webapp");
  private static final Path TEMPLATES = WEBAPP.resolve("WEB-INF/templates");
  private static final Pattern MOUNT = Pattern.compile("\\.mount\\(['\"]#([\\w-]+)['\"]\\)");
  private static final Pattern FRAGMENT = Pattern.compile(
    "(components/[\\w-]+)\\s*(?:::\\s*(\\w+))?"
  );
  private static final Pattern INLINED = Pattern.compile("\\[\\[|\\[\\(");
  private static final Pattern VUE_DIRECTIVE = Pattern.compile("(v-|:|@).+|ref");

  @Test
  public void serverTextInsideAVueRootIsNeverCompiled() {
    Set<String> roots = vueRoots();
    assertThat(roots, not(empty()));

    List<String> offenders = new ArrayList<>();
    Set<String> found = new TreeSet<>();
    for (Path template : files(TEMPLATES, ".html")) {
      Scan scan = new Scan(template, roots, null);
      scan.run(read(template));
      offenders.addAll(scan.offenders);
      found.addAll(scan.rootsFound);
    }

    // Si un .mount() apunta a un id que ya no existe, el test estaría mirando para otro lado.
    assertThat(found, is(roots));
    assertThat("Falta v-pre en " + String.join("\n", offenders), offenders, empty());
  }

  @Test
  public void scannerCatchesUnprotectedTextAndAcceptsProtectedOne() {
    Path page = TEMPLATES.resolve("sample.html");
    String html =
      "<div><p th:text=\"${fuera}\">x</p><main id=\"app\">" +
      "<h1 th:text=\"${nombre}\">x</h1><p>Hola [[${nombre}]]</p>" +
      "<textarea th:field=\"*{notas}\"></textarea>" +
      "<b v-pre v-if=\"abierto\" th:text=\"${nombre}\">x</b>" +
      "<h2 ref=\"titulo\"><span v-pre th:text=\"${nombre}\">x</span></h2>" +
      "<section v-pre><br><p th:text=\"${nombre}\">x</p></section></main></div>";
    Scan scan = new Scan(page, Set.of("app"), null);
    scan.run(html);
    assertThat(scan.offenders, hasSize(4));
  }

  private static Set<String> vueRoots() {
    Set<String> ids = new TreeSet<>();
    List<Path> sources = new ArrayList<>(files(TEMPLATES, ".html"));
    sources.addAll(files(WEBAPP.resolve("resources/core/js/pages"), ".js"));
    for (Path source : sources) {
      Matcher matcher = MOUNT.matcher(read(source));
      while (matcher.find()) {
        ids.add(matcher.group(1));
      }
    }
    return ids;
  }

  private static List<Path> files(Path directory, String extension) {
    try (Stream<Path> paths = Files.walk(directory)) {
      return paths.filter(path -> path.toString().endsWith(extension)).sorted().toList();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static String read(Path path) {
    try {
      return Files.readString(path, StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  /** Recorre un template (o un fragmento suyo) y anota el texto del servidor sin proteger. */
  private static final class Scan extends AbstractSimpleMarkupHandler {

    /** Un elemento abierto: si Vue compila lo de adentro y si un {@code v-pre} lo protege. */
    private record Level(String element, boolean compiled, boolean isProtected) {}

    private final Path template;
    private final Set<String> roots;
    private final String fragment;
    private final Deque<Level> open = new ArrayDeque<>();
    private final List<String> offenders = new ArrayList<>();
    private final Set<String> rootsFound = new TreeSet<>();

    /** Con {@code fragment} nulo mira las raíces de Vue; si no, ese fragmento entero. */
    Scan(Path template, Set<String> roots, String fragment) {
      this.template = template;
      this.roots = roots;
      this.fragment = fragment;
    }

    void run(String html) {
      try {
        new SimpleMarkupParser(ParseConfiguration.htmlConfiguration()).parse(html, this);
      } catch (ParseException e) {
        throw new IllegalStateException("No se pudo leer " + template, e);
      }
    }

    @Override
    public void handleOpenElement(
      String element,
      Map<String, String> attributes,
      int line,
      int col
    ) {
      open.push(inspect(element, attributes, line));
    }

    @Override
    public void handleStandaloneElement(
      String element,
      Map<String, String> attributes,
      boolean minimized,
      int line,
      int col
    ) {
      inspect(element, attributes, line);
    }

    @Override
    public void handleCloseElement(String element, int line, int col) {
      open.poll();
    }

    @Override
    public void handleAutoCloseElement(String element, int line, int col) {
      open.poll();
    }

    @Override
    public void handleText(char[] buffer, int offset, int len, int line, int col) {
      Level level = open.peek();
      if (level == null || !level.compiled() || level.isProtected()) {
        return;
      }
      boolean code = "script".equals(level.element()) || "style".equals(level.element());
      if (!code && INLINED.matcher(new String(buffer, offset, len)).find()) {
        report(line, "texto con [[…]]");
      }
    }

    private Level inspect(String element, Map<String, String> declared, int line) {
      Map<String, String> attributes = declared == null ? Map.of() : declared;
      Level parent = open.peek();
      boolean compiled =
        (parent != null && parent.compiled()) ||
        isVueRoot(attributes.get("id")) ||
        isWantedFragment(attributes.get("th:fragment"));
      boolean isProtected =
        (parent != null && parent.isProtected()) || attributes.containsKey("v-pre");

      if (compiled && attributes.containsKey("v-pre") && hasVueDirective(attributes)) {
        report(line, "<" + element + "> con v-pre y directivas de Vue, que quedan apagadas");
      }
      if (compiled && !isProtected) {
        boolean printsText =
          attributes.containsKey("th:text") ||
          attributes.containsKey("th:utext") ||
          ("textarea".equals(element) && attributes.containsKey("th:field"));
        if (printsText) {
          report(line, "<" + element + ">");
        }
        followFragment(attributes);
      }
      return new Level(element, compiled, isProtected);
    }

    private boolean isVueRoot(String id) {
      if (fragment != null || id == null || !roots.contains(id)) {
        return false;
      }
      rootsFound.add(id);
      return true;
    }

    private boolean isWantedFragment(String declaration) {
      return fragment != null && declaration != null && declaration.matches(fragment + "\\b.*");
    }

    private static boolean hasVueDirective(Map<String, String> attributes) {
      return attributes
        .keySet()
        .stream()
        .anyMatch(name -> !"v-pre".equals(name) && VUE_DIRECTIVE.matcher(name).matches());
    }

    /** El fragmento incluido cae adentro de la misma raíz: Vue lo compila igual. */
    private void followFragment(Map<String, String> attributes) {
      String include = attributes.getOrDefault("th:replace", attributes.get("th:insert"));
      Matcher matcher = FRAGMENT.matcher(include == null ? "" : include);
      while (matcher.find()) {
        if (matcher.group(2) != null) {
          Path target = TEMPLATES.resolve(matcher.group(1) + ".html");
          Scan included = new Scan(target, roots, matcher.group(2));
          included.run(read(target));
          offenders.addAll(included.offenders);
        }
      }
    }

    private void report(int line, String what) {
      offenders.add(template + ":" + line + " " + what);
    }
  }
}
