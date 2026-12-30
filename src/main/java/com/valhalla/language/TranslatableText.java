package com.valhalla.language;

import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import java.util.Objects;

/**
 * El nombre y la descripción de un lugar o de un plan. Los datos de muestra los traen también en
 * inglés y cada uno los lee en su idioma; lo que escribe una persona queda como lo escribió.
 */
@MappedSuperclass
public class TranslatableText {

  @Column(nullable = false)
  private String name;

  // Description comun, sin @Lob: en PostgreSQL ese mapeo es una columna oid (large object),
  // que exige transaccion para leerse (Large Objects may not be used in auto-commit mode).
  // Con length queda varchar(n) de toda la vida, legible en auto-commit en ambos dialectos
  // (HSQLDB de las suites, PostgreSQL de docker-dev).
  @Column(length = 2048)
  private String description;

  @Column(name = "name_en")
  private String nameEn;

  @Column(name = "description_en", length = 2048)
  private String descriptionEn;

  protected TranslatableText() {}

  public String getName() {
    return reading(nameEn, name);
  }

  public void setName(String name) {
    if (!Objects.equals(name, getName())) {
      dropTranslation();
      this.name = name;
    }
  }

  public String getDescription() {
    return reading(descriptionEn, description);
  }

  public void setDescription(String description) {
    if (!Objects.equals(description, getDescription())) {
      dropTranslation();
      this.description = description;
    }
  }

  /** Los mismos textos en inglés; null donde no hay traducción. */
  public final void translate(String englishName, String englishDescription) {
    nameEn = englishName;
    descriptionEn = englishDescription;
  }

  /** Quien edita un texto lo deja en su idioma: los dos quedan como los estaba leyendo. */
  private void dropTranslation() {
    name = getName();
    description = getDescription();
    translate(null, null);
  }

  private static String reading(String english, String original) {
    return english != null && Languages.ENGLISH.equals(Languages.current()) ? english : original;
  }
}
