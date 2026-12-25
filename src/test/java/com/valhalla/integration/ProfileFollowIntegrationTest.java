package com.valhalla.integration;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import com.valhalla.domain.follow.FollowService;
import com.valhalla.domain.user.User;
import com.valhalla.domain.user.UserRepository;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

/**
 * [FOLLOW] Seguir y dejar de seguir desde el perfil publico, contra la cadena real de seguridad y
 * HSQLDB: escenarios I-01..I-06, I-11, I-12 e I-14..I-16 de docs/specs/19-FOLLOW.md.
 *
 * <p>El seguidor sale siempre de la sesion ({@code .with(user(email))}), nunca del path: el path
 * solo nombra al seguido. Los usuarios se crean aca mismo porque el controller los cruza por email
 * con {@code UserService} y cada contexto de {@code JpaTestConfig} arranca con la base vacia.
 */
@WebIntegrationTest
@Transactional
public class ProfileFollowIntegrationTest {

  private static final String FOLLOWER_EMAIL = "follow.follower@test.com";
  private static final String FOLLOWED_EMAIL = "follow.followed@test.com";

  @Autowired
  private WebApplicationContext wac;

  @Autowired
  private UserRepository userRepository;

  @Autowired
  private FollowService followService;

  private MockMvc mockMvc;

  private UUID followerId;
  private UUID followedId;

  @BeforeEach
  public void setUp() {
    this.mockMvc = MockMvcBuilders.webAppContextSetup(this.wac).apply(springSecurity()).build();
    this.followerId = givenUser(FOLLOWER_EMAIL, "Ada", "Lovelace");
    this.followedId = givenUser(FOLLOWED_EMAIL, "Grace", "Hopper");
  }

  // --- I-01 ---

  @Test
  public void I01_followConSesionCreaLaRelacionYRedirigeAlPerfil() throws Exception {
    // given: dos usuarios sin relacion previa

    // when
    this.mockMvc.perform(
        post("/profile/" + this.followedId + "/follow").with(user(FOLLOWER_EMAIL)).with(csrf())
      )
      .andExpect(status().is3xxRedirection())
      .andExpect(redirectedUrl("/profile/" + this.followedId));

    // then: una sola arista, con el seguidor de la sesion
    assertThat(this.followService.isFollowing(this.followerId, this.followedId), is(true));
    assertThat(this.followService.followers(this.followedId).size(), is(1));
    assertThat(this.followService.following(this.followerId).size(), is(1));
  }

  // --- I-02 ---

  @Test
  public void I02_followSinTokenCsrfResponde403YNoEscribeNada() throws Exception {
    // when: el mismo POST, sin el token que el form del perfil siempre incluye
    this.mockMvc.perform(post("/profile/" + this.followedId + "/follow").with(user(FOLLOWER_EMAIL)))
      .andExpect(status().isForbidden());

    // then: el rechazo ocurre antes del servicio
    assertThat(this.followService.isFollowing(this.followerId, this.followedId), is(false));
    assertThat(this.followService.followers(this.followedId).size(), is(0));
  }

  // --- I-03 ---

  @Test
  public void I03_unfollowRevierteLaRelacionYBajaElContador() throws Exception {
    // given: el seguidor ya sigue al autor por el endpoint real
    this.mockMvc.perform(
        post("/profile/" + this.followedId + "/follow").with(user(FOLLOWER_EMAIL)).with(csrf())
      )
      .andExpect(status().is3xxRedirection());
    assertThat(this.followService.followers(this.followedId).size(), is(1));

    // when
    this.mockMvc.perform(
        post("/profile/" + this.followedId + "/unfollow").with(user(FOLLOWER_EMAIL)).with(csrf())
      )
      .andExpect(status().is3xxRedirection())
      .andExpect(redirectedUrl("/profile/" + this.followedId));

    // then
    assertThat(this.followService.isFollowing(this.followerId, this.followedId), is(false));
    assertThat(this.followService.followers(this.followedId).size(), is(0));
    assertThat(this.followService.following(this.followerId).size(), is(0));
  }

  // --- I-04 ---

  @Test
  public void I04_followSinSesionRedirigeAlLogin() throws Exception {
    // El token viaja para que el corte lo haga la cadena de seguridad y no el filtro de CSRF.
    this.mockMvc.perform(post("/profile/" + this.followedId + "/follow").with(csrf()))
      .andExpect(status().is3xxRedirection())
      .andExpect(redirectedUrlPattern("**/auth/login*"));

    assertThat(this.followService.followers(this.followedId).size(), is(0));
  }

  // --- I-05 ---

  @Test
  public void I05_followAlPropioIdNoCreaRelacionNiResponde500() throws Exception {
    // when: el perfil propio no ofrece el boton, pero el POST directo existe igual
    this.mockMvc.perform(
        post("/profile/" + this.followerId + "/follow").with(user(FOLLOWER_EMAIL)).with(csrf())
      )
      .andExpect(status().is3xxRedirection())
      .andExpect(redirectedUrl("/profile/" + this.followerId));

    // then: no-op silencioso, sin arista y sin 500
    assertThat(this.followService.isFollowing(this.followerId, this.followerId), is(false));
    assertThat(this.followService.following(this.followerId).size(), is(0));
  }

  // --- I-06 ---

  @Test
  public void I06_elPerfilMuestraAlSeguidorEnFollowYElContadorActualizado() throws Exception {
    // given: el seguidor sigue al autor
    this.mockMvc.perform(
        post("/profile/" + this.followedId + "/follow").with(user(FOLLOWER_EMAIL)).with(csrf())
      )
      .andExpect(status().is3xxRedirection());

    // when: el seguidor abre el perfil del autor
    String html =
      this.mockMvc.perform(get("/profile/" + this.followedId).with(user(FOLLOWER_EMAIL)))
        .andExpect(status().isOk())
        .andExpect(view().name("pages/profile/view"))
        .andReturn()
        .getResponse()
        .getContentAsString();

    // then: la seccion #follow lista al nuevo seguidor con link a su perfil y el contador real
    String followSection = followSectionOf(html);
    assertThat(followSection, containsString("data-testid=\"followers-list\""));
    assertThat(followSection, containsString("href=\"/profile/" + this.followerId + "\""));
    assertThat(followSection, containsString("Ada Lovelace"));
    assertThat(followSection, containsString(">1 seguidor · 0 seguidos<"));
    assertThat(followSection, not(containsString("Todavía no tiene seguidores")));
    // El boton del autor ya ofrece la accion inversa (AC-01)
    assertThat(html, containsString("id=\"btn-follow\""));
    assertThat(html, containsString("Dejar de seguir"));
  }

  // --- I-11 ---

  @Test
  public void I11_elPerfilDeUnaCuentaDesactivadaRespondeComoUnoQueNoExiste() throws Exception {
    // given
    deactivate(this.followedId);
    String missing = profileHtml(UUID.randomUUID(), user(FOLLOWER_EMAIL));

    // when
    String forMember = profileHtml(this.followedId, user(FOLLOWER_EMAIL));
    String forAdmin = profileHtml(this.followedId, user(FOLLOWER_EMAIL).roles("ADMIN"));
    String forAnonymous = profileHtml(this.followedId, anonymous());

    // then: el mismo aviso, sin datos de la cuenta ni boton de seguir
    for (String html : List.of(missing, forMember, forAdmin, forAnonymous)) {
      assertThat(html, containsString("Este perfil no está disponible"));
      assertThat(html, containsString("La cuenta no existe o está desactivada."));
      assertThat(html, not(containsString("Grace")));
      assertThat(html, not(containsString("btn-follow")));
    }
  }

  // --- I-12 ---

  @Test
  public void I12_unaCuentaDesactivadaNoSePuedeSeguirPeroSiDejarDeSeguir() throws Exception {
    // given
    deactivate(this.followedId);

    // when
    this.mockMvc.perform(
        post("/profile/" + this.followedId + "/follow").with(user(FOLLOWER_EMAIL)).with(csrf())
      )
      .andExpect(status().isNotFound());

    // then
    assertThat(this.followService.isFollowing(this.followerId, this.followedId), is(false));

    // given: la relacion venia de antes
    activate(this.followedId);
    this.followService.follow(this.followerId, this.followedId);
    deactivate(this.followedId);

    // when
    this.mockMvc.perform(
        post("/profile/" + this.followedId + "/unfollow").with(user(FOLLOWER_EMAIL)).with(csrf())
      )
      .andExpect(status().is3xxRedirection());

    // then
    assertThat(this.followService.isFollowing(this.followerId, this.followedId), is(false));
  }

  // --- I-14 ---

  @Test
  public void I14_losContadoresVanEnSingularConUnoSolo() throws Exception {
    // given
    UUID third = givenUser("follow.third@test.com", "Alan", "Turing");

    // then: 0
    assertThat(
      followSection(this.followedId, anonymous()),
      containsString(">0 seguidores · 0 seguidos<")
    );
    assertThat(
      followSection(this.followedId, user(FOLLOWED_EMAIL)),
      containsString(">0 seguidores · 0 seguidos<")
    );

    // then: 1
    this.followService.follow(this.followerId, this.followedId);
    this.followService.follow(this.followedId, this.followerId);
    assertThat(
      followSection(this.followedId, anonymous()),
      containsString(">1 seguidor · 1 seguido<")
    );
    assertThat(
      followSection(this.followedId, user(FOLLOWED_EMAIL)),
      containsString(">1 seguidor · 1 seguido<")
    );

    // then: 2
    this.followService.follow(third, this.followedId);
    this.followService.follow(this.followedId, third);
    assertThat(
      followSection(this.followedId, anonymous()),
      containsString(">2 seguidores · 2 seguidos<")
    );
    assertThat(
      followSection(this.followedId, user(FOLLOWED_EMAIL)),
      containsString(">2 seguidores · 2 seguidos<")
    );
  }

  // --- I-15 ---

  @Test
  public void I15_laListaPropiaMarcaLaCuentaDesactivadaYPermiteDejarDeSeguirla() throws Exception {
    // given
    this.followService.follow(this.followerId, this.followedId);
    deactivate(this.followedId);

    // when
    String own = followSection(this.followerId, user(FOLLOWER_EMAIL));

    // then: con nombre, sin link al perfil que no abre y contada
    assertThat(own, containsString(">0 seguidores · 1 seguido<"));
    assertThat(own, containsString("Grace Hopper"));
    assertThat(own, containsString("Cuenta desactivada"));
    assertThat(own, not(containsString("href=\"/profile/" + this.followedId + "\"")));
    assertThat(own, containsString("data-confirm-title=\"¿Dejar de seguir a Grace Hopper?\""));
    assertThat(own, containsString("aria-label=\"Dejar de seguir a Grace Hopper\""));
    assertThat(own, containsString("action=\"/profile/" + this.followedId + "/unfollow\""));
    assertThat(own, containsString("name=\"returnTo\" value=\"/profile#follow\""));

    // when
    this.mockMvc.perform(
        post("/profile/" + this.followedId + "/unfollow")
          .with(user(FOLLOWER_EMAIL))
          .with(csrf())
          .param("returnTo", "/profile#follow")
      )
      .andExpect(status().is3xxRedirection())
      .andExpect(redirectedUrl("/profile#follow"));

    // then: sin nadie a quien seguir, la salida lleva a buscar personas
    String empty = followSection(this.followerId, user(FOLLOWER_EMAIL));
    assertThat(empty, not(containsString("Grace Hopper")));
    assertThat(empty, containsString("Todavía no seguís a nadie."));
    assertThat(empty, containsString("Buscá personas para seguir"));
    assertThat(empty, not(containsString("/for-you?scope=following")));
  }

  // --- I-16 ---

  @Test
  public void I16_unaCuentaDesactivadaNoApareceEnLasListasAjenasNiEntreLosSeguidores()
    throws Exception {
    // given: Ada y Grace se siguen, y la cuenta de Grace se desactiva
    this.followService.follow(this.followerId, this.followedId);
    this.followService.follow(this.followedId, this.followerId);
    deactivate(this.followedId);

    // when
    String forVisitor = followSection(this.followerId, anonymous());
    String own = followSection(this.followerId, user(FOLLOWER_EMAIL));

    // then
    assertThat(forVisitor, containsString(">0 seguidores · 0 seguidos<"));
    assertThat(forVisitor, not(containsString("Grace Hopper")));
    assertThat(own, containsString(">0 seguidores · 1 seguido<"));
    assertThat(own, containsString("Todavía no tenés seguidores."));
  }

  private String followSection(UUID id, RequestPostProcessor visitor) throws Exception {
    return followSectionOf(
      this.mockMvc.perform(get("/profile/" + id).with(visitor))
        .andExpect(status().isOk())
        .andReturn()
        .getResponse()
        .getContentAsString()
    );
  }

  private String profileHtml(UUID id, RequestPostProcessor visitor) throws Exception {
    return this.mockMvc.perform(get("/profile/" + id).with(visitor))
      .andExpect(status().isNotFound())
      .andReturn()
      .getResponse()
      .getContentAsString();
  }

  private void activate(UUID id) {
    setActive(id, true);
  }

  private void deactivate(UUID id) {
    setActive(id, false);
  }

  private void setActive(UUID id, boolean active) {
    User account = this.userRepository.findById(id).orElseThrow();
    account.setActive(active);
    this.userRepository.save(account);
  }

  /** [FOLLOW] La seccion {@code #follow} del perfil: aislarla evita leer el nombre del navbar. */
  private static String followSectionOf(String html) {
    int start = html.indexOf("id=\"follow\"");
    assertThat("la vista del perfil tiene la seccion #follow", start >= 0, is(true));
    return html.substring(start);
  }

  private UUID givenUser(String email, String firstName, String lastName) {
    User user = new User();
    user.setEmail(email);
    user.setPassword("password123");
    user.setRole("USER");
    user.setFirstName(firstName);
    user.setLastName(lastName);
    user.activate();
    this.userRepository.save(user);
    return this.userRepository.findByEmail(email).orElseThrow().getId();
  }
}
