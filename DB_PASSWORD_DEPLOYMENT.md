# Database password deployment

The backend reads `spring.datasource.password` from the `SPRING_DATASOURCE_PASSWORD` environment variable. Do not commit the Oracle password to Git or put it in a Docker image.

Before deploying this commit, set `SPRING_DATASOURCE_PASSWORD` to the current Oracle password in the backend service's secret or environment configuration. Use the same Oracle username, URL, and service name already configured for LOS. Share the value with DevOps through the approved secret channel, not a GitHub issue or chat.

Restart or recreate every running backend instance after updating the secret. An old instance repeatedly trying the previous password can lock the Oracle account again. Ask the DBA to confirm the account is unlocked before restarting the updated instances.

Confirm that the application starts without `ORA-28000` or `ORA-01017` and that admin sign-in succeeds. The database password is an infrastructure setting; the frontend does not need a change.
