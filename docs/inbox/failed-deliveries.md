[Documentation](../README.md) / Inbox

# Failed deliveries

A record was approved, but the team's application did not save it. The status is then `DELIVERY_FAILED`. The finished record is safe in StagePost, and nobody has to repeat their work.

## Who can help

Everyone with a role in the workflow, except the person who started the record. Those people see it in **My inbox**. Admins do not, unless they also have a role in the workflow.

## What to do

Open the record. The page says which of two cases it is.

**The application could not save it.** The code next to the status gives the reason, such as `QUERY_TIMEOUT`. Tell the team, because often something in their application must be corrected first. Then:

- **Send again** sends the same record once more.
- **Give up** ends it. The record will not be saved, and the same record can be started again. This cannot be undone.

**The application did not answer.** The code is `NO_ACK`. The record may or may not be saved.

- **Send again** is safe. The application recognises a record that it already has.
- You cannot give up, because the record may already be saved. If the application was only switched off, wait. It answers by itself when it is back, and the status changes.

## What the codes mean

| Code | Meaning |
| --- | --- |
| `NO_ACK` | No answer within [15 minutes](../operations/configuration.md#delivery) |
| `NO_HANDLER` | The application does not know this workflow |
| `BAD_DATA` | The record does not fit the application |
| `UNKNOWN` | The application sent no usable code |
| Anything else | Made from the error in the application. Its team knows what it means |

## A conflict is something else

With the status `CONFLICT`, somebody changed the same data in the meantime. The record cannot be sent again, because it would overwrite the newer data. The person who started it begins again.

If an application is gone for good, its records with `NO_ACK` stay as they are. Version 1 has no way to end them.

---

Previous: [Use the pages](use-the-pages.md) | Next: [Server settings](../operations/configuration.md)
