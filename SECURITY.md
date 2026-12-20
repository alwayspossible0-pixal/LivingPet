# Security Policy

## Process & Data Isolation
- LivingPet's offline AI daemon runs strictly within the application's Android UID sandbox.
- User API keys (Gemini / Groq) are stored locally via `KeystoreSecretBox` and are never transmitted anywhere except their respective API endpoints.

## Reporting a Vulnerability
If you find a security issue, please open a private security advisory on GitHub rather than a public issue.
