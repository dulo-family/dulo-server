package com.dulo.adapter.rest.error;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.http.ProblemDetail;

import java.net.URI;
import java.util.Arrays;

class ProblemTypeTest {

    @Test
    void eachTypeHasItsOwnUri() {
        assertThat(Arrays.stream(ProblemType.values()).map(ProblemType::uri))
                .doesNotHaveDuplicates()
                .allSatisfy(uri -> assertThat(uri.toString()).startsWith("urn:dulo:problem:"));
    }

    @Test
    void problemsCarryTheTypesStatusAndTitle() {
        final ProblemDetail problem = ProblemType.USER_ACTIVE.problem("Disable them first");

        assertThat(problem.getStatus()).isEqualTo(409);
        assertThat(problem.getType()).isEqualTo(URI.create("urn:dulo:problem:user-active"));
        assertThat(problem.getTitle()).isEqualTo("User active");
        assertThat(problem.getDetail()).isEqualTo("Disable them first");
    }
}
