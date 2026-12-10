package com.ssafy.bu0305.batch.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Types;
import java.util.function.Supplier;
import javax.sql.DataSource;

import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class MysqlNamedLock {

    private final DataSource dataSource;

    public <T> T withLock(String name, int waitSeconds, Supplier<T> onBusy, Supplier<T> action) {
        try (Connection connection = dataSource.getConnection()) {
            int acquired = query(connection, "SELECT GET_LOCK(?, ?)", name, waitSeconds);
            if (acquired == 0) {
                return onBusy.get();
            }
            if (acquired != 1) {
                throw failure();
            }
            try (AutoCloseable release = () -> release(connection, name)) {
                return action.get();
            } catch (RuntimeException e) {
                throw e;
            } catch (Exception e) {
                throw failure();
            }
        } catch (SQLException e) {
            throw failure();
        }
    }

    private void release(Connection connection, String name) {
        try {
            if (query(connection, "SELECT RELEASE_LOCK(?)", name, null) == 1) {
                return;
            }
        } catch (SQLException ignored) {
            // Abort the physical session before it can return a held lock to the pool.
        }
        try {
            connection.abort(Runnable::run);
        } catch (SQLException ignored) {
            // The original lock failure is reported below.
        }
        throw failure();
    }

    private int query(Connection connection, String sql, String name, Integer waitSeconds) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, name);
            if (waitSeconds != null) {
                statement.setObject(2, waitSeconds, Types.INTEGER);
            }
            try (var rows = statement.executeQuery()) {
                if (rows.next()) {
                    int value = rows.getInt(1);
                    if (!rows.wasNull()) {
                        return value;
                    }
                }
                throw new SQLException("Named lock returned no result");
            }
        }
    }

    private DataAccessResourceFailureException failure() {
        return new DataAccessResourceFailureException("Briefing named lock failed");
    }
}
