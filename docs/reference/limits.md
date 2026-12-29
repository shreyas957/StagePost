[Documentation](../README.md) / Reference

# Limits

| What | Limit | Can be changed |
| --- | --- | --- |
| Record, as JSON, at the start and after each change | 256 KB | [`stagepost.record.max-size`](../operations/configuration.md#records) |
| Old data of a record | The same, counted on its own | The same setting |
| Whole request to the API | 4 times the record limit, so 1 MB | The same setting |
| One number, written out in full | 1000 digits | No |
| `Idempotency-Key` | 100 characters | No |
| Record key, starter ID, base version | 200 characters | No |
| Page link | 2000 characters | No |
| Comment on an action, reason for warnings | 2000 characters | No |
| Workflow file | 64 KB, 10 levels | No |
| Condition | 500 characters | No |
| Name of a workflow, record type | 200 characters | No |
| Client key | 2 to 40 characters | No |
| Client ID and owner role of an application | 200 characters | No |
| Lists on pages and in the API | 200 records, the inbox 200 of each kind | No |
| Time for an application to answer a delivery | 15 minutes | [`stagepost.delivery.ack-timeout`](../operations/configuration.md#delivery) |
| Tries of the SDK to save a record | 4 | [`stagepost.save-retries`](../applications/sdk-settings.md) |
| Tries of the SDK to start a workflow | 3 | No |

Text cannot contain the character with the code 0 or broken Unicode, because PostgreSQL cannot store them. Such a value gets `INVALID_DATA`.

---

Previous: [Statuses](statuses.md) | Next: [Architecture overview](../architecture/overview.md)
