// Copyright 2026 Stanislav Makarov and contributors
// SPDX-License-Identifier: Apache-2.0

package com.digitilius.jmixsse;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import javax.sql.DataSource;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Component;

/**
 * Append-only delivery journal (table {@code JSSE_EVENT}) on plain JDBC over the main data source.
 * Records are never updated; they are only deleted in bulk when they expire.
 */
@Component("jsse_SseJournal")
public class SseJournal {

    /** Key of the transaction-level advisory lock that serializes appends ("jmixsse1"). */
    static final long APPEND_LOCK_KEY = 0x6A6D697873736531L;

    private static final String COLUMNS = "ID, CREATED_AT, EVENT_TYPE, TENANT_ID, USER_ID, TOPIC, PAYLOAD";

    private static final RowMapper<SseEvent> ROW_MAPPER = SseJournal::mapRow;

    private final JdbcTemplate jdbc;
    private volatile @Nullable Boolean postgres;

    public SseJournal(DataSource dataSource) {
        this.jdbc = new JdbcTemplate(dataSource);
    }

    /**
     * Takes the append lock until the end of the current transaction (PostgreSQL only). Appends then commit
     * in id order, so a replay after a given id never misses a record committed later with a smaller id.
     * On other databases (HSQLDB in tests) this is a no-op.
     */
    public void lockForAppend() {
        if (isPostgres()) {
            jdbc.query("select pg_advisory_xact_lock(?)", rs -> null, APPEND_LOCK_KEY);
        }
    }

    public SseEvent append(Instant createdAt, String type, @Nullable String tenantId, @Nullable String userId,
                           @Nullable String topic, String payload, @Nullable String idempotencyKey) {
        GeneratedKeyHolder keys = new GeneratedKeyHolder();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement(
                    "insert into JSSE_EVENT (CREATED_AT, EVENT_TYPE, TENANT_ID, USER_ID, TOPIC, PAYLOAD, "
                            + "IDEMPOTENCY_KEY) values (?, ?, ?, ?, ?, ?, ?)",
                    Statement.RETURN_GENERATED_KEYS);
            ps.setObject(1, OffsetDateTime.ofInstant(createdAt, ZoneOffset.UTC));
            ps.setString(2, type);
            ps.setString(3, tenantId);
            ps.setString(4, userId);
            ps.setString(5, topic);
            ps.setString(6, payload);
            ps.setString(7, idempotencyKey);
            return ps;
        }, keys);
        return new SseEvent(generatedId(keys), createdAt, type, tenantId, userId, topic, payload);
    }

    public Optional<SseEvent> findById(long id) {
        return jdbc.query("select " + COLUMNS + " from JSSE_EVENT where ID = ?", ROW_MAPPER, id)
                .stream().findFirst();
    }

    public Optional<SseEvent> findByIdempotencyKey(String key) {
        return jdbc.query("select " + COLUMNS + " from JSSE_EVENT where IDEMPOTENCY_KEY = ?", ROW_MAPPER, key)
                .stream().findFirst();
    }

    /** Records with id greater than {@code afterId}, in id order, at most {@code limit}. */
    public List<SseEvent> findAfter(long afterId, int limit) {
        return jdbc.query(con -> {
            PreparedStatement ps = con.prepareStatement(
                    "select " + COLUMNS + " from JSSE_EVENT where ID > ? order by ID");
            ps.setLong(1, afterId);
            ps.setMaxRows(limit);
            return ps;
        }, ROW_MAPPER);
    }

    /** Deletes records created before {@code threshold}; returns the number of deleted records. */
    public int deleteCreatedBefore(Instant threshold) {
        return jdbc.update("delete from JSSE_EVENT where CREATED_AT < ?",
                OffsetDateTime.ofInstant(threshold, ZoneOffset.UTC));
    }

    private boolean isPostgres() {
        Boolean value = postgres;
        if (value == null) {
            String product = jdbc.execute((ConnectionCallback<String>) c -> c.getMetaData().getDatabaseProductName());
            value = product != null && product.toLowerCase().contains("postgresql");
            postgres = value;
        }
        return value;
    }

    private static long generatedId(GeneratedKeyHolder keys) {
        // PostgreSQL returns all columns (lower case), HSQLDB the identity column (upper case).
        for (Map<String, Object> row : keys.getKeyList()) {
            for (Map.Entry<String, Object> e : row.entrySet()) {
                if ("id".equalsIgnoreCase(e.getKey()) && e.getValue() instanceof Number n) {
                    return n.longValue();
                }
            }
        }
        throw new IllegalStateException("No generated id returned for JSSE_EVENT");
    }

    private static SseEvent mapRow(ResultSet rs, int rowNum) throws SQLException {
        return new SseEvent(
                rs.getLong("ID"),
                rs.getObject("CREATED_AT", OffsetDateTime.class).toInstant(),
                rs.getString("EVENT_TYPE"),
                rs.getString("TENANT_ID"),
                rs.getString("USER_ID"),
                rs.getString("TOPIC"),
                rs.getString("PAYLOAD"));
    }
}
