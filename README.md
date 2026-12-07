## CI/CD and Deployment

This project uses the shared CI/CD platform provided by
[Rizz404/platform-workflows](https://github.com/Rizz404/platform-workflows).

### Development Workflow

1. Create a feature branch from `main`.
2. Implement and test the changes locally.
3. Open a pull request.
4. Wait for all required validation checks to pass.
5. Squash and merge the pull request into `main`.

Pull requests use risk-based validation:

- Low-risk changes run language checks, source security checks,
  and required validation gates.
- High-risk or unclassified changes also run container build,
  security scanning, and runtime smoke tests.
- Pull requests never publish or deploy release images.
- The fast path applies only to modifications of existing files
that match the application's reviewed allowlist.

Added, deleted, renamed, or unclassified files require full
container validation. All pushes to `main` always run the
complete release pipeline regardless of PR classification.

### Automatic Delivery

Every successful push to `main` runs the complete release pipeline:

1. Application tests and source security scanning.
2. Container build, vulnerability scanning, and SBOM generation.
3. Image publication and signed build provenance.
4. Automatic release metadata generation.
5. Automatic staging deployment and verification.
6. Automatic production promotion when compatibility gates pass.
7. Deployment record synchronization to `platform-infra`.

Staging and production use the same immutable OCI image digest.

Developers do not need to provide image digests, commit SHAs,
release metadata, or staging run IDs manually.

### Operational Workflows

| Workflow                      | Purpose                                           |
| ----------------------------- | ------------------------------------------------- |
| Continuous Integration        | Automatic validation and delivery                 |
| Deploy production             | Manually promote an eligible staged release       |
| Rollback production           | Restore the previous verified application release |
| Synchronize deployment record | Reconcile deployment records without redeploying  |

Manual workflows are available for operational recovery and are not
required during normal development.

### Deployment Safety

The shared deployment runtime enforces:

- Restricted SSH authorization.
- Serialized application lifecycle operations.
- Verified release identity and ordering.
- Pre-deployment backups.
- Runtime and health verification.
- Database compatibility checks.
- Recovery to the previous image when safe.

Incompatible database migrations require controlled operator
maintenance. Database backups are never restored automatically.

The application supports Docker and rootless Podman.
The production deployment executor currently uses Docker Compose.
