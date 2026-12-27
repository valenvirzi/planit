package com.valhalla.config;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.not;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.FileSystemResourceLoader;
import org.springframework.mock.web.MockServletContext;
import org.springframework.web.context.support.ServletContextResourcePatternResolver;

public class AssetVersionTest {

  @Test
  public void theSameFilesGiveTheSameVersionWhereverTheyAre(
    @TempDir Path first,
    @TempDir Path second
  ) throws IOException {
    writeAssets(first);
    writeAssets(second);

    assertThat(versionOf(first), matchesPattern("[0-9a-f]{12}"));
    assertThat(versionOf(second), is(versionOf(first)));
  }

  @Test
  public void theVersionChangesWhenAFileChangesAppearsOrMoves(@TempDir Path webapp)
    throws IOException {
    writeAssets(webapp);
    String original = versionOf(webapp);

    Files.writeString(webapp.resolve("js/lib/api.js"), "export const a = 2;");
    String edited = versionOf(webapp);
    assertThat(edited, is(not(original)));

    Files.writeString(webapp.resolve("js/lib/extra.js"), "");
    String extended = versionOf(webapp);
    assertThat(extended, is(not(edited)));

    Files.move(webapp.resolve("js/lib/extra.js"), webapp.resolve("js/lib/other.js"));
    assertThat(versionOf(webapp), is(not(extended)));

    Files.delete(webapp.resolve("js/lib/other.js"));
    writeAssets(webapp);
    assertThat(versionOf(webapp), is(original));
  }

  private static void writeAssets(Path webapp) throws IOException {
    Files.createDirectories(webapp.resolve("js/lib"));
    Files.createDirectories(webapp.resolve("css"));
    Files.writeString(webapp.resolve("js/lib/api.js"), "export const a = 1;");
    Files.writeString(webapp.resolve("js/toasts.js"), "const b = 1;");
    Files.writeString(webapp.resolve("css/brand.css"), "body {}");
  }

  private static String versionOf(Path webapp) throws IOException {
    MockServletContext context = new MockServletContext(
      webapp.toUri().toString(),
      new FileSystemResourceLoader()
    );
    return AssetVersion.of(
      new ServletContextResourcePatternResolver(context),
      "/css/**/*.*",
      "/js/**/*.*"
    );
  }
}
