package org.districompute.distributed.protocol;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.districompute.core.algorithm.AlgorithmRef;
import org.districompute.core.execution.ExecutionMode;
import org.districompute.core.partition.PartialResultMessage;
import org.districompute.core.partition.PartitionDescriptor;
import org.districompute.core.partition.RangeBounds;
import org.districompute.core.partition.WorkUnitMessage;
import org.districompute.core.serialization.EncodedPayload;
import org.districompute.core.serialization.SchemaVersion;

/** Small builders shared by the protocol payload tests. */
final class ProtocolFixtures {

    static final String TASK = "t1";
    static final String PARTITION = "t1/p0";
    static final String ATTEMPT = "t1/p0/a1";
    static final String WORKER = "w1";
    static final String HEX = "0123456789abcdef".repeat(4);
    static final EncodedPayload BYTES = EncodedPayload.of("raw", new byte[] {1});

    private ProtocolFixtures() {
    }

    static WorkUnitMessage workUnit(String taskId, int index, int attempt) {
        PartitionDescriptor descriptor = new PartitionDescriptor(SchemaVersion.CURRENT,
                PartitionDescriptor.idOf(taskId, index), taskId, AlgorithmRef.of("primes.count", "1.0.0"), index,
                index + 1, new RangeBounds(0, 10), "primes-count/1", true);
        return new WorkUnitMessage(descriptor, attempt, BYTES);
    }

    static PartialResultMessage partial(String partitionId, int attempt, String workerId) {
        return new PartialResultMessage(SchemaVersion.CURRENT, TASK, partitionId, 0, attempt, "primes-count/1",
                BYTES, 10, workerId);
    }

    static Envelope envelope(MessageType type, Payload payload) {
        return new Envelope(ProtocolVersion.CURRENT, type, "m1", null, Instant.EPOCH, WORKER, null, TASK, PARTITION,
                ATTEMPT, payload);
    }

    static WorkerCapabilities capabilities(Map<String, String> labels, List<AlgorithmSupport> algorithms) {
        return new WorkerCapabilities(WorkerCapabilities.SCHEMA_VERSION, "host", "Linux", "amd64", "21", "0.1",
                "0.1", 4, 1L << 30, 1L << 33, 2, 1L << 28, 1 << 20, algorithms, null, labels, false);
    }

    static AlgorithmSupport primes(ExecutionMode... modes) {
        return new AlgorithmSupport(AlgorithmRef.of("primes.count", "1.0.0"), List.of(modes));
    }
}
