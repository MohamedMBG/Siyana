package ma.siyana.identity;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class Accounts {
    private final JdbcClient jdbc;
    private final Passwords passwords;
    private final AuditTrail audit;

    Accounts(JdbcClient jdbc, Passwords passwords, AuditTrail audit) {
        this.jdbc = jdbc;
        this.passwords = passwords;
        this.audit = audit;
    }

    public static final class Forbidden extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }

    static final class NotFound extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }

    static final class LastAdministrator extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }

    static final class UnknownSite extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }

    static final class EmailTaken extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }

    record Account(UUID id, String email, boolean enabled, List<Role> roles, List<UUID> siteIds) {
        Account {
            roles = List.copyOf(roles);
            siteIds = List.copyOf(siteIds);
        }

        @Override
        public List<Role> roles() {
            return List.copyOf(roles);
        }

        @Override
        public List<UUID> siteIds() {
            return List.copyOf(siteIds);
        }
    }

    /** Roles are read on every request, so a change applies to sessions already open. */
    public Set<Role> roles(UUID account) {
        var roles = EnumSet.noneOf(Role.class);
        jdbc.sql("SELECT role FROM siyana.user_roles WHERE user_id = :account")
                .param("account", account)
                .query(String.class)
                .list()
                .forEach(role -> roles.add(Role.valueOf(role)));
        return roles;
    }

    /** Site assignments are read on every request, like roles. */
    public Set<UUID> sites(UUID account) {
        return Set.copyOf(
                jdbc.sql("SELECT site_id FROM siyana.user_sites WHERE user_id = :account")
                        .param("account", account)
                        .query(UUID.class)
                        .list());
    }

    public void require(UUID account, Role role) {
        if (!roles(account).contains(role)) {
            throw new Forbidden();
        }
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public boolean hasLockedSite(UUID account, UUID site) {
        return jdbc.sql(
                        """
                        SELECT 1 FROM siyana.user_sites
                        WHERE user_id = :account AND site_id = :site FOR KEY SHARE
                        """)
                .param("account", account)
                .param("site", site)
                .query(Integer.class)
                .optional()
                .isPresent();
    }

    /** Holds the required role until the caller's mutation commits or rolls back. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void requireLocked(UUID account, Role role) {
        jdbc.sql(
                        """
                        SELECT 1 FROM siyana.user_roles
                        WHERE user_id = :account AND role = :role FOR KEY SHARE
                        """)
                .param("account", account)
                .param("role", role.name())
                .query(Integer.class)
                .optional()
                .orElseThrow(Forbidden::new);
    }

    /** Returns the account's roles when it holds at least one of {@code allowed}. */
    public Set<Role> requireOneOf(UUID account, Set<Role> allowed) {
        Set<Role> roles = roles(account);
        if (Collections.disjoint(roles, allowed)) {
            throw new Forbidden();
        }
        return roles;
    }

    /** Returns the roles read for this check, so a caller can branch on them without a reread. */
    public Set<Role> requireAnyRole(UUID account) {
        Set<Role> roles = roles(account);
        if (roles.isEmpty()) {
            throw new Forbidden();
        }
        return roles;
    }

    @Transactional(readOnly = true)
    List<Account> list() {
        return accounts(null);
    }

    @Transactional
    Account assignRoles(UUID actor, UUID account, Set<Role> roles) {
        boolean enabled =
                jdbc.sql("SELECT enabled FROM siyana.users WHERE id = :account FOR NO KEY UPDATE")
                        .param("account", account)
                        .query(Boolean.class)
                        .optional()
                        .orElseThrow(NotFound::new);
        if (enabled && !roles.contains(Role.ADMIN) && roles(account).contains(Role.ADMIN)) {
            // Locking every administrator row serialises concurrent removals.
            long others =
                    jdbc
                            .sql(
                                    """
                                    SELECT r.user_id FROM siyana.user_roles AS r
                                    JOIN siyana.users AS u ON u.id = r.user_id
                                    WHERE r.role = 'ADMIN' AND u.enabled
                                    ORDER BY r.user_id FOR UPDATE OF r
                                    """)
                            .query(UUID.class)
                            .list()
                            .stream()
                            .filter(admin -> !admin.equals(account))
                            .count();
            if (others == 0) {
                throw new LastAdministrator();
            }
        }
        // Rows of kept roles stay untouched, so a concurrent last-administrator check still sees
        // them.
        var kept = roles.stream().map(Role::name).toList();
        jdbc.sql(
                        kept.isEmpty()
                                ? "DELETE FROM siyana.user_roles WHERE user_id = :account"
                                : "DELETE FROM siyana.user_roles WHERE user_id = :account AND role NOT IN (:kept)")
                .param("account", account)
                .param("kept", kept)
                .update();
        for (Role role : roles) {
            jdbc.sql(
                            """
                            INSERT INTO siyana.user_roles (user_id, role) VALUES (:account, :role)
                            ON CONFLICT DO NOTHING
                            """)
                    .param("account", account)
                    .param("role", role.name())
                    .update();
        }
        Account assigned = accounts(account).getFirst();
        audit.record(
                actor, "ROLES_ASSIGNED", "ACCOUNT", account, Map.of("roles", assigned.roles()));
        return assigned;
    }

    /**
     * Creates an enabled account without role or site. Its temporary password is returned once and
     * only its hash is stored.
     */
    @Transactional
    Created create(UUID actor, String email) {
        String temporary = Passwords.temporary();
        UUID id = UUID.randomUUID();
        try {
            jdbc.sql(
                            """
                            INSERT INTO siyana.users (id, email, password_hash, must_change_password)
                            VALUES (:id, :email, :hash, true)
                            """)
                    .param("id", id)
                    .param("email", email)
                    .param("hash", passwords.hash(temporary))
                    .update();
        } catch (DuplicateKeyException taken) {
            throw new EmailTaken();
        }
        audit.record(actor, "ACCOUNT_CREATED", "ACCOUNT", id, Map.of("email", email));
        return new Created(new Account(id, email, true, List.of(), List.of()), temporary);
    }

    /** Serialised as the account fields plus {@code temporaryPassword}. */
    record Created(@JsonUnwrapped Account account, String temporaryPassword) {}

    /**
     * Replaces the password with a temporary one and revokes every session of the account in one
     * statement. The hash is computed before, so BCrypt holds no lock.
     */
    @Transactional
    String resetPassword(UUID actor, UUID account) {
        String temporary = Passwords.temporary();
        int reset =
                jdbc.sql(
                                """
                                WITH reset AS (
                                    UPDATE siyana.users
                                    SET password_hash = :hash, must_change_password = true
                                    WHERE id = :account RETURNING id
                                ), revoked AS (
                                    UPDATE siyana.refresh_sessions SET revoked = true
                                    WHERE user_id IN (SELECT id FROM reset) AND NOT revoked
                                )
                                SELECT count(*) FROM reset
                                """)
                        .param("hash", passwords.hash(temporary))
                        .param("account", account)
                        .query(Integer.class)
                        .single();
        if (reset == 0) {
            throw new NotFound();
        }
        audit.record(actor, "PASSWORD_RESET", "ACCOUNT", account, Map.of());
        return temporary;
    }

    @Transactional
    Account assignSites(UUID actor, UUID account, Set<UUID> sites) {
        jdbc.sql("SELECT id FROM siyana.users WHERE id = :account FOR NO KEY UPDATE")
                .param("account", account)
                .query(UUID.class)
                .optional()
                .orElseThrow(NotFound::new);
        // A concurrent command can still lock a retained assignment.
        jdbc.sql(
                        sites.isEmpty()
                                ? "DELETE FROM siyana.user_sites WHERE user_id = :account"
                                : "DELETE FROM siyana.user_sites WHERE user_id = :account AND site_id NOT IN (:kept)")
                .param("account", account)
                .param("kept", sites)
                .update();
        for (UUID site : sites) {
            try {
                jdbc.sql(
                                """
                                INSERT INTO siyana.user_sites (user_id, site_id) VALUES (:account, :site)
                                ON CONFLICT (user_id, site_id) DO NOTHING
                                """)
                        .param("account", account)
                        .param("site", site)
                        .update();
            } catch (DataIntegrityViolationException unknown) {
                // The foreign key to the sites table is the only constraint a distinct site can
                // break.
                throw new UnknownSite();
            }
        }
        Account assigned = accounts(account).getFirst();
        audit.record(
                actor, "SITES_ASSIGNED", "ACCOUNT", account, Map.of("siteIds", assigned.siteIds()));
        return assigned;
    }

    private List<Account> accounts(UUID only) {
        return jdbc.sql(
                        """
                        SELECT u.id, u.email, u.enabled, string_agg(r.role, ',') AS roles,
                               (SELECT string_agg(CAST(s.site_id AS text), ',' ORDER BY s.site_id)
                                FROM siyana.user_sites AS s WHERE s.user_id = u.id) AS sites
                        FROM siyana.users AS u
                        LEFT JOIN siyana.user_roles AS r ON r.user_id = u.id
                        WHERE CAST(:only AS uuid) IS NULL OR u.id = :only
                        GROUP BY u.id ORDER BY u.email
                        """)
                .param("only", only)
                .query((row, index) -> {
                    var roles = EnumSet.noneOf(Role.class);
                    String held = row.getString("roles");
                    if (held != null) {
                        Arrays.stream(held.split(",")).map(Role::valueOf).forEach(roles::add);
                    }
                    String sites = row.getString("sites");
                    return new Account(
                            row.getObject("id", UUID.class),
                            row.getString("email"),
                            row.getBoolean("enabled"),
                            List.copyOf(roles),
                            sites == null
                                    ? List.of()
                                    : Arrays.stream(sites.split(","))
                                            .map(UUID::fromString)
                                            .toList());
                })
                .list();
    }
}
