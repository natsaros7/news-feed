package org.poc.newsfeed.post.adapter.out.persistence;

import java.sql.SQLException;
import java.util.function.Supplier;
import org.poc.newsfeed.post.domain.UnknownUserException;
import org.springframework.dao.DataIntegrityViolationException;

/** Every foreign key in this schema points to users, so breaking one means that the user does not exist. */
final class ForeignKeys {

    private static final String FOREIGN_KEY_VIOLATION = "23503";

    private ForeignKeys() {
    }

    static <T> T unknownUserIfBroken(final Supplier<T> insert) {
        try {
            return insert.get();
        } catch (final DataIntegrityViolationException e) {
            if (e.getRootCause() instanceof final SQLException sql
                    && FOREIGN_KEY_VIOLATION.equals(sql.getSQLState())) {
                throw new UnknownUserException();
            }
            throw e;
        }
    }
}
