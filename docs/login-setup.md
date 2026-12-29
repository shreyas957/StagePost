# Login setup

How to run the development login, connect your own provider, and what to change before real use. How login works inside the server is in [system-design.md](system-design.md#login-from-milestone-6).

## Development

`docker compose up` also starts Keycloak with a ready-made realm. The settings for it are in `config/application.properties` in the project's root. Spring Boot reads that file when the server starts in that folder, so there is nothing to configure. The file is not part of the server's jar.

| | |
| --- | --- |
| Admin console | http://localhost:8180/admin, user `admin`, password `secret` |
| Realm | `stagepost`, from `keycloak/stagepost-realm.json` |

All passwords and secrets in that file are public. **Never import it anywhere else.**

Every person has the password `secret`:

| Person | Roles |
| --- | --- |
| `officer1`, `officer2` | `LOAN_OFFICER` |
| `analyst` | `CREDIT_ANALYST`, `LOAN_COMMITTEE` |
| `manager` | `LOAN_MANAGER` |
| `committee1`, `committee2` | `LOAN_COMMITTEE` |
| `checker1`, `checker2` | `PAYMENTS_CHECKER` |
| `lending-owner`, `payments-owner` | `LENDING_OWNER`, `PAYMENTS_OWNER` |
| `admin` | `STAGEPOST_ADMIN` |

| OAuth client | Secret | For |
| --- | --- | --- |
| `stagepost-web` | `stagepost-web-dev-secret` | People signing in to StagePost's pages |
| `lending-service` | `lending-service-dev-secret` | The lending application itself |
| `payments-service` | `payments-service-dev-secret` | The payments application itself |
| `lending-web` | `lending-web-dev-secret` | People signing in to a sample application on http://localhost:8081 |
| `stagepost-dev` | none | Trying the API by hand, as below |

Changes in the admin console survive a restart, but not a new container. To go back to the file: `docker compose up -d --force-recreate keycloak`. People keep their IDs, because the file sets them.

**Calling the API by hand**, in PowerShell. A token is valid for 5 minutes.

```powershell
$login = @{ grant_type = 'password'; client_id = 'stagepost-dev'; username = 'admin'; password = 'secret' }
$token = (Invoke-RestMethod -Method Post -Body $login `
  http://localhost:8180/realms/stagepost/protocol/openid-connect/token).access_token

$service = @{ clientKey = 'lending'; oauthClientId = 'lending-service'; ownerRole = 'LENDING_OWNER'; pageUrlHost = 'localhost' }
Invoke-RestMethod -Method Post -Headers @{ Authorization = "Bearer $token" } `
  -ContentType 'application/json' -Body ($service | ConvertTo-Json) http://localhost:8080/api/v1/clients
```

This registers `lending-service`. Do it before that service sends its first request.

## Connecting your own provider

It must support OpenID Connect and issue signed access tokens (JWT). Your existing roles are used exactly as they are, capital letters included.

### 1. In the provider

1. **A client for StagePost's pages:** confidential, authorization code flow. Redirect address `https://<stagepost>/login/oauth2/code/stagepost`, address after sign-out `https://<stagepost>/`.
2. **An audience for the API,** such as `stagepost`. Access tokens for StagePost must have it in `aud`. Do not use the client ID of the pages for it, or an ID token would also open the API.
3. **Roles in two places:** in the access token (for the API) and in the ID token or user info (for the pages), under the same name.
4. **An admin role,** given to the people who may register services and publish workflows.

In Keycloak, 2 and 3 are mappers:

- *Audience* mapper with the custom audience `stagepost`, on every client that asks for tokens for StagePost.
- *User Realm Role* mapper on the pages' client, claim name `realm_access.roles`, added to the ID token. Keycloak puts roles only in the access token by itself. Without this mapper people can sign in to the pages but have no roles there.

### 2. In StagePost

The server does not start without the issuer, the pages' client and the place of the roles. In the project's root, `config/application.properties` has the development values; environment variables win over them.

| Setting | Environment variable | Value |
| --- | --- | --- |
| `spring.security.oauth2.resourceserver.jwt.issuer-uri` | `SPRING_SECURITY_OAUTH2_RESOURCESERVER_JWT_ISSUERURI` | The provider's issuer, exactly as in the token's `iss` |
| `spring.security.oauth2.resourceserver.jwt.audiences` | `SPRING_SECURITY_OAUTH2_RESOURCESERVER_JWT_AUDIENCES` | The audience from step 2. Default `stagepost`. The server does not start if it is empty, because tokens made for other applications would then work too |
| `spring.security.oauth2.client.provider.stagepost.issuer-uri` | `SPRING_SECURITY_OAUTH2_CLIENT_PROVIDER_STAGEPOST_ISSUERURI` | The same issuer |
| `spring.security.oauth2.client.registration.stagepost.client-id` | `SPRING_SECURITY_OAUTH2_CLIENT_REGISTRATION_STAGEPOST_CLIENTID` | The pages' client |
| `spring.security.oauth2.client.registration.stagepost.client-secret` | `SPRING_SECURITY_OAUTH2_CLIENT_REGISTRATION_STAGEPOST_CLIENTSECRET` | Its secret |
| `stagepost.security.roles-claim` | `STAGEPOST_SECURITY_ROLESCLAIM` | Path of the role list in the token, such as `realm_access.roles`, `resource_access.<client>.roles`, `roles` or `groups` |
| `stagepost.security.admin-role` | `STAGEPOST_SECURITY_ADMINROLE` | Your admin role. Default `STAGEPOST_ADMIN` |
| `stagepost.security.id-token-algorithm` | `STAGEPOST_SECURITY_IDTOKENALGORITHM` | How the provider signs ID tokens. Default `RS256`; for example `ES256` |
| `stagepost.security.person-id-claim` | `STAGEPOST_SECURITY_PERSONIDCLAIM` | Default `sub` |
| `stagepost.security.client-id-claim` | `STAGEPOST_SECURITY_CLIENTIDCLAIM` | The claim with the OAuth client's ID in an access token. Default `azp`; some providers use `client_id` or `cid` |

### 3. Check one person's ID

The rule that a starter cannot approve their own record compares IDs. It **silently stops working** if one person has different IDs in different places. Before the first real workflow, sign in as the same person and compare the claim from `person-id-claim` in:

- the ID token of the team's application, which sends it as the starter
- the ID token of StagePost's pages
- an access token used on StagePost's API

All three must be equal. If they are not, choose another claim that is. Microsoft Entra ID, for example, gives a person another `sub` in every application, while `oid` stays the same. The SDK has the same setting and both must match.

## Registering a calling service

1. In the provider, create a confidential client for the service, with the client credentials flow and StagePost's audience in its tokens. **It must be another client than the one its people sign in with**, because every token from a registered client counts as the service, not as a person.
2. **Give it no roles from any workflow.**
3. As an admin, register it with `POST /api/v1/clients`, as in the example above.
4. Give the client ID and secret to the team, for the SDK's settings.

Do not skip step 3. OAuth2 has no standard way to see that a token belongs to a service, so StagePost takes a token from an unregistered client for a person's. With no roles that "person" can do almost nothing, which is why step 2 matters.

## Before real use

V1 is for test data only. For login, these must change first:

- Your own provider, and every value in the table above. Do not copy the `config` folder: it has a public secret.
- No client like `stagepost-dev`: a program should never handle a person's password.
- HTTPS everywhere, and `server.servlet.session.cookie.secure=true`.
- Behind a reverse proxy, `server.forward-headers-strategy=framework`, or the redirect address after the login is wrong. The proxy must remove `Forwarded` and `X-Forwarded-*` headers sent from outside.
- Secrets from environment variables or a secret store, not from a file in Git.
- With more than one server, a load balancer that keeps a browser on one server, because sessions are in memory.

Good to know: a person who loses a role keeps it on the pages until their session ends (30 minutes without a click, by default) or they sign out, and on the API until their token expires.

If your provider cannot end its own login, signing out of StagePost shows a page that says so, and the next sign-in there may not ask for a password.
