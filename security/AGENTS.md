# Security

Own identity, authentication, encryption, integrity and key management.
Use established cryptographic libraries and keep transport details outside this module.
Keep platform key storage in `androidMain` and `jvmMain`. Never log keys or plaintext messages.

Put portable tests in `commonTest`. Run `./gradlew :security:assemble :security:jvmTest :security:testAndroidHostTest`.
