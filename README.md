# Finances backend

REST API of [Finances Manager](https://front.finances.artadevs.tech), an app to keep track of expenses. The website is in
[finances-frontend](https://github.com/ArielMAJ/finances-frontend).

Java 25, Spring Boot 4, Spring Security with JWT, Spring Data JPA, PostgreSQL and Redis.

How the parts fit together: [docs/architecture.md](docs/architecture.md).

## Run it

With Docker or Podman:

```bash
make setup-env   # creates .env, with a new secret key
make recreate    # builds and starts the API, its database and Redis
curl http://localhost:8080/health
```

Without a container for the API: `make up-database`, and then `make run`.

`make test` runs the tests, which start a PostgreSQL and a Redis of their own with Testcontainers, and fails under 90% of coverage.

## Settings

| Variable | What it is | Default |
|---|---|---|
| `SECRET_KEY` | Signs the tokens. Create one with `make generate-secret-key` | Required |
| `CORS_ALLOWED_ORIGINS` | Websites that can use the API, separated by commas | Required |
| `POSTGRES_HOST`, `POSTGRES_PORT`, `POSTGRES_DATABASE`, `POSTGRES_USER`, `POSTGRES_PASSWORD` | Database | `localhost`, `5432`, `finances`, `postgres`, `postgres` |
| `POSTGRES_CREATE_DROP` | What Hibernate does to the tables: `none`, `update` or `create-drop` | `none` |
| `REDIS_URL` | Where the logins and the counts of attempts are. With `rediss://`, over TLS | `redis://localhost:6379` |
| `SESSION_IDLE_TIME` | How long a login lasts without use | `30m` |
| `JWT_EXPIRATION_TIME` | The longest that a login lasts, in milliseconds | `28800000` |
| `SWAGGER_ENABLED` | Turns on the documentation at `/docs` | `false` |
| `CLIENT_ADDRESS_HEADER` | Header with the address of the visitor, that the proxy always replaces. On Render, `CF-Connecting-IP` | None |
| `LIMIT_REQUESTS_PER_MINUTE` | Requests from each address | `300` |
| `LIMIT_SIGNUPS_PER_HOUR` | Tries to create an account from each address | `10` |
| `LIMIT_TRANSACTIONS_PER_ACCOUNT` | Transactions that each account can save | `10000` |
| `PORT` | Port of the API | `8080` |

## From a change to production

1. A pull request to `dev` runs CI: commit messages, tests with coverage, and the Docker image, which is built, used with
   a real database and scanned for vulnerabilities.
2. What gets to `dev` runs CI again. When there is enough for a release, run the *Release* workflow on `dev`: it opens a
   pull request to `main`, with the version that the commits ask for.
3. `security.yml` looks for secrets and dangerous code, and attacks a copy of the API with OWASP ZAP. It also runs every
   week.
4. Render deploys what gets to `main`, and `publish-release.yml` publishes the version on GitHub, with its tag.
5. The image of that version, for amd64 and arm64, goes to Docker Hub and Amazon ECR. A registry without its secrets is
   left out.
