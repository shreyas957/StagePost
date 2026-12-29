# Open questions

Gaps and contradictions found in the base design doc, and what it leaves open. The other docs follow the decisions. Shreyas answered all of them on 2026-12-29; each has a **Decided** line. Add new questions at the end.

## Needed before the engine (milestone 2)

**1. Which field types exist, and can fields be nested?**
The base doc only shows `number` and `string`, and never says if a condition can read `applicant.income`.
Recommended: `string`, `number`, `boolean` and `date` (as `2026-12-29`), top-level fields only. Other data, nested or not, still passes through unchanged.
**Decided 2026-12-29:** as recommended.

**2. Conditions without method calls and regular expressions?**
The base doc's settings let a condition empty the record or use up the server's memory (tested, see [system-design.md](system-design.md#conditions)).
Recommended: allow comparisons, `&&`, `||`, `!`, arithmetic, `size`, `empty` and lists only. Cost: `record.country.toUpperCase()` is not possible.
**Decided 2026-12-29:** as recommended.

**3. Warn when a condition may read an empty field?**
A condition on an empty field stops the move with an error. If nobody can fill that field, the record is stuck. `previous` is always empty for new records.
Recommended: add a third publishing warning for optional fields that no earlier `requires` guarantees, and for any use of `previous`.
**Decided 2026-12-29:** no publishing check. A condition on an empty field stops the move with `CONDITION_FAILED`, as in the base doc.

**16. Does blank text count as a value?**
The base doc says a `required` or `requires` field "must have a value". It does not say if a space is one, or if a person may empty a field.
Recommended: blank text counts as missing. A person may clear an optional field they can edit, but never a required one.
**Decided 2026-12-29:** as recommended.

## Needed before the tables and API (milestone 3)

**4. How does a draft's address say which team it belongs to?**
Workflow names are unique per team, but `POST /workflows/{key}/drafts` has no team in it. Two teams could both have `refund`.
Recommended: `POST /api/v1/clients/{clientKey}/workflows/{key}/drafts`, and the same for publish.
**Decided 2026-12-29:** as recommended.

**5. When does a draft get its version number?**
The base doc says publishing makes it "the next version", but the publish address already needs a version.
Recommended: at upload. Numbers can then have gaps, for a draft that was never published.
**Decided 2026-12-29:** as recommended.

**Assumptions the base doc asks to confirm.** Recommended: yes to all four.
- Everyone with a role in a workflow can see its records' data, not only the person whose turn it is. **Decided 2026-12-29:** yes.
- One person can act only once per visit to a state. **Decided 2026-12-29:** yes.
- The starter can cancel at any time while it is running. **Decided 2026-12-29:** yes.
- Limits: 3 save retries, 15 minutes, 256 KB. **Decided 2026-12-29:** yes, as defaults that can be changed in settings.

## Needed before delivery (milestones 4 and 5)

**6. Does "3 save retries" mean 3 or 4 tries in total?**
Recommended: 4, which is the first try plus 3 retries. For `start`, the base doc clearly says 3 tries in total.
**Decided 2026-12-29:** as recommended.

**7. Who creates `workflow_inbox` in the team's database?**
Recommended: the SDK ships the SQL and the team adds it to its own migrations. The SDK checks at startup that the table exists. Creating tables in another team's database without asking is a bad surprise.
**Decided 2026-12-29:** as recommended. Shreyas added: who creates it does not matter much, and once a record is delivered the team does whatever it wants with it (store it in a master table, process it, anything). `workflow_inbox` never holds the record; it only remembers which deliveries were handled.

**8. Does closing a failed delivery send `ENDED`?**
The base doc sends it when an instance "was cancelled". Closing also ends as `CANCELLED`, but it is not said.
Recommended: yes, so the team learns that this record will never arrive.
**Decided 2026-12-29:** as recommended.

**9. What if a delivery never gets an acknowledgement?**
`NO_ACK` cannot be closed, because the save may have happened. If the team's application is gone for good, the record key stays blocked for ever.
Recommended: keep the rule in v1 and accept this, since v1 is for test data. Closing it could mark a saved record as cancelled.
**Decided 2026-12-29:** as recommended.

## Needed before login (milestone 6)

**10. What if two teams use the same role name?**
Roles come from the login token without a team. If two teams both use `MANAGER`, each team's managers can see and act on the other's records.
Recommended for v1: the admin checks the role names when publishing, and teams use a prefix such as `LENDING_MANAGER`. The alternative is that the service requires the prefix, which is safer but makes every workflow file longer.
**Decided 2026-12-29:** the admin checks when publishing. Shreyas added: many people can hold the same role, and any of them can approve.

**15. How does the server know that a token belongs to a calling service and not to a person?**
OAuth2 has no standard field that says so in every provider's tokens.
Recommended: a token is a calling service's when its client ID is registered in StagePost (`oauth_client_id`). Each team then needs a separate OAuth client for its service, not the one its people sign in with.
**Built 2026-12-29:** as recommended, while completing V1. Shreyas was not asked separately and can still change it. A token without a client ID is refused.

## Needed before the pages (milestone 8)

**11. Which record fields do the lists show?**
`masked: true` hides a field in lists, but nothing says which fields a list shows.
Recommended: lists show no record data, only key, type, state, starter and waiting time. `masked` fields are then covered until opened on the record page.
**Decided 2026-12-29:** as recommended.

**17. May a state use the admin role?**
The base doc says an admin never sees record data, but a workflow file could give the admin role a state.
Recommended: refuse such a file at upload.
**Decided 2026-12-29:** as recommended.

## Can wait

**12. How long is record data kept after an instance ends?** Recommended: v1 keeps it, as the base doc says. Must be answered before real data.
**Decided 2026-12-29:** v1 keeps everything. Ask again before real data.

**13. Can a stuck instance move to a newer workflow version?** Recommended: not in v1. The starter cancels and starts again.
**Decided 2026-12-29:** as recommended.

**14. Is StagePost the public name?** The base doc still has this open, while the project, the group ID and the packages already use it.
**Decided 2026-12-29:** yes.

**18. Which Spring Boot versions can a team's application use?** The base doc says Spring Boot 4, but applications on 4.0 and 4.1 do not start with the SDK. Recommended: only 4.2 and newer.
**Decided 2026-12-29:** as recommended.

## Small choices made while building V1

Made by Claude on 2026-12-29, because Shreyas asked for V1 to be completed. Each can still be changed.

**Requests**

- A request without a needed part, such as `visit`, gets `BAD_REQUEST`. A client key that is already registered gets `INVALID_DATA`.
- Numbers with more than 1000 digits when written out in full, the character `\0` and broken Unicode get `INVALID_DATA`, because PostgreSQL or a calculation could fail on them.
- `pageUrl` must have exactly the registered host, including a port.
- A repeated start answers with the instance as it is now, not as it was then.
- Lists end after 200 records. There is no paging.

**Rights**

- A calling service that tries to act as a person gets `NOT_PERMITTED`. The starter gets `NOT_ALLOWED_HERE` when retrying or closing a failed delivery.
- The inbox, on the page and over REST, also lists failed deliveries the person may retry.

**Delivery**

- An error code from a team that is not in capital letters, digits and `_`, or that is `NO_ACK`, is stored as `UNKNOWN`. Only the server may say `NO_ACK`.

**Pages**

- An admin can also register an application on the Workflows page. The base doc has only the REST call for it.
- A workflow file is pasted into the page, not chosen as a file.
- People appear by their login ID, because StagePost has no list of names. For yourself it says "You".
- The status page does not show record keys, because a key can identify a customer.
- If someone else changed a field while a page was open, that page cannot be sent any more. Its old inputs would undo the change.
- Times are in UTC.
