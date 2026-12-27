package com.valhalla.integration.config;

import com.valhalla.config.BaseWebConfig;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.thymeleaf.spring6.templateresolver.SpringResourceTemplateResolver;

@Configuration
public class SpringWebTestConfig extends BaseWebConfig {

  /**
   * Live reload, which is on in a checkout, leaves the template cache off so an edit shows up on
   * refresh. Nothing edits a template while the suite runs, and parsing the layout again on every
   * request was a good part of its time.
   */
  @Bean
  @Override
  public SpringResourceTemplateResolver templateResolver() {
    SpringResourceTemplateResolver resolver = super.templateResolver();
    resolver.setCacheable(true);
    return resolver;
  }
}
