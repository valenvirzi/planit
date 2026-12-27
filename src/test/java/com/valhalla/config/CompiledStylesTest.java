package com.valhalla.config;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;

import org.junit.jupiter.api.Test;
import org.springframework.context.support.GenericApplicationContext;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.util.ReflectionTestUtils;

public class CompiledStylesTest {

  @Test
  public void aLeftoverFileDoesNotCountInDevelopment() {
    assertThat(stylesWith(new MockEnvironment()), is(false));
  }

  @Test
  public void aDeploymentUsesTheCompiledFile() {
    assertThat(stylesWith(new MockEnvironment().withProperty("live.reload", "false")), is(true));
  }

  private static boolean stylesWith(MockEnvironment environment) {
    GenericApplicationContext context = new GenericApplicationContext() {
      @Override
      public Resource getResource(String location) {
        return new ByteArrayResource(new byte[0]);
      }
    };
    context.setEnvironment(environment);
    BaseWebConfig config = new BaseWebConfig() {};
    ReflectionTestUtils.setField(config, "applicationContext", context);
    return config.compiledStyles().present();
  }
}
