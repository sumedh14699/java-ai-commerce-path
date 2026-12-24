package dev.commercepath.commerce.catalogue;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Temporary: prints facts about PostgreSQL that the lesson's claims depend on. Removed before merging. */
@Testcontainers(disabledWithoutDocker = true)
class CatalogueDiscoveryTest {

    final JdbcTemplate jdbc = CatalogueDb.jdbc();

    void show(String sql) {
        try {
            System.out.println("DISCOVERY " + sql + " => " + jdbc.queryForObject(sql, String.class));
        } catch (org.springframework.dao.DataAccessException e) {
            System.out.println("DISCOVERY " + sql + " => ERROR " + e.getMostSpecificCause().getMessage());
        }
    }

    void run(String sql) {
        try {
            jdbc.execute(sql);
            System.out.println("DISCOVERY " + sql + " => OK");
        } catch (org.springframework.dao.DataAccessException e) {
            System.out.println("DISCOVERY " + sql + " => ERROR " + e.getMostSpecificCause().getMessage());
        }
    }

    @Test
    void print() {
        show("SELECT version()");
        show("SELECT to_tsvector('english', 'Up Trail Runner')::text");
        for (String word : List.of("up", "on", "off", "over", "under", "out", "all", "just", "more", "very")) {
            show("SELECT websearch_to_tsquery('english', '" + word + "')::text");
        }
        show("SELECT numnode(websearch_to_tsquery('english', 'up'))::text");
        show("SELECT (to_tsvector('english', 'Up shoes') @@ websearch_to_tsquery('english', 'up'))::text");
        show("SELECT (to_tsvector('english', 'Up shoes') @@ websearch_to_tsquery('english', 'up shoes'))::text");
        show("SELECT websearch_to_tsquery('english', 'up shoes')::text");
        show("SELECT to_tsvector('simple', 'Up Trail Runner')::text");
        show("SELECT websearch_to_tsquery('english', 'TR-2')::text");
        show("SELECT to_tsvector('english', 'Trail Runner TR-2')::text");
        show("SELECT (to_tsvector('english', 'Trail Runner TR-2') @@ websearch_to_tsquery('english', 'TR-2'))::text");
        show("SELECT (to_tsvector('english', 'Trail Runner TR-2') @@ websearch_to_tsquery('english', 'TR2'))::text");
        show("SELECT (to_tsvector('english', 'Trail Runner TR2') @@ websearch_to_tsquery('english', 'TR-2'))::text");
        show("SELECT to_tsvector('english', 'TR2-BLK-9')::text");
        show("SELECT websearch_to_tsquery('english', 'TR2-BLK-9')::text");
        show("SELECT websearch_to_tsquery('english', 'black running shoes')::text");
        show("SELECT to_tsvector('english', 'Trail Runner 2 Stride running shoes black navy')::text");
        run("CREATE TEMP TABLE g1 (a text, b tsvector GENERATED ALWAYS AS (to_tsvector(a)) STORED)");
        run("CREATE TEMP TABLE g2 (a text, b text GENERATED ALWAYS AS (concat_ws(' ', a, a)) STORED)");
        run("CREATE TEMP TABLE g3 (a text, b text GENERATED ALWAYS AS ((SELECT max(code) FROM catalogue_products))"
                + " STORED)");
        run("CREATE TEMP TABLE g4 (a text, b text GENERATED ALWAYS AS (a || ' ' || a))");
        run("CREATE TEMP TABLE g5 (a text, b text GENERATED ALWAYS AS (a || ' ' || a) STORED)");
        run("CREATE TEMP TABLE u1 (p text, s text, c text, UNIQUE (p, s, c));"
                + " INSERT INTO u1 VALUES ('BOT1', NULL, 'red'), ('BOT1', NULL, 'red')");
        run("CREATE TEMP TABLE u2 (p text, s text, c text, UNIQUE NULLS NOT DISTINCT (p, s, c));"
                + " INSERT INTO u2 VALUES ('BOT1', NULL, 'red'), ('BOT1', NULL, 'red')");
        show("SELECT (to_tsvector('english', 'red') @@ ''::tsquery)::text");
        show("SELECT ts_rank(to_tsvector('english', 'running shoes red'), websearch_to_tsquery('english', 'running shoe'))::text");
        show("SELECT ts_rank(to_tsvector('english', 'Trail Runner 2 Stride running shoes black'), websearch_to_tsquery('english', 'running shoe'))::text");
        show("SELECT ts_rank(to_tsvector('english', 'Steel Bottle Stride water bottles red'), websearch_to_tsquery('english', 'red'))::text");
        show("SELECT ts_rank(to_tsvector('english', 'Ridge 3 Up running shoes red'), websearch_to_tsquery('english', 'red'))::text");
        show("SELECT ('10' < '9')::text");
    }
}
