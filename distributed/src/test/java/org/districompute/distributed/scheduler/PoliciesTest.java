package org.districompute.distributed.scheduler;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class PoliciesTest {

    @Test
    void builtInCoversEveryPolicyNameOnce() {
        List<PolicyName> names = Policies.builtIn().stream().map(SchedulingPolicy::name).toList();
        assertEquals(Arrays.asList(PolicyName.values()), names);
    }

    @Test
    void returnsFreshPoliciesSoStateIsNotShared() {
        assertEquals(false, Policies.builtIn().get(0) == Policies.builtIn().get(0));
    }
}
