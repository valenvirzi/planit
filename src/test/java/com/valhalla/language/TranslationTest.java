package com.valhalla.language;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.is;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Que cada texto esté en los dos idiomas y que nadie lo escriba en el medio del código. Cómo se
 * escriben está en docs/guide-texts.md.
 */
public class TranslationTest {

  private static final Path FILES = Path.of("src/main/resources/i18n");
  private static final Path TEMPLATES = Path.of("src/main/webapp/WEB-INF/templates");
  private static final Path SCRIPTS = Path.of("src/main/webapp/resources/core/js");
  private static final Path JAVA = Path.of("src/main/java");
  private static final Path PENDING = Path.of("src/test/resources/translation-pending.txt");

  /** Las bibliotecas, y los textos de los scripts, que son justo donde van los dos idiomas. */
  private static final Pattern NOT_OURS = Pattern.compile(
    "vue\\.global|leaflet|tailwind-browser|lucide|/js/texts/"
  );
  /** Español que no es un texto de la interfaz: datos de ejemplo, consultas, errores del código. */
  private static final Pattern NOT_THE_INTERFACE = Pattern.compile(
    "(Seeder|/Folded|/JpaUserRepository|/SecurityPages|/PlanOgImageService|/SurpriseStyle)\\.java$"
  );

  private static final Pattern KEY_IN_TEMPLATE = Pattern.compile("#\\{([a-z][\\w.-]*)[(}]");
  private static final Pattern KEY_IN_JAVA = Pattern.compile("Texts\\.get\\(\\s*\"([^\"]+)\"[,)]");
  private static final Pattern KEY_IN_ANNOTATION = Pattern.compile("message = \"\\{([\\w.-]+)}\"");
  private static final Pattern PLACEHOLDER = Pattern.compile("\\{(\\d)");

  private static final Pattern NOT_MARKUP = Pattern.compile(
    "(?s)<!--.*?-->|<(script|style)\\b.*?</\\1>"
  );
  private static final Pattern TAG = Pattern.compile(
    "<[/!]?[a-zA-Z][^>\"']*+(?:(?:\"[^\"]*+\"|'[^']*+')[^>\"']*+)*+>"
  );
  private static final Pattern SCRIPT = Pattern.compile("(?s)<script\\b[^>]*>(.*?)</script>");
  private static final Pattern EXPRESSION = Pattern.compile("(?s)\\[\\[.*?]]|\\{\\{.*?}}|&#?\\w+;");
  private static final Pattern READ_ALOUD = Pattern.compile(
    "\\s(?:title|placeholder|alt|aria-label)=\"([^\"]*\\p{L}[^\"]*)\""
  );
  private static final Pattern ATTRIBUTE_LITERAL = Pattern.compile("'([^']*)'");

  private static final Pattern COMMENT_OR_LITERAL = Pattern.compile(
    "(?s)/\\*.*?\\*/|//[^\\n]*+|\"\"\"(.*?)\"\"\"|\"([^\"\\\\\\n]*+(?:\\\\.[^\"\\\\\\n]*+)*+)\"" +
    "|'([^'\\\\\\n]*+(?:\\\\.[^'\\\\\\n]*+)*+)'|`([^`\\\\]*+(?:\\\\.[^`\\\\]*+)*+)`"
  );
  private static final Pattern SCRIPT_PAIR = Pattern.compile(
    "(?s)[{,]\\s*(es):\\s*+(?!\"\").*?,\\s*en:\\s*+(?!\"\")"
  );
  private static final Pattern SPANISH = Pattern.compile(
    "(?iu)[áéíóúñ¿¡]|(?<![\\w.-])(el|la|los|las|del|de|sin|con|para|que|una|un|tu|tus|por|se)(?![\\w.-])" +
    "|^(guardar|cancelar|cerrar|editar|eliminar|borrar|buscar|volver|quitar|lugar|lugares|planes|gratis" +
    "|abierto|cerrado|privado|hoy|ayer|enviar|aceptar|rechazar|todos|ninguno|agregar|compartir)\\b"
  );

  @Test
  public void bothLanguagesHaveTheSameTexts() throws IOException {
    List<String> problems = new ArrayList<>();
    for (Path file : filesIn(FILES, ".properties")) {
      String name = file.getFileName().toString();
      String other = name.contains("_es.")
        ? name.replace("_es.", "_en.")
        : name.replace("_en.", "_es.");
      Properties here = read(file);
      Properties there = read(FILES.resolve(other));
      for (String key : here.stringPropertyNames()) {
        String translated = there.getProperty(key, "").trim();
        if (translated.isEmpty()) {
          problems.add("%s no está en %s".formatted(key, other));
        } else if (!placeholders(here.getProperty(key)).equals(placeholders(translated))) {
          problems.add("%s lleva otros datos en %s".formatted(key, other));
        }
      }
    }
    assertThat(problems, is(empty()));
  }

  /** Con el tema adelante dos archivos no pueden pisarse una clave, y se sabe dónde buscarla. */
  @Test
  public void everyKeyStartsWithTheNameOfItsFileAndIsWrittenOnce() throws IOException {
    List<String> problems = new ArrayList<>();
    for (Path file : filesIn(FILES, ".properties")) {
      String topic = file.getFileName().toString().replaceFirst("_(es|en)\\.properties$", "");
      Set<String> seen = new TreeSet<>();
      for (String line : Files.readAllLines(file)) {
        if (line.isBlank() || line.startsWith("#")) {
          continue;
        }
        String key = line.split("=", 2)[0];
        if (!seen.add(key)) {
          problems.add("%s repite %s".formatted(file.getFileName(), key));
        }
        if (!key.startsWith(topic + ".") && !key.startsWith("typeMismatch")) {
          problems.add("%s no empieza con %s.".formatted(key, topic));
        }
        // El apóstrofo recto es un signo de control para los textos con datos: se come lo que sigue.
        if (line.contains("'") && !key.contains(".date.")) {
          problems.add("%s lleva un apóstrofo recto: va ’".formatted(key));
        }
      }
    }
    assertThat(problems, is(empty()));
  }

  @Test
  public void everyKeyInUseExists() throws IOException {
    Set<String> known = new TreeSet<>();
    for (Path file : filesIn(FILES, "_es.properties")) {
      known.addAll(read(file).stringPropertyNames());
    }
    Set<String> missing = new TreeSet<>();
    for (Path template : filesIn(TEMPLATES, ".html")) {
      missing.addAll(matches(KEY_IN_TEMPLATE, Files.readString(template)));
    }
    for (Path source : filesIn(JAVA, ".java")) {
      String code = Files.readString(source);
      missing.addAll(matches(KEY_IN_JAVA, code));
      missing.addAll(matches(KEY_IN_ANNOTATION, code));
    }
    missing.removeAll(known);
    assertThat(missing, is(empty()));
  }

  @Test
  public void everyScriptTextIsInBothLanguages() throws IOException {
    List<String> problems = new ArrayList<>();
    for (Path file : filesIn(SCRIPTS.resolve("texts"), ".js")) {
      String code = withoutContents(Files.readString(file));
      long pairs = matches(SCRIPT_PAIR, code).size();
      long spanish = matches(Pattern.compile("[{,]\\s*(es):"), code).size();
      long english = matches(Pattern.compile("[{,]\\s*(en):"), code).size();
      if (pairs != spanish || pairs != english) {
        problems.add("%s: cada clave lleva { es: ..., en: ... }".formatted(file.getFileName()));
      }
    }
    assertThat(problems, is(empty()));
  }

  /**
   * Un archivo que no está en la lista de pendientes no tiene textos escritos en el medio; uno que ya
   * no tiene ninguno sale de la lista. Al terminar la traducción se borran la lista y esta excepción.
   */
  @Test
  public void onlyThePendingFilesStillCarryTheirOwnTexts() throws IOException {
    Map<String, List<String>> found = new TreeMap<>();
    for (Path file : filesIn(TEMPLATES, ".html")) {
      note(found, file, templateTexts(Files.readString(file)));
    }
    for (Path file : filesIn(SCRIPTS, ".js")) {
      note(found, file, literalTexts(Files.readString(file)));
    }
    for (Path file : filesIn(JAVA, ".java")) {
      note(found, file, literalTexts(withoutLogs(Files.readString(file))));
    }
    Set<String> pending = new TreeSet<>(Files.readAllLines(PENDING));

    List<String> untranslated = found
      .entrySet()
      .stream()
      .filter(entry -> !pending.contains(entry.getKey()))
      .map(entry -> entry.getKey() + " " + entry.getValue())
      .toList();
    assertThat("textos escritos en el medio del código", untranslated, is(empty()));

    pending.removeAll(found.keySet());
    assertThat("ya traducidos: sacalos de " + PENDING, pending, is(empty()));
  }

  private static void note(Map<String, List<String>> found, Path file, List<String> texts) {
    String path = file.toString().replace('\\', '/');
    if (
      !texts.isEmpty() && !NOT_OURS.matcher(path).find() && !NOT_THE_INTERFACE.matcher(path).find()
    ) {
      found.put(path, texts);
    }
  }

  /** Lo que un template muestra o le lee a alguien sin sacarlo de una clave. */
  private static List<String> templateTexts(String html) {
    List<String> texts = new ArrayList<>();
    for (String script : matches(SCRIPT, html)) {
      texts.addAll(literalTexts(script));
    }
    String markup = NOT_MARKUP.matcher(html).replaceAll("");
    int end = 0;
    String previousTag = "";
    for (MatchResult tag : TAG.matcher(markup).results().toList()) {
      String text = EXPRESSION.matcher(markup.substring(end, tag.start())).replaceAll("").trim();
      // Con th:text, lo de adentro es solo un ejemplo que el servidor reemplaza.
      if (
        text.matches("(?s).*\\p{L}.*") && !text.equals("PlanIt") && !previousTag.contains("th:text")
      ) {
        texts.add(text);
      }
      texts.addAll(matches(READ_ALOUD, tag.group()));
      matches(ATTRIBUTE_LITERAL, tag.group())
        .stream()
        .filter(literal -> SPANISH.matcher(literal.trim()).find())
        .forEach(texts::add);
      previousTag = tag.group();
      end = tag.end();
    }
    return texts;
  }

  private static List<String> literalTexts(String code) {
    return COMMENT_OR_LITERAL
      .matcher(code)
      .results()
      .flatMap(result ->
        Stream.of(result.group(1), result.group(2), result.group(3), result.group(4))
      )
      .filter(literal -> literal != null && SPANISH.matcher(literal.trim()).find())
      .toList();
  }

  /** Lo que va al registro lo lee quien mantiene el sitio. */
  private static String withoutLogs(String code) {
    return Pattern.compile("(?s)LOGGER\\s*\\.\\w+\\(.*?\\);").matcher(code).replaceAll("");
  }

  /** Solo la estructura: sin comentarios, y con una x en cada texto que dice algo. */
  private static String withoutContents(String code) {
    return COMMENT_OR_LITERAL
      .matcher(code)
      .replaceAll(match -> {
        if (match.group().startsWith("/")) {
          return "";
        }
        return match.group().length() == 2 ? "\"\"" : "\"x\"";
      });
  }

  private static Set<String> placeholders(String text) {
    return new TreeSet<>(matches(PLACEHOLDER, text));
  }

  private static List<String> matches(Pattern pattern, String text) {
    return pattern.matcher(text).results().map(result -> result.group(1)).toList();
  }

  private static Properties read(Path file) throws IOException {
    Properties texts = new Properties();
    if (Files.exists(file)) {
      try (var reader = Files.newBufferedReader(file)) {
        texts.load(reader);
      }
    }
    return texts;
  }

  private static List<Path> filesIn(Path folder, String ending) throws IOException {
    try (Stream<Path> files = Files.walk(folder)) {
      return files
        .filter(file -> file.toString().endsWith(ending))
        .sorted()
        .collect(Collectors.toList());
    }
  }
}
