package com.valhalla.domain.place;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/** De quién es la foto de un lugar y con qué licencia se usa: la licencia pide decirlo al mostrarla. */
@Embeddable
public class PhotoCredit {

  @Column(name = "photo_author")
  private String author;

  /** Como se la nombra: "CC BY-SA 4.0". */
  @Column(name = "photo_license", length = 40)
  private String license;

  @Column(name = "photo_license_url")
  private String licenseUrl;

  /** La página de la foto original. */
  @Column(name = "photo_source_url", length = 1024)
  private String sourceUrl;

  protected PhotoCredit() {}

  public PhotoCredit(String author, String license, String licenseUrl, String sourceUrl) {
    this.author = author;
    this.license = license;
    this.licenseUrl = licenseUrl;
    this.sourceUrl = sourceUrl;
  }

  public String getAuthor() {
    return author;
  }

  public String getLicense() {
    return license;
  }

  /** No es el nombre de una licencia sino que no hace falta: se dice en el idioma de quien lee. */
  @JsonIgnore
  public boolean isPublicDomain() {
    return "Public domain".equals(license);
  }

  public String getLicenseUrl() {
    return licenseUrl;
  }

  public String getSourceUrl() {
    return sourceUrl;
  }
}
