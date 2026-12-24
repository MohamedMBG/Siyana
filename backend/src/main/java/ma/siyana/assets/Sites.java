package ma.siyana.assets;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import ma.siyana.identity.AuditTrail;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class Sites {
    private final JdbcClient jdbc;
    private final AuditTrail audit;

    Sites(JdbcClient jdbc, AuditTrail audit) {
        this.jdbc = jdbc;
        this.audit = audit;
    }

    static final class NotFound extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }

    static final class SiteCodeTaken extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }

    static final class LineCodeTaken extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }

    record Line(UUID id, String code, String name) {}

    record CreatedLine(UUID id, String code, String name, UUID siteId) {}

    record Site(UUID id, String code, String name, List<Line> lines) {
        Site {
            lines = List.copyOf(lines);
        }

        @Override
        public List<Line> lines() {
            return List.copyOf(lines);
        }
    }

    List<Site> list() {
        return query(null);
    }

    /** Only the given sites, so a business read never widens beyond the caller's sites. */
    List<Site> list(Set<UUID> only) {
        return only.isEmpty() ? List.of() : query(only);
    }

    /** One query, so a line created concurrently never appears without its site. */
    private List<Site> query(Set<UUID> only) {
        var sites = new LinkedHashMap<UUID, Site>();
        var lines = new LinkedHashMap<UUID, List<Line>>();
        jdbc.sql(
                        """
                        SELECT s.id, s.code, s.name,
                               l.id AS line_id, l.code AS line_code, l.name AS line_name
                        FROM siyana.sites AS s
                        LEFT JOIN siyana.production_lines AS l ON l.site_id = s.id
                        """
                                + (only == null ? "" : "WHERE s.id IN (:only) ")
                                + "ORDER BY s.code, l.code")
                .param("only", only)
                .query(row -> {
                    UUID site = row.getObject("id", UUID.class);
                    if (!sites.containsKey(site)) {
                        sites.put(
                                site,
                                new Site(
                                        site,
                                        row.getString("code"),
                                        row.getString("name"),
                                        List.of()));
                        lines.put(site, new ArrayList<>());
                    }
                    UUID line = row.getObject("line_id", UUID.class);
                    if (line != null) {
                        lines.get(site)
                                .add(
                                        new Line(
                                                line,
                                                row.getString("line_code"),
                                                row.getString("line_name")));
                    }
                });
        return sites.values().stream()
                .map(site -> new Site(site.id(), site.code(), site.name(), lines.get(site.id())))
                .toList();
    }

    @Transactional
    Site create(UUID actor, String code, String name) {
        UUID id = UUID.randomUUID();
        try {
            jdbc.sql("INSERT INTO siyana.sites (id, code, name) VALUES (:id, :code, :name)")
                    .param("id", id)
                    .param("code", code)
                    .param("name", name)
                    .update();
        } catch (DuplicateKeyException taken) {
            throw new SiteCodeTaken();
        }
        audit.record(actor, "SITE_CREATED", "SITE", id, Map.of("code", code, "name", name));
        return new Site(id, code, name, List.of());
    }

    @Transactional
    CreatedLine createLine(UUID actor, UUID site, String code, String name) {
        UUID id = UUID.randomUUID();
        int created;
        try {
            created =
                    jdbc.sql(
                                    """
                                    INSERT INTO siyana.production_lines (id, site_id, code, name)
                                    SELECT :id, s.id, :code, :name FROM siyana.sites AS s
                                    WHERE s.id = :site
                                    """)
                            .param("id", id)
                            .param("site", site)
                            .param("code", code)
                            .param("name", name)
                            .update();
        } catch (DuplicateKeyException taken) {
            throw new LineCodeTaken();
        }
        if (created == 0) {
            throw new NotFound();
        }
        audit.record(
                actor,
                "LINE_CREATED",
                "LINE",
                id,
                Map.of("code", code, "name", name, "siteId", site));
        return new CreatedLine(id, code, name, site);
    }
}
