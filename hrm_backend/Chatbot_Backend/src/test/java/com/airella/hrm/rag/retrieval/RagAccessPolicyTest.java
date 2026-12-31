package com.airella.hrm.rag.retrieval;

import com.airella.hrm.rag.entity.AccessScope;
import com.airella.hrm.security.UserContext;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class RagAccessPolicyTest {

    private final RagAccessPolicy policy = new RagAccessPolicy();
    private final UserContext employee = new UserContext("jwt", 7L, "e@test.com", "EMPLOYEE");
    private final UserContext hr = new UserContext("jwt", 2L, "hr@test.com", "HR_MANAGER");
    private final UserContext admin = new UserContext("jwt", 1L, "a@test.com", "ADMIN");

    @Test
    void employeeSeesOnlyGeneralDocuments() {
        assertThat(policy.allowedScopes(employee, "EMPLOYEE")).containsExactly(AccessScope.ALL_EMPLOYEES);
    }

    @Test
    void employeeClaimingHrAreaStillSeesOnlyGeneralDocuments() {
        assertThat(policy.allowedScopes(employee, "HR")).containsExactly(AccessScope.ALL_EMPLOYEES);
        assertThat(policy.allowedScopes(employee, "ADMIN")).containsExactly(AccessScope.ALL_EMPLOYEES);
    }

    @Test
    void hrManagerSeesHrDocumentsOnlyInTheHrArea() {
        assertThat(policy.allowedScopes(hr, "HR"))
                .containsExactlyInAnyOrder(AccessScope.ALL_EMPLOYEES, AccessScope.HR_ONLY);
        assertThat(policy.allowedScopes(hr, "EMPLOYEE")).containsExactly(AccessScope.ALL_EMPLOYEES);
    }

    @Test
    void hrManagerNeverSeesAdminOnlyDocuments() {
        assertThat(policy.allowedScopes(hr, "ADMIN")).doesNotContain(AccessScope.ADMIN_ONLY);
    }

    @Test
    void adminSeesEverythingInTheAdminArea() {
        assertThat(policy.allowedScopes(admin, "ADMIN")).containsExactlyInAnyOrder(
                AccessScope.ALL_EMPLOYEES, AccessScope.HR_ONLY, AccessScope.ADMIN_ONLY);
        assertThat(policy.allowedScopes(admin, "EMPLOYEE")).containsExactly(AccessScope.ALL_EMPLOYEES);
    }

    @Test
    void recruiterAreaSeesOnlyGeneralDocuments() {
        assertThat(policy.allowedScopes(hr, "RECRUITER")).containsExactly(AccessScope.ALL_EMPLOYEES);
    }

    @Test
    void missingUserOrAreaGetsNothing() {
        assertThat(policy.allowedScopes(null, "HR")).isEmpty();
        assertThat(policy.allowedScopes(hr, null)).isEmpty();
        assertThat(policy.allowedScopes(hr, " ")).isEmpty();
    }
}