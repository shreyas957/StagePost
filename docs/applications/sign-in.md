[Documentation](../README.md) / Applications

# Sign in to StagePost

Two different logins meet in your application.

| | Who signs in | Where | For |
| --- | --- | --- | --- |
| **The application** | Your application itself, with its own client ID and secret | StagePost | Starting workflows |
| **The person** | Someone who uses your application | Your application | Knowing who the starter is |

```mermaid
flowchart LR
    person([Person]) -- "signs in" --> app[Your application]
    app -- "own client ID and secret" --> idp[Login provider]
    idp -- token --> app
    app -- "token, and the person's ID as the starter" --> sp[StagePost]
```

> [!IMPORTANT]
> Use **two different OAuth clients** for them. StagePost treats every token of a registered client as the application, never as a person.

## The application

The SDK signs in with OAuth2 *client credentials*. It uses Spring's own settings, and the registration must be named `stagepost`:

```properties
spring.security.oauth2.client.registration.stagepost.client-id=lending-service
spring.security.oauth2.client.registration.stagepost.client-secret=lending-service-dev-secret
spring.security.oauth2.client.registration.stagepost.authorization-grant-type=client_credentials
spring.security.oauth2.client.provider.stagepost.token-uri=http://localhost:8180/realms/stagepost/protocol/openid-connect/token
```

- The client ID must be the one that is [registered in StagePost](../operations/register-an-application.md).
- The token must contain StagePost's audience. Some providers need an extra field in the token request for this:

  ```properties
  stagepost.token-parameters.audience=stagepost
  ```

- The SDK keeps the token until shortly before it expires. If StagePost refuses one, the SDK gets a new one once and tries again.
- Real secrets belong in environment variables or a secret store, not in a file in Git.

## The person

The SDK reads the starter's ID from the current login in Spring Security. It understands:

- a browser login with OpenID Connect (`oauth2Login`)
- a bearer token on your own API (`spring-boot-starter-security-oauth2-resource-server`)

It takes the claim `sub`. If StagePost uses another claim for the person's ID, set the same one here:

```properties
stagepost.person-id-claim=oid
```

This must always be equal to [`stagepost.security.person-id-claim`](../operations/configuration.md#login) in the server.

## Do it your own way

Define one of these beans to replace a part. The rest stays.

**Another way to know the person:**

```java
@Bean
StarterIdProvider starterId(CompanySession session) {
	return () -> session.personId();
}
```

It returns `null` if nobody is signed in. The ID must be the one that StagePost sees, not a user name.

**Another way to sign in to StagePost:**

```java
@Bean
ServiceLogin stagePostLogin(CompanyTokens tokens) {
	return (headers) -> headers.setBearerAuth(tokens.current());
}
```

`CompanySession` and `CompanyTokens` stand for your own classes.

---

Previous: [Change existing records](change-existing-records.md) | Next: [SDK settings](sdk-settings.md)
