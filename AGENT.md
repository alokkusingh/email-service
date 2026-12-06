# Agent Guide

## Scope
- This is a Spring Boot email service using Spring Mail/Integration, persistence, security, and shared `home-commons` artifacts.
- The Maven compiler targets Java 25; use the repository Maven wrapper from this directory.

## Development
- Build with `./mvnw clean package`; run tests with `./mvnw test` when changing behavior.
- Keep mail delivery and persistence behavior covered by focused tests; do not send real email as a test unless explicitly requested.
- SMTP passwords and other runtime credentials must come from local or deployment configuration. Never commit secrets or copy real credentials into docs, tests, or logs.
- Follow the existing Spring conventions and check the `README.md`, `pom.xml`, and `Dockerfile` before changing startup or deployment behavior.