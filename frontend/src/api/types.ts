/** Types of the backend API (docs/api.md). They mirror the backend's records; keep them in sync. */

export type Role = 'ADMIN' | 'USER';
export type ExecutionMode = 'SEQUENTIAL_CPU' | 'MULTITHREADED_CPU' | 'DISTRIBUTED_CPU' | 'GPU' | 'HYBRID';
export type ExperimentStatus = 'QUEUED' | 'RUNNING' | 'COMPLETED' | 'FAILED' | 'CANCELLED';

export interface Session {
  authenticated: boolean;
  id: number | null;
  username: string | null;
  role: Role | null;
}

export interface Page<T> {
  items: T[];
  page: number;
  size: number;
  totalItems: number;
  totalPages: number;
}

export interface Category {
  id: string;
  name: string;
  description: string;
  algorithmCount: number;
  available: boolean;
}

export interface ParameterSchema {
  name: string;
  type: 'INTEGER' | 'DECIMAL' | 'BOOLEAN' | 'ENUM' | 'INTEGER_ARRAY' | 'DECIMAL_ARRAY';
  description: string;
  required: boolean;
  defaultValue: unknown;
  minimum: number | null;
  maximum: number | null;
  allowedValues: string[];
  minLength: number | null;
  maxLength: number | null;
  unit: string | null;
  uploadable: boolean;
}

export interface ModeInfo {
  mode: ExecutionMode;
  supportedByAlgorithm: boolean;
  executable: boolean;
  reason: string | null;
}

/** Core's declared complexity of an algorithm, as a function of one size n (docs/studies.md). */
export interface Complexity {
  sizeDescription: string;
  sizeParameters: string[];
  time: string;
  timeNotation: string;
  space: string;
  spaceNotation: string;
  note: string | null;
  suggestedSizes: number[];
}

export interface Algorithm {
  id: string;
  version: string;
  displayName: string;
  description: string;
  category: string;
  coreCategory: string;
  builtIn: boolean;
  parameters: ParameterSchema[];
  resultType: string;
  verificationMethod: string;
  limitations: string[];
  partitionStrategy: string;
  distributable: boolean;
  modes: ModeInfo[];
  inputParameters: string[];
  complexity: Complexity | null;
}

export interface ExecutionSettings {
  mode: ExecutionMode;
  threads?: number | null;
  targetPartitions?: number | null;
  partitionSize?: number | null;
  blockRows?: number | null;
  blockCols?: number | null;
  partitionsPerSlot?: number | null;
  schedulingPolicy?: string | null;
  maxWorkers?: number | null;
  maxAttempts?: number | null;
  attemptTimeoutSeconds?: number | null;
  timeoutSeconds?: number | null;
  maxMemoryMb?: number | null;
  priority?: 'LOW' | 'NORMAL' | 'HIGH' | null;
  repetitions?: number | null;
}

export interface TaskDraft {
  algorithm: string;
  parameters: Record<string, unknown>;
  inputs: Record<string, string>;
  execution: ExecutionSettings;
}

export interface InputUpload {
  id: string;
  algorithm: string;
  parameter: string;
  elementType: 'INTEGER' | 'DECIMAL';
  count: number;
  rows: number;
  columns: number;
  fileName: string;
  bytes: number;
  sha256: string;
  uploadedAt: string;
  /** PNG, JPEG, GIF or BMP for an uploaded picture (rows × columns = height × width); null for numbers. */
  imageFormat: string | null;
}

export interface Workload {
  dimensions: Record<string, number>;
  estimatedOperations: number;
  operationUnit: string;
  timeComplexity: string;
  inputBytes: number;
  outputBytes: number;
  estimatedPeakMemoryBytes: number;
  partitionable: boolean;
  partitionStrategy: string | null;
  maxUsefulPartitions: number;
  dataDependency: string | null;
  aggregation: string | null;
}

export interface Measured {
  runs: number;
  medianSeconds: number;
  minSeconds: number;
  maxSeconds: number;
}

export interface ModeAdvice {
  mode: ExecutionMode;
  verdict: string;
  executable: boolean;
  threads: number | null;
  estimatedSeconds: number | null;
  estimateBasis: 'MEASURED' | 'HISTORICAL' | 'THEORETICAL' | 'NONE';
  measured: Measured | null;
  reasons: string[];
}

export interface Advice {
  createdAt: string;
  algorithm: string;
  workload: Workload;
  recommendedMode: ExecutionMode | null;
  reliable: boolean;
  confidence: 'HIGH' | 'MEDIUM' | 'LOW' | 'NONE';
  basis: string;
  explanation: string;
  modes: ModeAdvice[];
  resources: {
    localCores: number;
    eligibleWorkers: string[];
    ineligibleWorkers: { workerId: string; reason: string }[];
    totalSlots: number;
    busySlots: number;
    pendingPartitions: number;
    gpuAvailable: boolean;
    gpuStatus: string;
    networkMeasured: boolean;
    transferBytesPerSecond: number | null;
    latencyMillis: number | null;
    estimatedTransferBytes: number;
    estimatedCommunicationSeconds: number | null;
  };
  assumptions: string[];
  warnings: string[];
}

export interface ExperimentSummary {
  id: string;
  name: string;
  owner: string;
  category: string;
  algorithm: string;
  algorithmVersion: string;
  executionMode: ExecutionMode;
  recommendedMode: ExecutionMode | null;
  recommendationAccepted: boolean | null;
  schedulingPolicy: string | null;
  status: ExperimentStatus;
  repetitions: number;
  completedRuns: number;
  workersUsed: number | null;
  medianWallTimeMs: number | null;
  createdAt: string;
  startedAt: string | null;
  completedAt: string | null;
  durationMs: number | null;
  errorMessage: string | null;
  batchId: string | null;
}

export interface RunView {
  id: number;
  runIndex: number;
  coreTaskId: string;
  executionMode: ExecutionMode;
  status: string;
  threads: number | null;
  partitions: number | null;
  workersUsed: number | null;
  submittedAt: string | null;
  startedAt: string | null;
  completedAt: string | null;
  wallTimeMs: number | null;
  resultDigest: string | null;
  verificationPassed: boolean | null;
  verificationMethod: string | null;
  errorCode: string | null;
  errorMessage: string | null;
}

export interface ResultView {
  runIndex: number;
  resultType: string;
  summary: Record<string, unknown>;
  digest: string;
  validationStatus: 'VERIFIED' | 'VERIFICATION_FAILED' | 'NOT_VERIFIED';
  validationMethod: string | null;
  validationMessage: string | null;
  stored: boolean;
  format: 'CSV' | 'JSON' | 'PNG' | null;
  sizeBytes: number | null;
  storedDigestMatch: boolean | null;
  storageNote: string | null;
}

export interface MetricStats {
  name: string;
  unit: string;
  source: string;
  count: number;
  median: number;
  mean: number;
  min: number;
  max: number;
  stddev: number;
}

export interface ExperimentDetail {
  summary: ExperimentSummary;
  description: string | null;
  parameters: Record<string, unknown>;
  inputSource: string;
  inputSummary: Record<string, unknown>;
  configuration: Record<string, unknown>;
  adviceBasis: string | null;
  overrideReason: string | null;
  errorCode: string | null;
  runs: RunView[];
  results: ResultView[];
  metrics: MetricStats[];
}

export interface LiveAttempt {
  attemptId: string | null;
  workerId: string | null;
  status: string;
  dispatchedAt: string | null;
  acceptedAt: string | null;
  finishedAt: string | null;
  failure: string | null;
  explanation: string | null;
  transferMs: number;
  computeMs: number;
  bytes: number;
}

export interface LivePartition {
  index: number;
  partitionId: string;
  status: string;
  attempts: LiveAttempt[];
}

export interface LiveRun {
  experimentId: string;
  experimentStatus: ExperimentStatus;
  runIndex: number;
  coreTaskId: string;
  available: boolean;
  status: string;
  mode: ExecutionMode;
  algorithm: string;
  policy: string | null;
  submittedAt: string | null;
  finishedAt: string | null;
  totalPartitions: number;
  completedPartitions: number;
  failedPartitions: number;
  pendingPartitions: number;
  runningPartitions: number;
  attempts: number;
  retries: number;
  activeWorkers: string[];
  partitions: LivePartition[];
  metrics: Record<string, unknown>;
  errors: string[];
}

export interface EventView {
  id: number | null;
  experimentId: string | null;
  runId: number | null;
  taskRef: string | null;
  workerId: string | null;
  source: 'RUNTIME' | 'APPLICATION';
  type: string;
  severity: 'INFO' | 'WARN' | 'ERROR';
  message: string;
  details: Record<string, unknown>;
  simulated: boolean;
  occurredAt: string;
}

export interface Worker {
  workerId: string;
  hostname: string | null;
  endpoint: string | null;
  status: string;
  statusReason: string | null;
  connected: boolean;
  approved: boolean;
  deactivated: boolean;
  cpuCores: number | null;
  maxHeapBytes: number | null;
  physicalMemoryBytes: number | null;
  os: string | null;
  javaVersion: string | null;
  runtimeVersion: string | null;
  coreVersion: string | null;
  gpuAvailable: boolean;
  gpuDetails: string[];
  algorithms: string[];
  labels: Record<string, string>;
  faultSimulation: boolean;
  slots: number | null;
  assignedTasks: number | null;
  activeTasks: number | null;
  freeMemoryBytes: number | null;
  processCpuLoad: number | null;
  systemLoadAverage: number | null;
  completedTasks: number;
  failedTasks: number;
  counters: Record<string, number>;
  performance: { algorithm: string; samples: number; operationsPerSecond: number; transferBytesPerSecond: number;
    meanKernelMillis: number }[];
  lastHeartbeatAt: string | null;
  registeredAt: string | null;
  lastSeenAt: string | null;
  notes: string | null;
}

export interface WorkerRegistration {
  workerId: string;
  coordinatorHost: string;
  coordinatorPort: number;
  tls: boolean;
  approvalRequired: boolean;
  commandLine: string;
  configFile: string;
  secretInstructions: string;
}

export interface ConnectionTest {
  workerId: string;
  coordinatorListening: boolean;
  connected: boolean;
  status: string;
  heartbeatAgeMs: number | null;
  heartbeatIntervalMs: number;
  verdict: 'OK' | 'LATE' | 'DISCONNECTED' | 'NEVER_CONNECTED';
  explanation: string;
}

export interface Dashboard {
  scope: string;
  experiments: { total: number; byStatus: Record<ExperimentStatus, number> };
  workers: { byStatus: Record<string, number>; connected: number; totalSlots: number; busySlots: number };
  resources: { localCores: number; workerSlots: number; gpuAvailable: boolean };
  recentExperiments: ExperimentSummary[];
  recentEvents: EventView[];
  performance: { mode: ExecutionMode; completedRuns: number; medianWallTimeMs: number }[];
  health: { database: string; coordinator: string; eventsDropped: number };
}

export interface SystemInfo {
  application: string;
  core: string;
  distributed: string;
  protocol: string;
}

// Comparison and performance analysis (docs/analysis.md)

export interface Stats {
  count: number;
  median: number;
  mean: number;
  min: number;
  max: number;
  stddev: number;
  cv: number | null;
}

export interface RunPoint {
  runIndex: number;
  wallTimeMs: number;
  resultDigest: string | null;
  /** Core's execution time of the run, or null. */
  executionMs: number | null;
}

export interface ComparedExperiment {
  id: string;
  name: string;
  owner: string;
  algorithm: string;
  algorithmVersion: string;
  mode: ExecutionMode;
  status: ExperimentStatus;
  inputSource: string;
  dimensions: Record<string, number>;
  estimatedOperations: number | null;
  operationUnit: string | null;
  parameters: Record<string, unknown>;
  repetitions: number;
  completedRuns: number;
  threads: number | null;
  workers: number | null;
  partitions: number | null;
  schedulingPolicy: string | null;
  wallTime: Stats | null;
  executionTime: Stats | null;
  waitingTime: Stats | null;
  runs: RunPoint[];
  speedup: number | null;
  speedupRange: [number, number] | null;
  efficiency: number | null;
  efficiencyBasis: 'thread' | 'worker' | null;
  breakdown: Record<string, number>;
  indicators: Record<string, number>;
  resultDigest: string | null;
  resultsConsistent: boolean;
  /** Experimentally determined serial fraction for parallel runs with more than one thread or worker. */
  karpFlatt: number | null;
  /** Median operations per second. */
  throughput: number | null;
  /** GPU runs: copies and kernel time. */
  gpu: GpuBreakdown | null;
}

export type ComparisonBasis = 'EXECUTION_TIME' | 'WALL_TIME';

export interface ComparisonIssue {
  severity: 'ERROR' | 'WARNING' | 'INFO';
  code: string;
  message: string;
  experimentIds: string[];
}

export interface GpuBreakdown {
  toDeviceMs: number;
  kernelMs: number;
  toHostMs: number;
  transferShare: number | null;
}

export interface AmdahlView {
  mode: ExecutionMode;
  unit: 'threads' | 'workers';
  fit: ScalingFit;
}

/** One workload with the fastest median time of every mode measured for it. */
export interface OverviewRow {
  key: string;
  algorithm: string;
  dimensions: Record<string, number>;
  bestMs: Partial<Record<ExecutionMode, number>>;
  fastest: ExecutionMode | null;
  bestSpeedup: number | null;
  experimentIds: string[];
}

export interface Comparison {
  computedAt: string;
  comparable: boolean;
  baselineId: string | null;
  baselineReason: string;
  basis: ComparisonBasis;
  basisDescription: string;
  experiments: ComparedExperiment[];
  issues: ComparisonIssue[];
  summary: string[];
  /** Amdahl's law per parallel mode, against a sequential baseline. */
  amdahl: AmdahlView[];
}

export interface WorkloadGroup {
  key: string;
  algorithm: string;
  algorithmVersion: string;
  dimensions: Record<string, number>;
  experiments: number;
  modes: Record<string, number>;
  lastCompletedAt: string | null;
  experimentIds: string[];
}

// Fault lab (docs/fault-lab.md)

export interface FaultScenario {
  id: string;
  title: string;
  fault: string;
  expectedDetection: string;
  expectedRecovery: string;
  attemptTimeoutSeconds: number;
  maxAttempts: number;
}

export interface FaultLabStatus {
  enabled: boolean;
  busy: boolean;
  runningId: string | null;
  scenarios: FaultScenario[];
  setup: Record<string, string | number>;
}

export interface LabEventSummary {
  type: string;
  workerId: string | null;
  message: string;
  afterMs: number | null;
}

export interface LabOutcome {
  verdict: 'RECOVERED' | 'UNAFFECTED' | 'NOT_RECOVERED' | 'DIFFERENT_RESULT';
  verdictText: string;
  scenario: string;
  task: {
    status: string;
    error: string | null;
    digest: string | null;
    referenceDigest: string | null;
    resultMatchesReference: boolean;
    verified: boolean | null;
    durationMs: number | null;
    referenceDurationMs: number | null;
    partitions: number;
    attempts: number;
    retries: number;
  };
  detection: LabEventSummary | null;
  recovery: { retries: number; recoveredPartitions: number; firstRetry: LabEventSummary | null; finishedAfterMs: number | null };
  attemptsByStatus: Record<string, number>;
  workers: Record<string, { role: 'faulty' | 'healthy'; attempts: Record<string, number>; computeMs: number }>;
  faultyWorker: string;
  faults: string;
  workerCount: number;
  metrics: Record<string, number>;
  events: number;
}

export interface LabRun {
  id: string;
  scenario: string;
  title: string;
  owner: string;
  status: 'RUNNING' | 'COMPLETED' | 'FAILED';
  simulated: boolean;
  seed: number;
  algorithm: string;
  parameters: Record<string, unknown>;
  faultProfile: Record<string, unknown>;
  outcome: LabOutcome | null;
  errorMessage: string | null;
  createdAt: string;
  completedAt: string | null;
}

// Batches and templates (docs/batches-and-templates.md)

export interface BatchView {
  id: string;
  name: string;
  owner: string | null;
  createdAt: string;
  status: 'QUEUED' | 'RUNNING' | 'COMPLETED' | 'FAILED' | 'CANCELLED';
  counts: Record<string, number>;
  experiments: ExperimentSummary[];
}

export interface BatchItem {
  name: string;
  description?: string | null;
  task: TaskDraft;
  overrideReason?: string | null;
}

export interface Template {
  id: number;
  name: string;
  description: string | null;
  algorithm: string;
  executionMode: ExecutionMode;
  task: TaskDraft;
  createdAt: string;
}

// Scaling and complexity studies (docs/studies.md)

export type StudyKind = 'SCALING' | 'COMPLEXITY' | 'STRATEGY' | 'PROGRAM';
export type FindingSeverity = 'INFO' | 'NOTE' | 'WARNING';
export type GrowthVerdict = 'CONSISTENT' | 'GROWS_FASTER' | 'GROWS_SLOWER' | 'INSUFFICIENT_DATA';

/** A new study: SCALING takes task (and levels), COMPLEXITY takes algorithms (and sizes), STRATEGY takes algorithms (and modes). */
export interface CreateStudy {
  name: string;
  kind: StudyKind;
  task?: TaskDraft;
  levels?: number[];
  includeSequential?: boolean;
  algorithms?: string[];
  sizes?: Record<string, number[]>;
  parameters?: Record<string, Record<string, unknown>>;
  repetitions?: number;
  /** STRATEGY: modes to compare with the sequential baseline (default: every mode that can run here). */
  modes?: ExecutionMode[];
  /** STRATEGY: threads of the parallel CPU runs (default: all the server's processors). */
  threads?: number;
}

/** One experiment of a study with its measurements (the fastest measured run is analysed). */
export interface StudyPointResult {
  position: number;
  label: string;
  algorithm: string;
  mode: ExecutionMode;
  level: number | null;
  size: number | null;
  experimentId: string | null;
  status: string;
  completedRuns: number;
  repetitions: number;
  timeMs: number | null;
  medianTimeMs: number | null;
  timeCv: number | null;
  memoryBytes: number | null;
  memoryCv: number | null;
}

export interface Finding {
  severity: FindingSeverity;
  title: string;
  text: string;
}

export interface ScalingPoint {
  p: number;
  timeMs: number;
  speedup: number;
  efficiency: number;
  karpFlatt: number | null;
  amdahlSpeedup: number | null;
}

export interface ScalingFit {
  baselineMs: number;
  points: ScalingPoint[];
  serialFraction: number | null;
  maxSpeedup: number | null;
  fitError: number | null;
  bestP: number;
  bestSpeedup: number;
  efficientUpTo: number | null;
  trend: 'STEADY' | 'RISING' | 'FALLING' | null;
  superlinear: boolean;
}

export interface ScalingAnalysis {
  mode: ExecutionMode;
  unit: 'threads' | 'workers';
  baseline: 'SEQUENTIAL' | 'ONE' | null;
  baselineMs: number | null;
  localCores: number;
  fit: ScalingFit | null;
}

export interface ClassFit {
  complexity: string;
  notation: string;
  relativeError: number;
  expectedExponent: number;
  indistinguishable: boolean;
}

/** A measured series (time or memory) against the declared complexity. */
export interface GrowthSeries {
  declared: string;
  declaredNotation: string;
  best: string | null;
  bestNotation: string | null;
  measuredExponent: number | null;
  declaredExponent: number | null;
  noise: number;
  verdict: GrowthVerdict;
  explanation: string;
  fits: ClassFit[];
}

export interface AlgorithmGrowth {
  algorithm: string;
  displayName: string;
  sizeDescription: string;
  sizeParameters: string[];
  note: string | null;
  time: GrowthSeries;
  memory: GrowthSeries | null;
}

export interface SizeComparison {
  size: number;
  timeMs: Record<string, number>;
  fastest: string;
  slowest: string;
  ratio: number;
}

/** One execution mode of one algorithm in a strategy comparison. */
export interface StrategyModeResult {
  mode: ExecutionMode;
  label: string;
  level: number | null;
  timeMs: number | null;
  medianTimeMs: number | null;
  speedup: number | null;
  efficiency: number | null;
  /** GPU runs: share of the time spent copying data to and from the GPU. */
  transferShare: number | null;
  experimentId: string | null;
  status: string;
}

export interface AlgorithmStrategy {
  algorithm: string;
  displayName: string;
  sequentialMs: number | null;
  modes: StrategyModeResult[];
  fastest: ExecutionMode | null;
  bestSpeedup: number | null;
}

export interface ModeRanking {
  mode: ExecutionMode;
  label: string;
  wins: number;
  measured: number;
  meanSpeedup: number | null;
}

export interface StrategyAnalysis {
  modes: ExecutionMode[];
  algorithms: AlgorithmStrategy[];
  ranking: ModeRanking[];
  skipped: string[];
}

export interface StudyView {
  id: string;
  name: string;
  kind: StudyKind;
  owner: string;
  createdAt: string;
  status: BatchView['status'];
  batchId: string | null;
  counts: Record<string, number>;
  repetitions: number;
  warmUpRuns: number;
  complete: boolean;
  basis: ComparisonBasis;
  points: StudyPointResult[];
  scaling: ScalingAnalysis | null;
  complexity: { algorithms: AlgorithmGrowth[]; comparison: SizeComparison[] } | null;
  strategy: StrategyAnalysis | null;
  program: ProgramAnalysis | null;
  findings: Finding[];
  computedAt: string;
}

export interface StudySummary {
  id: string;
  name: string;
  kind: StudyKind;
  owner: string;
  createdAt: string;
  status: BatchView['status'];
  experiments: number;
  subject: string;
}

// Program Lab (docs/program-lab.md)

export type ProgramKind = 'MAIN' | 'BENCHMARK';

export interface ProgramStatus {
  enabled: boolean;
  compiler: 'javac' | 'ecj';
  pinning: boolean;
  processors: number;
  workersRunningPrograms: number;
}

export interface ProgramExample {
  id: string;
  title: string;
  kind: ProgramKind;
  description: string;
  source: string;
  stdin: string;
  arguments: string;
}

export interface ProgramSummary {
  id: number;
  name: string;
  kind: ProgramKind | null;
  updatedAt: string;
}

export interface SavedProgram extends ProgramSummary {
  entryClass: string | null;
  source: string;
  stdin: string | null;
  arguments: string | null;
  createdAt: string;
}

export interface CompilerMessage {
  kind: 'ERROR' | 'WARNING' | 'FORBIDDEN';
  line: number;
  column: number;
  message: string;
}

export interface VariantCheck {
  name: string;
  kind: 'SEQUENTIAL' | 'PARALLEL' | 'DISTRIBUTED';
  timeMs: number | null;
  digest: string | null;
  preview: string | null;
  matchesFirst: boolean | null;
}

export interface ProgramCheck {
  ok: boolean;
  kind: ProgramKind | null;
  entryClass: string | null;
  compiler: string;
  messages: CompilerMessage[];
  variants: VariantCheck[];
  size: number | null;
  error: string | null;
}

export interface ProgramRun {
  ok: boolean;
  messages: CompilerMessage[];
  exitCode: number | null;
  timedOut: boolean;
  stdout: string;
  stderr: string;
  programMs: number | null;
  wallMs: number | null;
  error: string | null;
}

export interface ProgramDefinition {
  programId: number;
  programName: string;
  kind: ProgramKind;
  entryClass: string;
  inputSets: number;
  variants: string[];
  variantKinds: string[];
  sizes: number[];
  pinned: boolean;
}

export interface ProgramRow {
  position: number;
  label: string;
  variant: string | null;
  mode: ExecutionMode;
  threads: number | null;
  size: number | null;
  status: string;
  experimentId: string | null;
  programMs: number | null;
  endToEndMs: number | null;
  speedup: number | null;
  digest: string | null;
  matchesBaseline: boolean | null;
  preview: string | null;
  error: string | null;
}

export interface ProgramAnalysis {
  definition: ProgramDefinition;
  baseline: string | null;
  rows: ProgramRow[];
  growth: AlgorithmGrowth[];
  recommendation: string | null;
  resultsIdentical: boolean | null;
  gpu: string;
}
