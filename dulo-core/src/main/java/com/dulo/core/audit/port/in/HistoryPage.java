package com.dulo.core.audit.port.in;

import com.dulo.core.related.port.in.RelatedRecords;
import com.dulo.core.related.port.in.TreeSummary;
import com.dulo.core.related.port.in.UserSummary;
import com.dulo.domain.audit.ChangeEvent;
import com.dulo.domain.shared.CursorPage;
import com.dulo.domain.tree.TreeId;
import com.dulo.domain.user.UserId;

import java.util.Map;
import java.util.Objects;

/**
 * A page of changes, with the names of who made them and of what they are about, read in the same
 * unit of work.
 *
 * @param related summaries of the changed records and of the records the changes name, of the types
 *     the caller may view; deleted records in their last state
 * @param users the users who made the changes, and the users the changes are about
 * @param trees the tree, if changes are about it
 */
public record HistoryPage(
        CursorPage<ChangeEvent> changes,
        RelatedRecords related,
        Map<UserId, UserSummary> users,
        Map<TreeId, TreeSummary> trees) {

    public HistoryPage {
        Objects.requireNonNull(changes, "changes");
        Objects.requireNonNull(related, "related");
        users = Map.copyOf(users);
        trees = Map.copyOf(trees);
    }
}
