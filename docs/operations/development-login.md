[Documentation](../README.md) / Operations

# Development login

`docker compose up` starts a Keycloak with people, roles and clients that are ready to use. The server finds its settings in `config/dev/application-dev.properties`, if you start it in the project's folder.

> [!CAUTION]
> All passwords and secrets here are public. Never use this realm anywhere else.

## People

Everyone has the password `secret`.

| Person | Roles | In the examples |
| --- | --- | --- |
| `officer1`, `officer2` | `LOAN_OFFICER` | Start and check loans |
| `analyst` | `CREDIT_ANALYST`, `LOAN_COMMITTEE` | Adds the risk score |
| `manager` | `LOAN_MANAGER` | Approves smaller loans |
| `committee1`, `committee2` | `LOAN_COMMITTEE` | Approve large loans |
| `checker1`, `checker2` | `PAYMENTS_CHECKER` | Check payments |
| `lending-owner` | `LENDING_OWNER` | Uploads the lending team's workflows |
| `payments-owner` | `PAYMENTS_OWNER` | Uploads the payments team's workflows |
| `admin` | `STAGEPOST_ADMIN` | Registers applications, publishes workflows |

Their IDs count up in this order: `officer1` is `00000000-0000-4000-8000-000000000001`, `officer2` ends in `2`, and `admin` in `11`. You need the ID as `starterId` when you start something by hand.

## Clients

| OAuth client | Secret | For |
| --- | --- | --- |
| `stagepost-web` | `stagepost-web-dev-secret` | StagePost's pages |
| `lending-service` | `lending-service-dev-secret` | The lending application itself |
| `payments-service` | `payments-service-dev-secret` | The payments application itself |
| `lending-web` | `lending-web-dev-secret` | People signing in to an application on `http://localhost:8081` |
| `stagepost-dev` | None | Calling the API by hand, as a person |

## Call the API by hand

`stagepost-dev` gives you a token for a person's name and password. The token is valid for 5 minutes. In PowerShell:

```powershell
function Get-Token($person) {
  $login = @{ grant_type = 'password'; client_id = 'stagepost-dev'; username = $person; password = 'secret' }
  (Invoke-RestMethod -Method Post -Body $login `
    http://localhost:8180/realms/stagepost/protocol/openid-connect/token).access_token
}
$admin = Get-Token admin
$owner = Get-Token payments-owner

Invoke-RestMethod -Headers @{ Authorization = "Bearer $(Get-Token officer2)" } `
  http://localhost:8080/api/v1/inbox
```

With `curl` and `jq`:

```bash
token=$(curl -s http://localhost:8180/realms/stagepost/protocol/openid-connect/token \
  -d grant_type=password -d client_id=stagepost-dev -d username=officer2 -d password=secret \
  | jq -r .access_token)

curl -s -H "Authorization: Bearer $token" http://localhost:8080/api/v1/inbox
```

## Change it

The admin console is at <http://localhost:8180/admin>, with the user `admin` and the password `secret`. This is Keycloak's own administrator, not the person `admin` above. Choose the realm `stagepost`.

Your changes survive a restart, but not a new container. To go back to the original:

```powershell
docker compose up -d --force-recreate keycloak
```

People keep their IDs, because the file `config/dev/keycloak/stagepost-realm.json` sets them.

---

Previous: [Login provider](login-provider.md) | Next: [Register an application](register-an-application.md)
