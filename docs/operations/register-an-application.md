[Documentation](../README.md) / Operations

# Register an application

StagePost takes records only from applications it knows. An admin registers each one, once.

## 1. Create an OAuth client

In your login provider, create a client for the application:

- It is confidential and may use the *client credentials* flow.
- Its access tokens have [StagePost's audience](login-provider.md#1-in-the-provider).
- It is **not** the client that the application's people sign in with. Every token from a registered client counts as the application.
- **It has no roles from any workflow.** Until it is registered, StagePost takes its tokens for those of a person. Without roles, such a "person" can do almost nothing.

## 2. Register it in StagePost

As an admin, open **Workflows** and fill in **Register an application**:

| Field | In the API | Meaning |
| --- | --- | --- |
| Key | `clientKey` | A short name, such as `lending`. 2 to 40 lowercase letters, digits or `-`, starting with a letter. It becomes part of the topic names |
| Client ID that the application signs in with | `oauthClientId` | The client from step 1 |
| Role of the people who may upload its workflows | `ownerRole` | A role in your login provider |
| Host of the application's own pages | `pageUrlHost` | Only if records will link to them, such as `lending.example.com`, or `lending.example.com:8443` with a port. Without it, the application cannot send links |

> [!IMPORTANT]
> There is no page to change or remove a registration in version 1. Check the values before you choose **Register**.

Over the [REST API](../reference/rest-api.md#register-an-application), in PowerShell:

```powershell
$service = @{ clientKey = 'lending'; oauthClientId = 'lending-service'; ownerRole = 'LENDING_OWNER'; pageUrlHost = 'lending.example.com' }
Invoke-RestMethod -Method Post -Headers @{ Authorization = "Bearer $admin" } `
  -ContentType 'application/json' -Body ($service | ConvertTo-Json) http://localhost:8080/api/v1/clients
```

`$admin` is an admin's access token. For the development login, see [Call the API by hand](development-login.md#call-the-api-by-hand).

StagePost creates the two [Kafka topics](kafka.md#topics) of the application at the same time.

## 3. Tell the team

The team needs:

- the client key
- the client ID and its secret
- the addresses of StagePost, Kafka and the login provider
- which claim holds a person's ID, if it is not `sub`

With these they can follow [Install the SDK](../applications/install-the-sdk.md).

## 4. Publish its first workflow

A person with the owner role uploads it, and an admin publishes it. See [Publish a workflow](../workflows/publish-a-workflow.md).

---

Previous: [Development login](development-login.md) | Next: [Security](security.md)
