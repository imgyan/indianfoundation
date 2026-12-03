# Vercel Deployment (Spring Boot Attendance + MySQL)

## 1. Deploy the project

- Import this project repository into Vercel.
- Keep `Dockerfile.vercel` at the project root.
- `vercel.json` selects the Container framework.
- Deploy from the Vercel dashboard or CLI.

## 2. Add environment variables in Vercel

Set these for Production and Preview as appropriate:

| Variable | Required | Description |
|---|---|---|
| `SPRING_DATASOURCE_URL` | Yes | MySQL JDBC URL including database name and TLS/connection parameters required by your provider |
| `SPRING_DATASOURCE_USERNAME` | Yes | MySQL database username |
| `SPRING_DATASOURCE_PASSWORD` | Yes | MySQL database password |
| `APP_ADMIN_EMPLOYEE_ID` | Recommended | Initial admin employee ID; defaults to `gyan` |
| `APP_ADMIN_USERNAME` | Recommended | Initial admin username; defaults to `admin` |
| `APP_ADMIN_PASSWORD` | **Must change** | Initial admin password; current source default is `gyan` |
| `APP_UPLOAD_DIR` | Optional | Upload directory; defaults to `/tmp/expenses` in this container |
| `PORT` | Optional | HTTP port; container defaults to `80` |

Example JDBC URL (replace host/database and provider-required options):

`jdbc:mysql://HOST:3306/DATABASE?serverTimezone=Asia/Kolkata&sslMode=REQUIRED`

Do not use `localhost` for the external database. Use your database provider's host, credentials, and connection settings.

## 3. MySQL service

Create a managed MySQL database with a database/schema and a user that has the needed privileges for Hibernate (`ddl-auto=update`). Ensure the provider allows inbound connections from Vercel (or supports public TLS connections). Vercel container deployments currently do not provide Static IPs or Secure Compute for private-network database connections, so confirm your provider's network restrictions.

## 4. Important platform considerations

- **Uploads are temporary:** the default `/tmp/expenses` path is ephemeral. Expense attachments can disappear when an instance is recycled and may not be available on another instance. For durable files, use object storage (S3-compatible storage, Cloudinary, etc.) and adapt the application upload/download code to it.
- **Container instances are stateless and may scale down:** don't rely on the midnight scheduler being active exactly at midnight. The app's startup recovery logic helps close overdue sessions when an instance starts, but a dedicated scheduled job or reliable external scheduler is recommended for guaranteed timing.
- **Database persistence is external:** use managed MySQL, not a database inside the container.
- **Secrets:** never commit credentials or set them in source files. Configure them in Vercel Environment Variables. Change the default admin password before exposing the deployment.

## 5. Deploy via CLI (optional)

Install Vercel CLI, log in, link the project, and deploy:

```bash
vercel login
vercel link
vercel deploy
```

For production deployment:

```bash
vercel deploy --prod
```

## 6. Verify after deployment

- Open the deployment URL and test login.
- Test employee login and admin login.
- Test attendance check-in/check-out.
- Test expense upload and download (remember: file storage is temporary unless migrated to object storage).
- Confirm database records persist after a new deployment.

## Shared login sessions on Vercel

Vercel can route consecutive requests to different container instances. The production build therefore uses Spring Session JDBC (`spring-boot-starter-session-jdbc`) so authenticated HTTP sessions are stored in the same MySQL database as the application data. The application initializes the `SPRING_SESSION` and `SPRING_SESSION_ATTRIBUTES` tables at startup (`spring.session.jdbc.initialize-schema=always`). The MySQL account configured in Vercel must have permission to create tables and indexes in the configured database on the first deployment of this version.

After deploying this version, clear the site's old cookies once and sign in again. Spring Session's default session cookie is `SESSION`; the old servlet-container `JSESSIONID` cookie is no longer the authoritative login session. Verify that the `SESSION` cookie sent by `/api/auth/me` matches the one set by the login response. Do not share cookie values.
