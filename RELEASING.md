# Releasing to Maven Central

The build is ready. What is left needs your own account and key, once.

A release on Maven Central is public and can never be removed or changed. The sources go with it.

## Once

1. **Account.** Sign in at https://central.sonatype.com with the GitHub account `rohitkasanwal2708`.
   The namespace `io.github.rohitkasanwal2708` is then verified for you.
2. **Token.** On the portal: Account, then "Generate User Token". It gives a username and a password.
3. **Key.** Central only takes signed files.

   ```bash
   brew install gnupg
   ```

   ```bash
   gpg --full-generate-key
   ```

   ```bash
   gpg --list-secret-keys --keyid-format short
   ```

   ```bash
   gpg --keyserver keyserver.ubuntu.com --send-keys <the 8 letter key id>
   ```

   ```bash
   gpg --export-secret-keys -o ~/.gnupg/secring.gpg
   ```

   Also upload the public key at https://keys.openpgp.org/upload and confirm the email it sends.
   A new key reaches only some of the Ubuntu key server's machines at first, and the portal then
   fails the upload with "Could not find a public key by the key fingerprint".

4. **Put both into `~/.gradle/gradle.properties`** on your machine. Never into this repository.

   ```properties
   mavenCentralUsername=<token username>
   mavenCentralPassword=<token password>
   signing.keyId=<the 8 letter key id>
   signing.password=<the key's passphrase>
   signing.secretKeyRingFile=/Users/<you>/.gnupg/secring.gpg
   ```

## Each release

1. Set `VERSION_NAME` in `gradle.properties` to the version without `-SNAPSHOT`, such as `1.0.0`.
2. Run the tests.

   ```bash
   ./gradlew :okhttp-stopwatch:testDebugUnitTest :okhttp-stopwatch-no-op:testDebugUnitTest
   ```

3. Upload. This does not release yet.

   ```bash
   ./gradlew publishToMavenCentral
   ```

4. On https://central.sonatype.com, under Deployments, look at the files and press **Publish**.
   They show up on Maven Central 10 to 30 minutes later.
5. Tag the commit, then set `VERSION_NAME` to the next `-SNAPSHOT`.

To try the files first without any account: `./gradlew publishToMavenLocal`.

The plugin is `com.vanniktech.maven.publish` 0.34.0, the newest that runs on this project's Gradle
8.11. Versions 0.35 and later need Gradle 8.13 or 9.
