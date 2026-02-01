package ru.forgear.mainai.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Fixes schema issues that Hibernate ddl-auto doesn't handle,
 * such as changing NOT NULL columns to nullable.
 */
@Component
@Slf4j
@RequiredArgsConstructor
public class SchemaFixRunner implements ApplicationRunner {

    private final JdbcTemplate jdbcTemplate;

    @Override
    public void run(ApplicationArguments args) {
        fixMovesTypeColumn();
    }

    private void fixMovesTypeColumn() {
        try {
            // Check if the column exists and is not nullable
            String checkSql = """
                SELECT is_nullable
                FROM information_schema.columns
                WHERE table_name = 'moves' AND column_name = 'type'
                """;

            String isNullable = jdbcTemplate.queryForObject(checkSql, String.class);

            if ("NO".equals(isNullable)) {
                log.info("Altering moves.type column to allow NULL values...");
                jdbcTemplate.execute("ALTER TABLE moves ALTER COLUMN type DROP NOT NULL");
                log.info("Successfully altered moves.type column");
            }
        } catch (Exception e) {
            // Table might not exist yet, that's fine
            log.debug("Could not check/fix moves.type column: {}", e.getMessage());
        }
    }
}
