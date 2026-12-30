package com.valhalla.config;

import com.valhalla.language.Texts;
import com.valhalla.language.VisitorLanguage;
import com.valhalla.presentation.city.VisitorCityResolver;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Duration;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Scope;
import org.springframework.core.env.Environment;
import org.springframework.http.CacheControl;
import org.springframework.validation.Validator;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.LocaleResolver;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.FixedVersionStrategy;
import org.springframework.web.servlet.resource.ResourceUrlProvider;
import org.springframework.web.servlet.resource.VersionResourceResolver;
import org.thymeleaf.context.IExpressionContext;
import org.thymeleaf.extras.springsecurity6.dialect.SpringSecurityDialect;
import org.thymeleaf.linkbuilder.StandardLinkBuilder;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.spring6.dialect.SpringStandardDialect;
import org.thymeleaf.spring6.templateresolver.SpringResourceTemplateResolver;
import org.thymeleaf.spring6.view.ThymeleafViewResolver;
import org.thymeleaf.standard.serializer.StandardJavaScriptSerializer;
import org.thymeleaf.templatemode.TemplateMode;

/**
 * Shared MVC base between production and tests: only the concrete context
 * differs.
 */
@Configuration
@EnableWebMvc
@Import({ SecurityConfig.class, ValidationConfig.class, CacheConfig.class })
// com.valhalla.domain is deliberately absent. Nothing in it is a component, and scanning it
// would let the domain grow @Service classes again without anyone noticing the coupling.
@ComponentScan({ "com.valhalla.presentation", "com.valhalla.infrastructure" })
public abstract class BaseWebConfig implements WebMvcConfigurer {

  // Spring + Thymeleaf need this
  @Autowired
  private ApplicationContext applicationContext;

  private boolean isLiveReload() {
    return DevelopmentMode.isOn(applicationContext.getEnvironment());
  }

  @Override
  public void addResourceHandlers(final ResourceHandlerRegistry registry) {
    // Sin Cache-Control, el navegador aplica frescura heurística sobre estos archivos y
    // puede servir un plans-detail.js viejo contra un template nuevo: los @click nuevos
    // (openParticipants/openRequests) quedaban sin handler y los botones "Ver" no hacían nada.
    // no-cache no desactiva la caché: obliga a revalidar y el 304 mantiene la descarga barata.
    CacheControl noCache = CacheControl.noCache();
    ResourceHandlerRegistration css = registry
      .addResourceHandler("/css/**")
      .addResourceLocations("/resources/css/")
      .setCacheControl(noCache);
    ResourceHandlerRegistration js = registry
      .addResourceHandler("/js/**")
      .addResourceLocations("/resources/core/js/")
      .setCacheControl(noCache);
    if (!isLiveReload()) {
      addVersionedAssets(registry, css, js);
    }
    // Las imágenes no llevan versión: sus direcciones se guardan en la base (avatares, portadas),
    // viajan en forms y las leen los scrapers.
    registry
      .addResourceHandler("/images/**")
      .addResourceLocations("/resources/images/")
      .setCacheControl(noCache);
    // El manifest va como /manifest.json y no como site.webmanifest: Spring no tiene la
    // extensión .webmanifest en su mime.types, así que esa ruta se sirve como
    // application/octet-stream y el navegador descarta el manifest en vez de usarlo. Solo
    // este path resuelve contra /resources/, que tampoco lo expone entero.
    registry
      .addResourceHandler("/manifest.json")
      .addResourceLocations("/resources/")
      .setCacheControl(noCache);
  }

  /**
   * Fuera del live reload los scripts y las hojas de estilo llevan una versión en la ruta
   * ({@code /js/<versión>/lib/api.js}) y el navegador los guarda por un año sin volver a preguntar.
   * El bug de arriba no puede volver: un template nuevo nombra direcciones nuevas. La versión va en
   * la ruta y no en un {@code ?v=} para que los {@code import} y los {@code url()} relativos la
   * arrastren.
   *
   * <p>Los templates siguen escribiendo {@code @{/js/...}}: la versión la pone
   * {@link #versionedLinks()}. Una versión que no es la de ahora no tiene archivo y responde 404,
   * que no se guarda.
   */
  private void addVersionedAssets(
    ResourceHandlerRegistry registry,
    ResourceHandlerRegistration css,
    ResourceHandlerRegistration js
  ) {
    String version = assetVersion();
    css.resourceChain(true).addResolver(versionResolver(version));
    js.resourceChain(true).addResolver(versionResolver(version));

    CacheControl forAYear = CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable();
    registry
      .addResourceHandler("/css/%s/**".formatted(version))
      .addResourceLocations("/resources/css/")
      .setCacheControl(forAYear);
    registry
      .addResourceHandler("/js/%s/**".formatted(version))
      .addResourceLocations("/resources/core/js/")
      .setCacheControl(forAYear);
  }

  /**
   * Le pregunta a Spring la dirección de cada {@code @{...}} de los templates; las que no son de un
   * estático con versión quedan como están. Va en Thymeleaf y no en el
   * {@code ResourceUrlEncodingFilter} porque ese filtro no ve las páginas de error: unas las dibuja
   * Spring Security y a otras no las atiende ningún handler.
   */
  private StandardLinkBuilder versionedLinks() {
    return new StandardLinkBuilder() {
      @Override
      protected String processLink(IExpressionContext context, String link) {
        String versioned = applicationContext
          .getBean(ResourceUrlProvider.class)
          .getForLookupPath(link);
        return super.processLink(context, versioned == null ? link : versioned);
      }
    };
  }

  private String assetVersion() {
    try {
      return AssetVersion.of(
        applicationContext,
        "/resources/css/**/*.*",
        "/resources/core/js/**/*.*"
      );
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static VersionResourceResolver versionResolver(String version) {
    return new VersionResourceResolver()
      .addVersionStrategy(new FixedVersionStrategy(version), "/**");
  }

  /**
   * Origen absoluto para las etiquetas de compartir. El <code>@{...}</code> de Thymeleaf
   * devuelve una URL relativa en un GET directo, y una <code>og:image</code> relativa no la
   * baja ningún scraper. Thymeleaf 3.1 ya no expone <code>#request</code> en las expresiones,
   * así que el prefijo se arma acá y el template lo lee como <code>${@siteOrigin.base()}</code>.
   *
   * <p>La base pública es configurable con <code>PUBLIC_BASE_URL</code> (variable de entorno o
   * property de Spring, ej. <code>https://abc123.ngrok-free.app</code>); como segundo origen se
   * lee <code>APP_BASE_URL</code>, la misma variable que ya usa el email de invitaciones y el
   * docker-compose. Es el origen que reciben los bots de WhatsApp/Discord, y detrás de un túnel
   * o un despliegue la request llega con el host interno, no con el dominio público. Sin ninguna
   * de las dos puesta, se cae al origen de la request (incluido el puerto), que es lo correcto
   * en desarrollo local.
   */
  @Bean
  @Scope(WebApplicationContext.SCOPE_REQUEST)
  public SiteOrigin siteOrigin(HttpServletRequest request, Environment environment) {
    String configured = environment.getProperty("PUBLIC_BASE_URL");
    if (configured == null || configured.isBlank()) {
      configured = environment.getProperty("APP_BASE_URL");
    }
    if (configured != null && !configured.isBlank()) {
      String base = configured.trim();
      while (base.endsWith("/")) {
        base = base.substring(0, base.length() - 1);
      }
      return new SiteOrigin(base);
    }
    // Detras de ForwardedHeaderFilter (SecurityInitializer) con un tunel https, getServerPort()
    // devuelve 443: los puertos default de cada scheme no se pegan en la URL.
    String scheme = request.getScheme();
    int port = request.getServerPort();
    boolean defaultPort =
      ("http".equals(scheme) && port == 80) || ("https".equals(scheme) && port == 443);
    return new SiteOrigin(
      scheme + "://" + request.getServerName() + (defaultPort ? "" : ":" + port)
    );
  }

  /**
   * Origen absoluto para las URLs de compartir. Sin proxy de scope: solo lo lee el template.
   *
   * @param base scheme, host y puerto, con el separador {@code ://} ya puesto y sin slash final
   */
  public record SiteOrigin(String base) {
    /** Absolutiza una ruta local; una URL que ya viene absoluta (la foto de un lugar) pasa tal cual. */
    public String absolute(String url) {
      if (url == null || url.isBlank()) {
        return url;
      }
      if (url.startsWith("http://") || url.startsWith("https://")) {
        return url;
      }
      return base + (url.startsWith("/") ? url : "/" + url);
    }
  }

  /**
   * Si las utilidades de Tailwind ya vienen compiladas en {@code tailwind.css}, que es lo que deja la
   * imagen de producción (Dockerfile). En desarrollo se compilan en el navegador, y un archivo viejo
   * que haya quedado no cuenta.
   */
  @Bean
  public CompiledStyles compiledStyles() {
    return new CompiledStyles(
      !isLiveReload() && applicationContext.getResource("/resources/css/tailwind.css").exists()
    );
  }

  /** Lo lee layouts/base.html para elegir entre la hoja compilada y el compilador del navegador. */
  public record CompiledStyles(boolean present) {}

  /** Los textos de {@code i18n/}. Spring busca el bean por este nombre exacto. */
  @Bean
  public MessageSource messageSource() {
    return Texts.messageSource();
  }

  /** También por este nombre exacto. */
  @Bean
  public LocaleResolver localeResolver() {
    return new VisitorLanguage();
  }

  /** El de ValidationConfig, que lee los mensajes de {@code i18n/}. Spring MVC arma otro si no. */
  @Override
  public Validator getValidator() {
    return applicationContext.getBean(LocalValidatorFactoryBean.class);
  }

  @Override
  public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
    resolvers.add(new VisitorCityResolver());
  }

  @Override
  public void addInterceptors(InterceptorRegistry registry) {
    if (isLiveReload()) {
      registry
        .addInterceptor(new DevReloadInterceptor(devReloadController()))
        .addPathPatterns("/**");
    }
  }

  // No HiddenHttpMethodFilter bean on purpose: a Filter bean is never installed in this plain Spring
  // MVC WAR. MyServletInitializer registers the filter with the servlet container instead.
  @Bean
  public DevReloadController devReloadController() {
    return new DevReloadController(isLiveReload());
  }

  // https://www.thymeleaf.org/doc/tutorials/3.0/thymeleafspring.html
  // Spring + Thymeleaf
  @Bean
  public SpringResourceTemplateResolver templateResolver() {
    // SpringResourceTemplateResolver automatically integrates with Spring's own
    // resource resolution infrastructure, which is highly recommended.
    SpringResourceTemplateResolver templateResolver = new SpringResourceTemplateResolver();
    templateResolver.setApplicationContext(this.applicationContext);
    templateResolver.setPrefix("/WEB-INF/templates/");
    templateResolver.setSuffix(".html");
    // HTML is the default value, added here for the sake of clarity.
    templateResolver.setTemplateMode(TemplateMode.HTML);
    // With live reload the template cache is off, so an edit appears on refresh (F5) without
    // restarting the server. Anywhere else a template never changes while the app runs.
    templateResolver.setCacheable(!isLiveReload());
    // Thymeleaf reads templates as ISO-8859-1 by default: without this, any
    // non-ASCII byte in a template comment or text would render double-encoded.
    templateResolver.setCharacterEncoding("UTF-8");
    return templateResolver;
  }

  // Spring + Thymeleaf
  @Bean
  public SpringTemplateEngine templateEngine() {
    SpringTemplateEngine templateEngine = new SpringTemplateEngine();
    // Replace the default dialect with one whose JavaScript serializer never
    // delegates to Jackson. Jackson switches on automatically because
    // jackson-databind is on the classpath (the REST API needs it), but its
    // serializer flushes the response writer on every inlined /*[[...]]*/
    // expression, committing the response mid-render. Spring Security then
    // cannot create the session to store the CSRF token and the page is sent
    // truncated ("Response is committed"). Thymeleaf's own serializer buffers
    // until render end, which is how this behaved before jackson-databind.
    SpringStandardDialect springStandardDialect = new SpringStandardDialect();
    springStandardDialect.setJavaScriptSerializer(new StandardJavaScriptSerializer(false));
    // setDialect() clears every dialect, so it must run before addDialect("sec", ...).
    templateEngine.setDialect(springStandardDialect);
    templateEngine.setTemplateResolver(templateResolver());
    templateEngine.setEnableSpringELCompiler(true);
    if (!isLiveReload()) {
      templateEngine.setLinkBuilder(versionedLinks());
    }
    templateEngine.addDialect("sec", new SpringSecurityDialect());
    return templateEngine;
  }

  // Spring + Thymeleaf
  // Configure Thymeleaf View Resolver
  @Bean
  public ThymeleafViewResolver viewResolver() {
    ThymeleafViewResolver viewResolver = new ThymeleafViewResolver();
    viewResolver.setTemplateEngine(templateEngine());
    // ThymeleafViewResolver answers text/html;charset=iso-8859-1 unless told
    // otherwise. The browser honors the header over the <meta charset> tag, so
    // pages rendered without this sent the page as Latin-1 and the browser
    // built every form body in Latin-1 too: Jetty decodes form content as
    // UTF-8, and the first accented value a user submitted blew up with 400
    // "Unable to parse form content: Invalid UTF-8".
    viewResolver.setCharacterEncoding("UTF-8");
    return viewResolver;
  }
}
