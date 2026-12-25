package com.valhalla.infrastructure.paging;

/**
 * Un texto en minúsculas y sin acentos, en JPQL: {@code Folded.OPEN + "p.name" + Folded.CLOSE}. Es
 * el lado SQL de lo que {@code UserSearchText.normalize} hace con el texto buscado.
 */
public final class Folded {

  public static final String OPEN = "lower(function('translate', ";

  /** Las letras con acento y, posición por posición, la misma sin acento. */
  public static final String CLOSE =
    ", 'áàäâãéèêëíìîïóòôöõúùûüñçÁÀÄÂÃÉÈÊËÍÌÎÏÓÒÔÖÕÚÙÛÜÑÇ'" +
    ", 'aaaaaeeeeiiiiooooouuuuncAAAAAEEEEIIIIOOOOOUUUUNC'))";

  private Folded() {}
}
