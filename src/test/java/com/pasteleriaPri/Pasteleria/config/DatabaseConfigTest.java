package com.pasteleriaPri.Pasteleria.config;

import com.zaxxer.hikari.HikariDataSource;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The app must start on a database chosen on purpose or not start at all: falling back
 * to in-memory H2 loses every order and account on restart.
 */
class DatabaseConfigTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withConfiguration(AutoConfigurations.of(DataSourceAutoConfiguration.class));

    @Test
    void withoutProfileTheAppDoesNotStart() {
        runner.run(context -> assertThat(context).hasFailed());
    }

    @Test
    void prodWithoutDatabaseUrlDoesNotStart() {
        runner.withPropertyValues("spring.profiles.active=prod")
                .run(context -> assertThat(context).hasFailed());
    }

    @Test
    void prodUsesTheConfiguredDatabaseAndOnlyValidatesTheSchema() {
        runner.withPropertyValues(
                        "spring.profiles.active=prod",
                        "DB_URL=jdbc:mysql://db.example/pasteleria",
                        "DB_USERNAME=shop",
                        "DB_PASSWORD=secret")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    HikariDataSource dataSource = context.getBean(HikariDataSource.class);
                    assertThat(dataSource.getJdbcUrl()).isEqualTo("jdbc:mysql://db.example/pasteleria");
                    assertThat(dataSource.getUsername()).isEqualTo("shop");
                    assertThat(dataSource.getPassword()).isEqualTo("secret");
                    assertThat(context.getEnvironment().getProperty("spring.jpa.hibernate.ddl-auto"))
                            .isEqualTo("validate");
                });
    }
}
