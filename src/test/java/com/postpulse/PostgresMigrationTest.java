package com.postpulse;

import com.postpulse.repository.CategoryRepository;
import com.postpulse.repository.CommentRepository;
import com.postpulse.repository.PostRepository;
import com.postpulse.repository.RoleRepository;
import com.postpulse.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Runs the real Flyway migrations against PostgreSQL (not H2) so MySQL/Postgres
 * dialect drift is caught in CI. Skipped automatically when Docker is unavailable.
 */
@SpringBootTest
@ActiveProfiles("dev")
@Testcontainers(disabledWithoutDocker = true)
class PostgresMigrationTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16")
            .withDatabaseName("postpulse")
            .withUsername("postpulse")
            .withPassword("postpulse");

    @DynamicPropertySource
    static void datasourceProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
    }

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private PostRepository postRepository;

    @Autowired
    private CommentRepository commentRepository;

    @Test
    void flywayMigrationsApplyAndHibernateValidatesSchema() {
        Integer applied = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM flyway_schema_history WHERE success = true", Integer.class);
        assertThat(applied).isEqualTo(3);
    }

    @Test
    void demoSeederPopulatesExpectedRows() {
        assertThat(roleRepository.count()).isEqualTo(2);
        assertThat(userRepository.count()).isEqualTo(3);
        assertThat(categoryRepository.count()).isEqualTo(5);
        assertThat(postRepository.count()).isEqualTo(11);
        assertThat(commentRepository.count()).isEqualTo(22);
    }
}
