package com.dulo.domain.user;

import com.dulo.domain.access.AccessLevel;
import com.dulo.domain.shared.SearchText;

import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * Which users to read. Null values and an empty list don't filter.
 *
 * @param terms folded words, see {@link SearchText#terms}, that the user's {@link User#searchKey()}
 *     must all contain
 * @param level only users with this level
 * @param providerId only users who sign in with this identity provider
 * @param status only users with this status
 */
public record UserQuery(
        List<String> terms,
        @Nullable AccessLevel level,
        @Nullable String providerId,
        @Nullable UserStatus status) {

    public UserQuery {
        terms = List.copyOf(terms);
    }

    /** No filter: all users. */
    public static UserQuery all() {
        return new UserQuery(List.of(), null, null, null);
    }

    /** The same query for users of any status. */
    public UserQuery withAnyStatus() {
        return new UserQuery(terms, level, providerId, null);
    }

    /** Whether the user matches: the rules a database query has to follow. */
    public boolean matches(final User user) {
        final String key = user.searchKey();
        return terms.stream().allMatch(key::contains)
                && (level == null || level == user.level())
                && (providerId == null || providerId.equals(user.externalIdentity().providerId()))
                && (status == null || status == user.status());
    }
}
