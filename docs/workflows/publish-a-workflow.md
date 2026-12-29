[Documentation](../README.md) / Workflows

# Publish a workflow

A workflow goes live in two steps, by two people:

```mermaid
flowchart LR
    file[Workflow file] -- "the owner uploads" --> d[DRAFT]
    d -- "an admin publishes" --> p[PUBLISHED]
    p -- "a newer version is published" --> r[RETIRED]
```

| Status | Meaning |
| --- | --- |
| `DRAFT` | Checked and saved. Nothing uses it yet |
| `PUBLISHED` | New instances use this version. Each workflow has at most one |
| `RETIRED` | Replaced by a newer version. Instances that started on it still use it |

Nothing needs a restart.

## Who may do it

| Step | Who |
| --- | --- |
| Upload | People with the *owner role* that was given when the application was [registered](../operations/register-an-application.md) |
| Publish | An admin who did not upload this version |

Someone who is both owner and admin can do either, but never both for the same version.

## On the pages

**Upload.** Open **Workflows**, choose **Upload a workflow** under your application, enter the name, paste the file and choose **Check and save**. To change a workflow, open its latest version and choose **Write a new version from this file**.

**Publish.** Open **Workflows**, choose the version, read the file and the warnings, and choose **Publish**. If there are warnings, you must write why they are acceptable.

What an admin should look at before publishing:

- Do the role names belong to this team only? See [role](who-may-act.md#role).
- Is each warning really acceptable?
- Is every end that saves something marked `deliver: true`?

## With the REST API

This is useful if the files are in Git. These PowerShell commands upload the file `refund.yaml` for the application `payments` and publish version 1. `$owner` and `$admin` are access tokens of the two people. How to get them for the development login is under [Call the API by hand](../operations/development-login.md#call-the-api-by-hand).

```powershell
$workflow = 'http://localhost:8080/api/v1/clients/payments/workflows/refund'

Invoke-RestMethod -Method Post -Headers @{ Authorization = "Bearer $owner" } `
  -ContentType 'application/yaml' -InFile refund.yaml "$workflow/drafts"

Invoke-RestMethod -Method Post -Headers @{ Authorization = "Bearer $admin" } `
  -ContentType 'application/json' -Body '{}' "$workflow/versions/1/publish"
```

The first answer contains the version number and any warnings. All details are under [REST API](../reference/rest-api.md#upload-a-workflow).

## Versions

- Each upload gets the next number. A draft that is never published leaves a gap, which does no harm.
- **Running instances stay on their version.** They finish by the rules they started with.
- You cannot go back to an older version. Upload the old file again. It becomes the newest version.
- A version cannot be changed or deleted.
- The checks run again when publishing. A draft from before an update of StagePost can then be refused, if the checks have become stricter.

## Before you publish a change

Your application gets records from old and new versions for a while. So:

- Keep the names of fields that your code reads.
- If you add an end state with `deliver: true`, first make sure that your method knows it.
- If you rename a state, check whether your application listens to it with [`@OnState`](../applications/follow-the-progress.md).

---

Previous: [Checks and warnings](checks-and-warnings.md) | Next: [Example workflows](examples.md)
