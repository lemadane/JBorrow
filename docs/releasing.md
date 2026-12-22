# Publication preparation

The build produces binary, sources, and Javadoc JARs with POM license/developer/SCM metadata. The Gradle plugin also produces its marker publication. `publishAllPublicationsToLocalValidationRepository` writes only to this workspace's `build/repository`. No remote publication or release has been performed.

Before a public release, confirm repository ownership, URLs, developer metadata, version (including the Gradle extension default), artifact selection, and independent soundness review. This snapshot is experimental. Maven Central namespace registration and its current upload/bundle workflow remain a maintainer setup step; this repository does not pretend that an arbitrary Maven deploy URL completes Central onboarding.

Remote Maven-compatible repositories (including GitHub Packages where configured) use environment variables `JBORROW_REPOSITORY_URL`, `JBORROW_REPOSITORY_USER`, and `JBORROW_REPOSITORY_PASSWORD`. Signing uses `JBORROW_SIGNING_KEY` and `JBORROW_SIGNING_PASSWORD`. Release-repository tasks require signing; missing configuration must fail. Credentials never belong in source control. Maven Central's portal may require uploading a signed bundle using its supported publisher; configure and validate this before release.

Gradle Plugin Portal publishing requires portal credentials and applying/configuring the portal publisher for a confirmed release. Marker publications are prepared, but this snapshot does not claim a tested Portal release. JitPack configuration runs the wrapper and publishes to Maven local; remote JitPack execution has not been tested.

The release workflow builds and uploads reviewable artifacts on manual dispatch. It does not publish to external repositories or create GitHub releases. CI tests Java 21 and 25, verifies consumer activation, and uploads reports. Dependency review/Dependabot provide ongoing dependency checks; they do not constitute a completed vulnerability audit.
