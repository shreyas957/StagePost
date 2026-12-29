[Documentation](../README.md) / Operations

# Login provider

StagePost has no users of its own. People sign in through your *login provider*, the system that already knows your people and their roles. Applications get their tokens from it too.

StagePost works with any provider that follows OpenID Connect and issues signed access tokens (JWT). Nothing in the code belongs to one product.

> [!NOTE]
> Keycloak 26.8.4 is the only product that has been tried so far. The automatic tests use a small provider of their own, with three different kinds of tokens. If yours does not work by settings alone, that is a mistake in StagePost.

Your existing roles are used exactly as they are, including capital letters. StagePost never creates, changes or stores them.

## 1. In the provider

1. **Create a client for StagePost's pages.** It is confidential (it has a secret) and uses the authorization code flow.

   | | |
   | --- | --- |
   | Redirect address after the login | `https://<stagepost>/login/oauth2/code/stagepost` |
   | Address after signing out | `https://<stagepost>/` |

2. **Create an audience for the API,** such as `stagepost`. Access tokens for StagePost must have it in the claim `aud`. Do not use the client ID of the pages for this, or an ID token would open the API too.
3. **Put the roles in two places,** under the same name: in the access token, for the API, and in the ID token or the user info, for the pages.
4. **Choose an admin role** and give it to the people who may register applications and publish workflows.

<details>
<summary>How to do this in Keycloak</summary>

For the second and third step you need *mappers*:

- An *Audience* mapper with the custom audience `stagepost`, on every client that asks for tokens for StagePost.
- A *User Realm Role* mapper on the pages' client, with the claim name `realm_access.roles`, added to the ID token. By itself, Keycloak puts roles only in the access token. Without this mapper, people can sign in to the pages but have no roles there.

The [development login](development-login.md) has both, as an example.
</details>

## 2. In StagePost

Set the [five values that have no default](configuration.md#what-you-must-set). Then compare the others with what is in your provider's tokens:

| Look in a token for | If it is different, set |
| --- | --- |
| The roles | `stagepost.security.roles-claim`, always |
| The audience `stagepost` in `aud` | `spring.security.oauth2.resourceserver.jwt.audiences` |
| The client ID in `azp` | `stagepost.security.client-id-claim`, for example `client_id` or `cid` |
| `"alg": "RS256"` at the start of an ID token | `stagepost.security.id-token-algorithm`, for example `ES256` |
| The person's ID in `sub` | `stagepost.security.person-id-claim`, if step 3 says so |

**The path of the roles.** Dots lead into inner objects. For this token, the setting is `realm_access.roles`:

```json
{
  "sub": "00000000-0000-4000-8000-000000000002",
  "azp": "stagepost-dev",
  "aud": "stagepost",
  "realm_access": { "roles": ["LOAN_OFFICER"] }
}
```

A name that has dots itself, such as `https://example.com/roles`, works too. The value can be a list, or one single role as text.

## 3. Check one person's ID

The rule that a starter cannot approve their own record compares IDs.

> [!IMPORTANT]
> If the same person has different IDs in different places, this rule **silently stops working**. No error appears anywhere.

Before the first workflow that matters, sign in as one person in each place, and compare the claim from `stagepost.security.person-id-claim`:

- in the ID token of the team's application, which sends it as the starter
- in the ID token of StagePost's pages
- in an access token for StagePost's API, if people use it

All must be equal. If they are not, choose another claim that is. Microsoft Entra ID, for example, documents that `sub` is different for each application, while `oid` stays the same. Set the same claim in the server and [in every application](../applications/sdk-settings.md).

Then try it: start a record as this person, and check that it is not in their inbox.

## How StagePost tells people and applications apart

OAuth2 has no standard sign that a token belongs to an application. StagePost looks at the OAuth client that asked for the token. If it is [registered](register-an-application.md), the caller is that application. Otherwise it is a person. A token that names no client is refused.

## Good to know

- StagePost can start while the provider is down. It asks for the provider's addresses and keys when it first needs them.
- On the pages, a person keeps their roles until they sign out or the session ends. On the API, roles are as old as the token.
- Signing out of StagePost also signs out at the provider, if the provider offers that. If not, a page says so, and the next sign-in may not ask for a password.

---

Previous: [Kafka](kafka.md) | Next: [Development login](development-login.md)
