# Algorithm plug-ins

Core finds algorithms with Java's `ServiceLoader`: every `AlgorithmProvider` on the class path contributes its
algorithms to the catalog next to the built-in ones. The application lists them under **Custom registered
algorithms**, and they get everything a built-in algorithm gets: validation, the advisor, every execution mode they
implement, verification, metrics, comparison, studies and reports.

[`plugins/collatz`](../plugins/collatz) is a complete example: `custom.collatz` finds the number up to a limit with
the longest Collatz chain, sequentially, on threads and on workers.

## Writing one

1. A Maven project that depends on `districompute-core` with `provided` scope (the application supplies Core).
2. An algorithm class:
   - `ComputeAlgorithm<I, R>` for sequential execution only: a descriptor (id, parameters with ranges and defaults,
     category, verification method, limitations), `analyze` (the workload estimate the advisor uses),
     `prepareInput`, `computeSequential`, `verify` and `summarize` (a digest of the result);
   - `PartitionedAlgorithm<I, W, P, R>` to also run on threads and workers: `plan` the partitions, `extract` the
     work of one, `computePartition`, check a partial (`partialProblem`), `aggregate`, and binary codecs for the work
     and the partial results (`NumericPayload.codec` covers arrays of numbers).
   - Optionally `withComplexity(...)` on the descriptor, so complexity studies can measure it.
3. A provider and its service file:

   ```java
   public final class CollatzProvider implements AlgorithmProvider {
       public List<ComputeAlgorithm<?, ?>> algorithms() {
           return List.of(new LongestCollatzChainAlgorithm());
       }
   }
   ```

   `src/main/resources/META-INF/services/org.districompute.core.registry.AlgorithmProvider` contains the provider's
   class name.

## Installing one

- **The application**: put the jar on its class path. In this repository the backend depends on the example
  (`backend/pom.xml`, scope `runtime`), so it is inside the application jar. For a jar built elsewhere, start the
  application with Spring Boot's `loader.path`, for example
  `java -Dloader.path=plugins/ -cp districompute.jar org.springframework.boot.loader.launch.PropertiesLauncher`.
- **Workers**: a worker only offers the algorithms on its own class path (it reports them when it registers), so add
  the jar to every worker that should run the plug-in's partitions. The standalone mode's local workers run inside
  the application and see what it sees.

Ids must be unique across Core and every plug-in (Core refuses duplicates at start-up). A plug-in's category can be
any of Core's; the application files every algorithm that is not built into Core under *Custom registered
algorithms*.
