# Flux container PoC: follow-up work

This is a work list for the prototype at `0ba0c299`, not a statement that these
features or the IronBank image are ready for release. It captures the concrete
implementation gaps identified while reviewing the CLI and hardening wiki pages.
Confirm the current wiki decisions and IronBank requirements before implementing
or submitting. Do not copy credentials into test output or evidence.

## Test harness and runtime

- [ ] **Fail required skipped tests.** `ironbank-local/smoke-test.sh` currently
  exits successfully when the MarkLogic test app or embedding jars are missing.
  Add an explicit strict/release-candidate mode that fails when a required
  fixture or test is skipped, reports pass/fail/skip counts, and preserves a
  clearly identified optional local smoke mode. Decide which workflows each
  profile requires; do not make the informational arbitrary-UID and `noexec`
  probes mandatory successful workflows. Test both profiles with present and
  missing prerequisites.
- [ ] **Test signals and exit status.** Exercise SIGTERM and SIGINT against a
  running Flux workload for the direct-exec and `FLUX_LOG_DIR` paths, and
  separately test any supported script/passthrough mode. Check process
  termination, signal forwarding, exit status, log flushing, and behavior on
  Kubernetes Job termination. Do not assume the documented 143/130 results are
  observed until tested.
- [ ] **Validate secret redaction.** With synthetic marker secrets, test normal,
  failure, Spark-configuration and DEBUG output, including optional file logs.
  Choose and validate an upstream or image-level redaction approach with the
  security and Flux teams. Mounted options files alone do not ensure logs are
  safe; avoid printing real credentials in tests.
- [ ] **Test actual data workflows and failure behavior.** Use representative
  fixtures to validate imports, exports, copy, reprocess, mounted MiniLM, JDBC,
  TLS/truststores, relevant authentication modes, and any hosted embedding or
  cloud identity paths selected for support. Test read/write partial failures
  with and without the appropriate abort flags and document recovery of already
  committed work. Record exact commands, candidate image digest, environment,
  pass/fail/skip counts, and limitations.
- [ ] **Decide the invocation contract.** `ironbank/scripts/flux-entrypoint`
  currently allows executable passthrough and scripts. The wiki's working
  baseline is one Flux command per container, while multi-process script support
  remains open. Once decided, align the entrypoint, tests, and README; if
  scripts remain supported, test parallel failure propagation and resource
  sharing. Do not silently remove passthrough before that decision.
- [ ] **Validate platform constraints.** Test the Registry1 base and Podman,
  target Kubernetes policies, executable scratch, mount and Secret permissions,
  service-mesh Job completion, and chosen platform/architecture/authentication
  support. Arbitrary UIDs currently fail Hadoop user lookup; decide whether to
  require UID 1000 or implement and test an alternative. Java 21, arm64, FIPS
  hosts, and TLS remain unvalidated, not implied support.

## Build, scanning, and release inputs

- [ ] **Replace placeholder release metadata for submission.**
  `ironbank/hardening_manifest.yaml` currently refers to `2.2.0`, contains a
  placeholder SHA-256, and has placeholder maintainer details. Select an actual
  released Flux version, regenerate and verify the resource URL/checksum using
  `ironbankManifestResources`, and update the version label and tags together.
  Confirm the project path, maintainers, Registry1 base and current tag policy;
  whether `latest` is required or permitted is not settled.
- [ ] **Prove the prescribed offline build.** Verify that the actual Registry1
  base and staged resources build through the Repo1 pipeline. In particular,
  check whether the Dockerfile's `microdnf install` and `microdnf update` can
  access the pipeline's approved package sources without undeclared network
  access. Record the pinned base and resulting image digest.
- [ ] **Confirm update automation.** `ironbank/renovate.json` currently matches
  the Flux release URL; verify whether the Repo1 tooling separately tracks the
  base tag and whether URL changes also update checksum, version label, and
  tags. Add or document the required automation only after confirming the
  pipeline's behavior.
- [ ] **Scan and triage the target image.** Run the appropriate baseline scan
  and Repo1 pipeline, associate the SBOM and results with the candidate digest,
  and track findings and dispositions. Remove a dependency or native payload
  only with an explicit justification and regression coverage for supported
  commands. Validate signature, registry pull, digest and a post-publication
  smoke test before claiming availability.
- [ ] **Resolve extension policy.** Mounted jars are outside the base-image
  scan. Decide how they are verified, scanned, mirrored and updated, and whether
  an embedder-bundled variant is required. The existing
  `-PironbankWithEmbedders=true` build option does not establish a separately
  scanned or published variant.

## Examples and documentation

- [ ] **Align `ironbank/README.md` with the agreed runtime contract.** Review
  its Job example for abort flags, deadline/cleanup and service-account token
  settings, secret handling, URI behavior and mesh assumptions. Treat resource
  quantities as examples until measured. Validate any documented workaround,
  including the mounted passwd file, before presenting it as supported.
- [ ] **Correct unverified claims in repo documentation and Dockerfile
  comments.** In particular, recheck inherited health-check behavior and
  current IronBank guidance; `ironbank/Dockerfile` currently states that a
  health check is not required. Review claims about `latest`, rescan cadence,
  lifecycle timing and ORA in `docs/ironbank/container-design.md` and the
  related policy summaries against current sources. Record uncertainty rather
  than treating historical policy notes as present requirements.
- [ ] **Document and rehearse ownership.** Assign release and security
  maintainers and backups, define release-day submission, base-update and
  vulnerability-triage responsibilities, and verify Repo1/Registry1/VAT access
  for the intended maintainers. Define how customer-facing documentation
  reflects actual publication rather than a planned date.

## References

- [CLI image design and runtime decisions](https://progresssoftware.atlassian.net/wiki/spaces/PM/pages/3659464717/MarkLogic+Flux+CLI+image)
- [IronBank compliance, delivery, and lifecycle](https://progresssoftware.atlassian.net/wiki/spaces/PM/pages/3659137114/IronBank-Hardened+MarkLogic+Flux+CLI+Compliance+Delivery+and+Lifecycle+Overview)
- Local review: `review-wikis.md`, especially section 5 (untracked at the time
  of this record); current code and wiki decisions take precedence over its
  dated observations.
