package com.dulo.adapter.rest.admin;

import com.dulo.core.access.port.in.ManageUsersUseCase.UserList;
import com.dulo.domain.user.UserStatus;

import io.swagger.v3.oas.annotations.media.Schema;

import org.jspecify.annotations.Nullable;

import java.util.List;

/** One page of users. Read the next page by passing {@code next} as the {@code after} parameter. */
record UserPageResponse(
        List<AdminUserResponse> items,
        @Schema(
                        description =
                                "Opaque cursor of the next page: pass it as `after`. Null on the"
                                        + " last page.")
                @Nullable String next,
        @Schema(
                        description =
                                "How many users match every filter but `status`, per status."
                                        + " Without filters, the totals.")
                Counts counts,
        @Schema(description = "How many users match the filters, on all pages.") long total) {

    static UserPageResponse from(final UserList list) {
        return new UserPageResponse(
                list.page().items().stream().map(AdminUserResponse::from).toList(),
                list.page().next(),
                new Counts(
                        list.counts().get(UserStatus.PENDING),
                        list.counts().get(UserStatus.ACTIVE),
                        list.counts().get(UserStatus.DISABLED)),
                list.page().total());
    }

    @Schema(name = "UserCounts")
    record Counts(long pending, long active, long disabled) {}
}
