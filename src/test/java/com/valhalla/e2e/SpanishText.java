package com.valhalla.e2e;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Reconoce español en un texto de la página en inglés. Las palabras que delatan salen de los textos
 * en español que no aparecen en ninguno en inglés, más una lista fija para lo que no está en esos
 * archivos (fechas, palabras sueltas). Lo que hay guardado en la base lo escribió una persona o vino
 * con el catálogo: se saca antes de mirar.
 */
final class SpanishText {

  private static final Path PROPERTIES = Path.of("src/main/resources/i18n");
  private static final Path SCRIPTS = Path.of("src/main/webapp/resources/core/js/texts");

  private static final Pattern WORD = Pattern.compile("\\p{L}{2,}");
  private static final Pattern ACCENTED = Pattern.compile("[áéíóúñü]");
  private static final Pattern COMMENT = Pattern.compile("(?s)/\\*.*?\\*/|(?m)^\\s*//.*$");
  private static final Pattern SCRIPT_TOKEN = Pattern.compile(
    "'((?:\\\\.|[^'\\\\\\n])*)'" +
    "|\"((?:\\\\.|[^\"\\\\\\n])*)\"" +
    "|`((?:\\\\.|[^`\\\\])*)`" +
    "|\\b(es|en)\\s*:"
  );
  /** Una coma decimal: en inglés va un punto, y la coma separa miles de a tres. */
  private static final Pattern DECIMAL_COMMA = Pattern.compile(
    "(?<![\\d.,])\\d+,\\d{1,2}(?![\\d,])"
  );

  /**
   * Las direcciones y los identificadores cambian en cada corrida y sus pedazos pueden formar una
   * palabra ("59dd").
   */
  private static final Pattern IDENTIFIER = Pattern.compile(
    "https?://\\S+|\\p{XDigit}{8}(?:-\\p{XDigit}{4}){3}-\\p{XDigit}{12}"
  );

  private static final String COMMON_WORDS =
    "el la los las de del que para por con sin tu tus una un se su sus al lo le es está están este" +
    " esta ese esa más pero como cuando donde hay ya son fue ser todo todos nada nadie algo vos" +
    " podés querés tenés elegí probá guardar cancelar cerrar editar eliminar buscar volver quitar" +
    " lugar lugares parada paradas hoy ayer mañana enviar aceptar rechazar agregar compartir hace" +
    " día días hora horas enero febrero marzo abril mayo junio julio agosto septiembre octubre" +
    " noviembre diciembre lunes martes miércoles jueves viernes sábado domingo ene abr dic mié sáb" +
    " dom lun jue vie";

  private final Set<String> spanishOnly = new TreeSet<>();
  private final Set<String> english = new TreeSet<>();
  private final List<Pattern> data = new ArrayList<>();
  private final List<String> dataTexts;

  /** @param stored todo el texto guardado en la base */
  SpanishText(List<String> stored) {
    Set<String> spanish = new TreeSet<>(words(COMMON_WORDS));
    List<String> ignoredPhrases = new ArrayList<>(stored);
    try {
      readProperties(spanish, ignoredPhrases);
      readScripts(spanish);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    spanishOnly.addAll(spanish);
    spanishOnly.removeAll(english);
    // Lo más largo primero, para que un nombre corto no parta a uno que lo contiene.
    dataTexts =
      ignoredPhrases
        .stream()
        .map(SpanishText::oneLine)
        .filter(text -> text.length() >= 3)
        .distinct()
        .sorted(Comparator.comparingInt(String::length).reversed())
        .toList();
    dataTexts.forEach(text ->
      data.add(Pattern.compile("(?<!\\p{L})" + Pattern.quote(text) + "(?!\\p{L})"))
    );
  }

  /** Lo que delata español en {@code text}; vacío si no hay nada. */
  List<String> foundIn(String text) {
    // Primero lo guardado: un texto de una persona puede traer una dirección adentro.
    String own = IDENTIFIER.matcher(withoutData(oneLine(text))).replaceAll(" ");
    List<String> found = new ArrayList<>();
    Matcher word = WORD.matcher(own);
    while (word.find()) {
      String lower = word.group().toLowerCase(Locale.ROOT);
      if (
        spanishOnly.contains(lower) || (ACCENTED.matcher(lower).find() && !english.contains(lower))
      ) {
        found.add(word.group());
      }
    }
    Stream.of("¿", "¡").filter(own::contains).forEach(found::add);
    DECIMAL_COMMA.matcher(own).results().forEach(number -> found.add(number.group()));
    return found;
  }

  private String withoutData(String text) {
    String own = text;
    for (int index = 0; index < data.size(); index++) {
      if (own.contains(dataTexts.get(index))) {
        own = data.get(index).matcher(own).replaceAll(" ");
      }
    }
    return own;
  }

  private static String oneLine(String text) {
    return text.replaceAll("\\s+", " ").trim();
  }

  private static List<String> words(String text) {
    return WORD
      .matcher(text)
      .results()
      .map(match -> match.group().toLowerCase(Locale.ROOT))
      .toList();
  }

  private void readProperties(Set<String> spanish, List<String> ignoredPhrases) throws IOException {
    try (Stream<Path> files = Files.list(PROPERTIES)) {
      for (Path file : files.toList()) {
        Properties texts = new Properties();
        try (var reader = Files.newBufferedReader(file)) {
          texts.load(reader);
        }
        boolean isSpanish = file.getFileName().toString().endsWith("_es.properties");
        Set<String> language = isSpanish ? spanish : english;
        texts
          .stringPropertyNames()
          .forEach(key -> {
            // Los patrones de fecha ("dd/MM") no son palabras; sin esto "dd" ensucia la lista.
            if (key.contains(".date.")) {
              return;
            }
            String value = texts.getProperty(key);
            if (!isSpanish && key.startsWith("layout.language.")) {
              return;
            }
            // Nombres y direcciones porteñas del respaldo de la portada: se ignoran como frase
            // entera para no habilitar palabras sueltas como "el", "de" o "mayo".
            if (!isSpanish && key.startsWith("landing.hero.example.")) {
              ignoredPhrases.add(value);
              return;
            }
            language.addAll(words(value));
          });
      }
    }
  }

  /**
   * En los scripts cada texto va como {@code { es: ..., en: ... }}: se escanean literales y claves
   * en una sola pasada para no confundir {@code en:} dentro de un texto en español.
   */
  private void readScripts(Set<String> spanish) throws IOException {
    try (Stream<Path> files = Files.list(SCRIPTS)) {
      for (Path file : files.toList()) {
        String code = COMMENT.matcher(Files.readString(file)).replaceAll("");
        Matcher token = SCRIPT_TOKEN.matcher(code);
        Set<String> language = null;
        while (token.find()) {
          if (token.group(4) != null) {
            language = "es".equals(token.group(4)) ? spanish : english;
          } else if (language != null) {
            String literal = Stream
              .of(token.group(1), token.group(2), token.group(3))
              .filter(value -> value != null)
              .findFirst()
              .orElse("");
            // Lo que va entre ${} son nombres del código, salvo que adentro haya otro texto.
            language.addAll(words(literal.replaceAll("\\$\\{[^}'\"]*}", " ")));
          }
        }
      }
    }
  }
}
