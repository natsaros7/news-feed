package org.poc.newsfeed.post.adapter.out.persistence;

import org.flywaydb.core.Flyway;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** A migrated Postgres of its own, without a Spring context, because jqwik does not run Spring's test extension. */
final class TestDatabase {

    static final JdbcClient JDBC = start();

    private TestDatabase() {
    }

    // Ryuk removes the container when the JVM ends
    @SuppressWarnings("resource")
    private static JdbcClient start() {
        final var postgres = new PostgreSQLContainer("postgres:19.0");
        postgres.start();
        final var dataSource = new SingleConnectionDataSource(
                postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword(), true);
        Flyway.configure().dataSource(dataSource).load().migrate();
        return JdbcClient.create(dataSource);
    }

    static void clear() {
        JDBC.sql("TRUNCATE users, follows, posts").update();
    }
}
