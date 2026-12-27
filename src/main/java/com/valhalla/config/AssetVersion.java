package com.valhalla.config;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Map;
import java.util.TreeMap;
import org.springframework.core.io.ContextResource;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.ResourcePatternResolver;

/**
 * La versión que llevan las direcciones de los estáticos: una sola para todos, sacada de sus rutas
 * y su contenido. Cambia cuando cambia un archivo y no con cada arranque ni con la carpeta donde
 * quedó desplegada la app.
 */
final class AssetVersion {

  private static final int LENGTH = 12;

  private AssetVersion() {}

  static String of(ResourcePatternResolver resources, String... patterns) throws IOException {
    Map<String, Resource> files = new TreeMap<>();
    for (String pattern : patterns) {
      for (Resource resource : resources.getResources(pattern)) {
        files.put(((ContextResource) resource).getPathWithinContext(), resource);
      }
    }
    MessageDigest digest = sha256();
    for (Map.Entry<String, Resource> file : files.entrySet()) {
      digest.update(file.getKey().getBytes(StandardCharsets.UTF_8));
      try (InputStream content = new DigestInputStream(file.getValue().getInputStream(), digest)) {
        content.transferTo(OutputStream.nullOutputStream());
      }
    }
    return HexFormat.of().formatHex(digest.digest()).substring(0, LENGTH);
  }

  private static MessageDigest sha256() {
    try {
      return MessageDigest.getInstance("SHA-256");
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }
}
