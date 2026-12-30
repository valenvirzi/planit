package com.valhalla.e2e;

import com.valhalla.config.EnvironmentConfig;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

/** Resets the database to a known state using JDBC directly (no external tools). */
public class ResetDatabase {

  /**
   * Hash of the seed admin's password, computed once: a default-cost BCrypt per reset was most of
   * what the reset took. The cost travels inside the hash, so at the minimum every admin sign-in of
   * the suite is cheaper too, and the app verifies it the same way.
   */
  private static final String ADMIN_PASSWORD_HASH = new BCryptPasswordEncoder(4).encode("password");

  private ResetDatabase() {}

  /** Deletes all users and seeds the default admin user via JDBC. */
  public static void cleanDatabase() {
    requireE2eDatabase();

    String[] statements = {
      // Hibernate creó `type` con un CHECK que enumera los valores del enum al nacer la
      // tabla, y hbm2ddl=update nunca lo actualiza: agregar tipos (PLAN_INVITATION, JOIN_REQUESTED)
      // inserta filas que violan el viejo y tumba requestToJoin/inviteParticipant enteros. Se
      // suelta antes de limpiar; el CHECK no vuelve porque update no crea constraints en tablas
      // existentes.
      "ALTER TABLE IF EXISTS notifications DROP CONSTRAINT IF EXISTS notifications_type_check",
      // Los guardados referencian users: si un E2E deja uno, el DELETE FROM users de este
      // reset muere por FK. Las paradas van primero porque referencian plan_bookmarks.
      "DELETE FROM plan_bookmark_places",
      "DELETE FROM plan_bookmarks",
      "DELETE FROM plan_join_requests",
      "DELETE FROM plan_banned_users",
      "DELETE FROM plan_invitations",
      "DELETE FROM plan_editors",
      "DELETE FROM plan_participants",
      "DELETE FROM plan_ratings",
      // Las calificaciones referencian plan y user: las borro primero para no dejar la
      // limpieza atrapada por la FK (mismo cuidado que plan_places).
      "DELETE FROM plan_places",
      // Places no se borra: SampleDataSeeder solo corre una vez por JVM, y el server
      // arranca antes que cualquier test, asi que un DELETE aca dejaria la base de E2E sin
      // dataset para siempre. El ABM E2E limpia el lugar que crea; el seed queda intacto.
      // Lo creado desde el importador si: tiene identidad de OSM, y el dataset no.
      "DELETE FROM places WHERE external_id IS NOT NULL",
      "DELETE FROM plans",
      // Lo guardado desde Overpass: el importador lo pinta desde aca, asi que un residuo de
      // otro test cambiaria la lista que el E2E espera. No hay FK: el orden es libre.
      "DELETE FROM poi",
      "DELETE FROM poi_zone",
      // La relacion follower/followed apunta a users: sin este DELETE, borrar users
      // falla por FK en cuanto un E2E dejo una relacion (el test siguiente moriria en el reset,
      // no en el flujo).
      "DELETE FROM follows",
      // Lo mismo con las notificaciones: recipient/actor apuntan a users y el tipo viaja
      // como varchar; se borra antes de follows/users para no atrapar el reset por la FK.
      "DELETE FROM notifications",
      "DELETE FROM users",
      // ResetDatabase habla SQL directo: los nombres mapean a firstname/lastname,
      // tal como Hibernate creó la tabla. El perfil público muestra el nombre del
      // dueño: sin nombres, la vista cae al círculo de iniciales y los E2E de perfil no
      // tienen "Admin Test" qué mirar. El id es un UUIDv7 fijo: la PK no la
      // genera la secuencia y el seed necesita su propio valor.
      "INSERT INTO users(id, email, password, role, active, firstname, lastname) " +
      "VALUES('0192f0a1-0000-7000-8000-0000000000aa', 'test@unlam.edu.ar', '" +
      ADMIN_PASSWORD_HASH +
      "', 'ADMIN', TRUE, 'Admin', 'Test') ON CONFLICT (email) DO NOTHING",
    };

    try (
      Connection connection = openConnection();
      Statement statement = connection.createStatement()
    ) {
      for (String sql : statements) {
        statement.addBatch(sql);
      }
      statement.executeBatch();
    } catch (SQLException e) {
      // Swallowing this left the suite green against a dirty database: a foreign key added by a
      // later task makes DELETE FROM users throw, and every test then ran on stale rows.
      throw new IllegalStateException("Could not reset the E2E database: " + e.getMessage(), e);
    }
  }

  /**
   * Deja un POI ya guardado, sin pasar por Overpass. Con eso el E2E puede probar lo que de verdad
   * cambió: la vista pinta desde la base al entrar y al recargar, sin una sola consulta.
   *
   * <p>{@code source_key} es la misma identidad que arma {@code MapPoi.sourceKeyOf}
   * ({@code osm:<type>/<id>}), y el id es fijo porque la PK no la genera la base.
   */
  public static void seedPoi(
    String name,
    double latitude,
    double longitude,
    String tagKey,
    String tagValue
  ) {
    requireE2eDatabase();
    String sql =
      "INSERT INTO poi(id, source_key, osm_type, osm_id, tag_key, tag_value, name, latitude," +
      " longitude, category, status) VALUES('0192f0a1-0000-7000-8000-0000000000bb'," +
      " 'osm:node/9001', 'node', 9001, '" +
      tagKey +
      "', '" +
      tagValue +
      "', '" +
      name.replace("'", "''") +
      "', " +
      latitude +
      ", " +
      longitude +
      ", 'RESTAURANT', 'ACTIVE') ON CONFLICT (id) DO NOTHING";

    try (
      Connection connection = openConnection();
      Statement statement = connection.createStatement()
    ) {
      statement.execute(sql);
    } catch (SQLException e) {
      throw new IllegalStateException("Could not seed the E2E POI: " + e.getMessage(), e);
    }
  }

  /**
   * Deja vigente un link de recuperación con un token conocido: el de verdad solo sale por correo.
   * Se guarda como lo hace la app, con el hash del token y la huella de la cuenta (correo y
   * contraseña actuales), y reemplaza al que la cuenta tuviera.
   */
  public static void seedPasswordReset(String email, String token) {
    requireE2eDatabase();
    String sql =
      "INSERT INTO password_resets(user_id, token_hash, account_hash, requested_at, expires_at)" +
      " SELECT id, encode(sha256(convert_to(?, 'UTF8')), 'hex')," +
      " encode(sha256(convert_to(email || chr(10) || password, 'UTF8')), 'hex')," +
      " now(), now() + interval '30 minutes' FROM users WHERE email = ?" +
      " ON CONFLICT (user_id) DO UPDATE SET token_hash = excluded.token_hash," +
      " account_hash = excluded.account_hash," +
      " requested_at = excluded.requested_at, expires_at = excluded.expires_at";
    try (
      Connection connection = openConnection();
      PreparedStatement statement = connection.prepareStatement(sql)
    ) {
      statement.setString(1, token);
      statement.setString(2, email);
      if (statement.executeUpdate() != 1) {
        throw new IllegalStateException("No account to seed a password reset for: " + email);
      }
    } catch (SQLException e) {
      throw new IllegalStateException("Could not seed the password reset: " + e.getMessage(), e);
    }
  }

  /** Desactiva una cuenta como lo haría un admin. */
  public static void deactivate(String email) {
    requireE2eDatabase();
    try (
      Connection connection = openConnection();
      PreparedStatement statement = connection.prepareStatement(
        "UPDATE users SET active = false WHERE email = ?"
      )
    ) {
      statement.setString(1, email);
      if (statement.executeUpdate() != 1) {
        throw new IllegalStateException("No account to deactivate: " + email);
      }
    } catch (SQLException e) {
      throw new IllegalStateException("Could not deactivate: " + e.getMessage(), e);
    }
  }

  /** El link de la invitación pendiente de una cuenta: el de verdad solo sale por correo. */
  public static String invitationLinkOf(String email) {
    requireE2eDatabase();
    String sql =
      "SELECT '/plans/' || i.plan_id || '/invitations/' || i.token || '/accept'" +
      " FROM plan_invitations i JOIN users u ON u.id = i.recipient_id WHERE u.email = ?";
    try (
      Connection connection = openConnection();
      PreparedStatement statement = connection.prepareStatement(sql)
    ) {
      statement.setString(1, email);
      try (ResultSet links = statement.executeQuery()) {
        if (!links.next()) throw new IllegalStateException("No invitation for: " + email);
        return links.getString(1);
      }
    } catch (SQLException e) {
      throw new IllegalStateException("Could not read the invitation: " + e.getMessage(), e);
    }
  }

  /** Todo el texto guardado: lo que escribió una persona o vino con el catálogo. */
  public static List<String> storedTexts() {
    requireE2eDatabase();
    String columns =
      "SELECT table_name, column_name FROM information_schema.columns" +
      " WHERE table_schema = 'public' AND data_type IN ('character varying', 'text')";
    try (
      Connection connection = openConnection();
      Statement statement = connection.createStatement()
    ) {
      List<String> queries = new ArrayList<>();
      try (ResultSet column = statement.executeQuery(columns)) {
        while (column.next()) {
          queries.add(
            "SELECT DISTINCT \"" + column.getString(2) + "\" FROM \"" + column.getString(1) + "\""
          );
        }
      }
      List<String> texts = new ArrayList<>();
      for (String query : queries) {
        try (ResultSet values = statement.executeQuery(query)) {
          while (values.next()) {
            if (values.getString(1) != null) texts.add(values.getString(1));
          }
        }
      }
      return texts;
    } catch (SQLException e) {
      throw new IllegalStateException("Could not read the stored texts: " + e.getMessage(), e);
    }
  }

  /** El primer valor de una consulta, con sus {@code ?} puestos en orden. */
  public static String value(String sql, String... params) {
    requireE2eDatabase();
    try (
      Connection connection = openConnection();
      PreparedStatement statement = prepare(connection, sql, params);
      ResultSet found = statement.executeQuery()
    ) {
      if (!found.next()) throw new IllegalStateException("No row for: " + sql);
      return found.getString(1);
    } catch (SQLException e) {
      throw new IllegalStateException("Could not read: " + e.getMessage(), e);
    }
  }

  /** Para dejar un estado que la app no permite armar, como un plan que ya pasó. */
  public static void update(String sql, String... params) {
    requireE2eDatabase();
    try (
      Connection connection = openConnection();
      PreparedStatement statement = prepare(connection, sql, params)
    ) {
      if (statement.executeUpdate() == 0) {
        throw new IllegalStateException("No row changed by: " + sql);
      }
    } catch (SQLException e) {
      throw new IllegalStateException("Could not update: " + e.getMessage(), e);
    }
  }

  private static PreparedStatement prepare(Connection connection, String sql, String... params)
    throws SQLException {
    PreparedStatement statement = connection.prepareStatement(sql);
    for (int index = 0; index < params.length; index++) {
      statement.setString(index + 1, params[index]);
    }
    return statement;
  }

  /**
   * Refuses to wipe anything that is not recognisably an E2E database. The E2E suite has no
   * database of its own yet, so it points at whatever DB_NAME says -- on a developer machine that
   * is usually the same database the app is being developed against, and DELETE FROM users there
   * destroys real work.
   */
  private static void requireE2eDatabase() {
    String database = EnvironmentConfig.dbName().toLowerCase();
    if (!database.contains("e2e")) {
      throw new IllegalStateException(
        "Refusing to reset database '" +
        EnvironmentConfig.dbName() +
        "': its name does not contain 'e2e'. Point DB_NAME at an E2E database, or rename" +
        " the one in use, before running the E2E suite."
      );
    }
  }

  private static Connection openConnection() throws SQLException {
    java.util.Properties props = new java.util.Properties();
    props.setProperty("user", EnvironmentConfig.dbUser());
    props.setProperty("password", EnvironmentConfig.dbPassword());
    EnvironmentConfig.pinTimeZoneToUtc();
    return DriverManager.getConnection(EnvironmentConfig.databaseUrl(), props);
  }
}
