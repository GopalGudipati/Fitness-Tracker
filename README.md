# AI FitTrack

**AI FitTrack is a fitness and wellness tracker for recording workouts, meals, daily health metrics, habits, and goals in one place.** It combines manual tracking with optional device integrations and coaching features that use the data in your account.

- **Web app:** [fitness-tracker-sepia-nine.vercel.app](https://fitness-tracker-sepia-nine.vercel.app)
- **API:** [fittrack-backend-5lz2.onrender.com](https://fittrack-backend-5lz2.onrender.com)
- **Repository:** [GopalGudipati/Fitness-Tracker](https://github.com/GopalGudipati/Fitness-Tracker)

The web app is available as a PWA. Android builds can be sideloaded. iOS and watchOS source is included, but those targets still need an Xcode build and device verification. Some optional services require deployment credentials before they work; see [deployment status](#deployment-status).

---

## Product features

### Workouts and activity

- Create workout templates and plans, then log sessions, exercises, sets, reps, and weight.
- Browse the expanded exercise catalog by muscle group, equipment, and difficulty; search aliases and movement patterns; read step-by-step instructions and available exercise metadata.
- Review exercise history, recent performance, personal records, training volume, and muscle balance.
- Follow multi-week guided programs. Free accounts can have one active program; Pro removes that limit.
- Record outdoor runs, walks, rides, and hikes with GPS. The server calculates distance from submitted track points.
- Use a rest timer, plate calculator, and progression hints while logging.

### Nutrition

- Log meals and individual food items, build meals manually, and create custom foods.
- Search a USDA catalog of more than 3,000 foods, including available micronutrients.
- Look up packaged food by barcode using the camera or manual entry. Open Food Facts can provide a fallback for products missing from the catalog.
- Scan a meal photo with AI, review and correct the recognized foods and portions, then confirm the entry. Nutrition values come from food data, not from model-generated estimates.
- Track water and use the fasting timer.

### Health metrics and device sync

- Track steps, active calories, weight, body fat, sleep, HRV, and other supported daily metrics.
- On Android, the app can read Health Connect data, sync in the foreground, schedule background sync, and show a live step total while the Today screen is open.
- Apple Health support is present in the iOS source but has not yet been built and verified on an iPhone.
- Manual entries, imports, workouts, and connected sources can coexist. Missing measurements remain missing; they are not converted to zero.
- Available integrations and their connection state are shown in the app. A listed provider may still need an account, credentials, or a supported device before data appears.

### Progress, goals, and routines

- Review trends, body measurements, training records, readiness signals, and goal projections.
- Track habits, streaks, reminders, and calendar history.
- Create a printable progress report for the last 14 days.
- Import supported metric CSV files and export account data as JSON or metrics as CSV from Profile.

### Coach and food scan

- Ask the Coach questions using relevant data from your account.
- Review suggested changes to targets and explicitly confirm a proposal before it is applied.
- Coach responses and food scans use configured AI services. If a provider is unavailable or not configured, the app reports the limitation or uses its labelled local fallback where supported.
- Coaching is for general fitness guidance; it is not a diagnosis or a substitute for professional medical care.

### Reminders and community

- Set reminders with quiet hours and timezone-aware scheduling. Subscribe to a private ICS calendar feed.
- Browser push reminders work when web-push credentials are configured. Native push needs Firebase/APNs configuration.
- Connect with friends, comment on workouts, and join time-limited challenges. Sharing and leaderboard participation are opt-in.

### Account and privacy controls

- Register with email and password; Google sign-in is optional and requires OAuth configuration.
- Enable two-factor authentication, review and revoke sessions, or sign out everywhere.
- Export account data as JSON or metrics as CSV from Profile.
- Delete your account and associated data from Profile. Password-based accounts must confirm their password.
- Account data is scoped to the authenticated user on the server. AI and external integrations are optional and require sending the relevant data to the configured provider.

---

## Platforms and availability

| Platform | Current status |
| --- | --- |
| Web | Deployed; installable as a PWA |
| Android | Capacitor app and Health Connect integration; Android build and device checks are documented in the repo |
| iOS | Source is present; requires a Mac/Xcode build and iPhone smoke test |
| Wear OS | Source is present; distribution and end-to-end device validation remain |
| watchOS | Source is present; requires Xcode target setup, build, and device validation |

The Play Store and App Store listings have not been submitted. Native push, email delivery, AI, Google sign-in, Fitbit, Stripe billing, and durable object storage depend on server-side credentials and deployment configuration.

---

## Technology

| Area | Stack |
| --- | --- |
| Frontend | React 18, TypeScript, Vite |
| Backend | Java 21, Spring Boot 3, Spring Security |
| Database | PostgreSQL 16 with Flyway migrations |
| Mobile | Capacitor; native Android Health Connect bridge; iOS HealthKit source |
| Authentication | Bearer access tokens and rotating refresh tokens |
| Optional services | OpenAI-compatible or Gemini AI, SMTP, Google OAuth, Fitbit, Stripe, Web Push/FCM, S3-compatible storage |

The browser calls the versioned Spring API. PostgreSQL is the system of record. The frontend does not hold AI, mail, OAuth-provider, billing, or storage secrets; only public values may use a `VITE_` prefix.

```text
Browser / PWA / Capacitor app
              |
              | HTTPS + authenticated API requests
              v
       Spring Boot API ------ PostgreSQL
              |
              +------ Optional AI, email, OAuth, push, billing, and object storage
```

---

## Run locally

### Requirements

- Node.js 22 or a version supported by the current Vite toolchain
- npm
- Java 21 and Maven for backend work
- Docker Desktop for the local PostgreSQL stack and Testcontainers backend tests

### Start the backend and database

From the repository root:

```bash
docker compose up --build
```

This starts the local backend and its database services. The API is available at `http://localhost:8080`; the versioned API base is `http://localhost:8080/api/v1`.

### Start the frontend

In another terminal, from the repository root:

```bash
npm ci
npm run dev
```

Open `http://localhost:5173`. The frontend defaults to `http://localhost:8080/api/v1`. To use another API, set `VITE_API_BASE_URL` before starting Vite or building the app.

Copy `.env.example` to `.env` if you need to change local configuration. The defaults are for local development only. Never commit real secrets or put secrets in `VITE_*` variables.

### Useful commands

| Command | Purpose |
| --- | --- |
| `npm run dev` | Start the Vite development server |
| `npm run type-check` | Check TypeScript types |
| `npm test` | Run the frontend Vitest suite |
| `npm run build` | Type-check and create the production frontend in `dist/` |
| `npm run preview` | Serve the production frontend build locally |
| `mvn -f backend/pom.xml test` | Run backend tests; Docker is needed for Testcontainers PostgreSQL |
| `node tests/e2e/smoke.mjs` | Run browser smoke checks against the configured target; logged-in checks need `E2E_EMAIL` and `E2E_PASSWORD` |

### Android build

The API URL is embedded in the frontend bundle at build time. Point it at the backend you intend to use, then sync and build the Capacitor project:

```powershell
$env:VITE_API_BASE_URL = "https://your-backend.example/api/v1"
npm ci
npm run build
cd native
npx cap sync android
cd android
.\gradlew.bat assembleRelease
```

For signing, see [native/README.md](native/README.md) and [the store release checklist](docs/store-release.md). Keep the upload key and its properties outside Git.

---

## Configuration

The full variable reference and provider setup notes are in [`.env.example`](.env.example) and [account and integrations](docs/account-and-integrations.md).

| Capability | Configuration required |
| --- | --- |
| Production API | Database credentials, strong JWT and token-encryption secrets, exact CORS origins, and persistent private storage |
| AI Coach and photo scanning | Server-side OpenAI-compatible or Gemini provider credentials and a supported model |
| Password reset and email verification | SMTP settings and the public frontend URL |
| Google sign-in | Google OAuth client credentials and registered callback URL |
| Fitbit | Fitbit app credentials and registered callback URL |
| Web push | Enabled push delivery and VAPID keys |
| Native push | Firebase/APNs project configuration and server credentials |
| Pro billing | Stripe secret, price, and webhook configuration |
| Durable scan/avatar storage | S3-compatible storage settings; local disk is the default |

Unconfigured integrations are not active just because their UI or code exists. Check the deployment's integration status before advertising those capabilities as available.

---

## Product and data safeguards

- The server derives ownership from the authenticated user. Clients cannot choose another account's `user_id` for owned resources.
- The AI Coach receives bounded, owner-scoped context. Responses are checked before display, and target changes require user confirmation.
- Nutrition and health fields preserve unknown values instead of presenting missing data as a measured zero.
- Health source values are resolved per field so an incomplete source does not erase another valid measurement.
- Production settings reject development secrets. See [production operations](docs/PRODUCTION.md) before deploying.
- Browser tokens are stored in local storage. This is a documented trade-off; keep the frontend dependencies and deployment secured against script injection.

---

## Deployment status

The repository includes deployment configuration for the Vercel frontend and Render backend. The codebase has extensive automated test coverage and Android implementation work, but a passing test suite does not by itself prove that every optional integration is active or that every platform is store-ready.

Before treating a deployment as fully launched, verify:

1. Production secrets, database persistence, CORS, and private file storage are configured.
2. Each desired integration is enabled with valid credentials and exercised against its live provider.
3. iOS/watchOS builds and device flows pass on Apple hardware if those platforms are part of the release.
4. Store assets, signing, privacy disclosures, and submission requirements are complete for each app store.
5. Current operational status is reflected in [deployment readiness](docs/DEPLOYMENT_READINESS.md), which may be more recent than this overview.

For deployment steps, see [Vercel and Render deployment](docs/DEPLOYMENT_VERCEL_RENDER.md). For backups, monitoring, security, and rollback, see [production operations](docs/PRODUCTION.md).

---

## Documentation

- [Architecture](docs/architecture.md)
- [API overview](docs/api.md)
- [Database and migrations](docs/database.md)
- [Deployment setup](docs/DEPLOYMENT_VERCEL_RENDER.md)
- [Deployment readiness](docs/DEPLOYMENT_READINESS.md)
- [Production operations](docs/PRODUCTION.md)
- [AI Coach](docs/ai-coach.md)
- [Food scanner](docs/food-scanner.md)
- [Food catalog](docs/food-catalog.md)
- [Guided programs](docs/guided-programs.md)
- [Exercise catalog attribution and license](docs/exercise-catalog-attribution.md)
- [Health integrations](docs/health-integrations.md)
- [Account and integrations setup](docs/account-and-integrations.md)
- [Store release checklist](docs/store-release.md)
- [Native apps](native/README.md)

---

## Contributing

1. Create a branch for your change.
2. Keep secrets and generated build artifacts out of commits.
3. Run the relevant frontend or backend checks listed above.
4. Describe user-visible changes, configuration needs, and verification results in your pull request.

## License

See the repository's license file, if present, for the applicable terms.

