package com.dulo.core.audit.service;

import com.dulo.core.access.service.AccessPolicy;
import com.dulo.core.access.service.Grant;
import com.dulo.core.audit.port.in.HistoryPage;
import com.dulo.core.audit.port.in.QueryAuditLogUseCase;
import com.dulo.core.audit.port.out.ChangeEventRepository;
import com.dulo.core.related.service.HistoryRelatedReader;
import com.dulo.core.shared.port.in.PageRequest;
import com.dulo.core.shared.port.out.UnitOfWork;
import com.dulo.domain.access.Access;
import com.dulo.domain.access.AccessDeniedException;
import com.dulo.domain.audit.ChangeEventQuery;
import com.dulo.domain.audit.ChangeSort;
import com.dulo.domain.audit.EntityType;
import com.dulo.domain.feature.Feature;
import com.dulo.domain.user.Actor;
import com.dulo.domain.user.UserId;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

public class AuditLogService implements QueryAuditLogUseCase {

    private final ChangeEventRepository events;
    private final AccessPolicy accessPolicy;
    private final HistoryRelatedReader history;
    private final UnitOfWork unitOfWork;

    public AuditLogService(
            final ChangeEventRepository events,
            final AccessPolicy accessPolicy,
            final HistoryRelatedReader history,
            final UnitOfWork unitOfWork) {
        this.events = events;
        this.accessPolicy = accessPolicy;
        this.history = history;
        this.unitOfWork = unitOfWork;
    }

    /** The types the actor may see, narrowed to the filter's type. */
    private static Set<EntityType> visibleTypes(final Actor actor, final AuditFilter filter) {
        final boolean administrator =
                actor.root() || actor.permissions().allows(Feature.ADMINISTRATION, Access.VIEW);
        final EntityType type = filter.entityType();
        if (type != null) {
            if (type.administrative() && !administrator) {
                throw new AccessDeniedException(
                        AccessDeniedException.Reason.NOT_PERMITTED,
                        "Only administrators may see changes to %ss".formatted(type.key()));
            }
            return Set.of(type);
        }
        return Arrays.stream(EntityType.values())
                .filter(t -> administrator || !t.administrative())
                .collect(Collectors.toUnmodifiableSet());
    }

    @Override
    public HistoryPage changes(
            final UserId caller, final AuditFilter filter, final PageRequest<ChangeSort> page) {
        return this.unitOfWork.read(() -> {
            final Grant grant = this.accessPolicy.grant(caller, Feature.AUDIT_LOG, Access.VIEW);
            final ChangeEventQuery query =
                    new ChangeEventQuery(
                            visibleTypes(grant.actor(), filter),
                            filter.entityId(),
                            filter.actor(),
                            filter.from(),
                            filter.to());
            return this.history.page(
                    grant, page.page(this.events.find(query, page), ChangeSort::position));
        });
    }
}
