[Documentation](../README.md) / Inbox

# Use the pages

This page is for people who approve, check or correct records. You need no technical knowledge.

Open StagePost's address in your browser and sign in with your usual company login. In the [development setup](../getting-started/run-stagepost.md) the address is <http://localhost:8080>.

| At the top | Shows | Who sees it |
| --- | --- | --- |
| **My inbox** | Records you can act on now, and failed deliveries you can send again | Everyone |
| **My records** | Records you started, newest first | Everyone |
| **Workflows** | Workflow files and their versions | Admins and workflow owners |
| **Status** | Where every record is, without its data | Admins and workflow owners |

## My inbox

The inbox shows only what you can do something about. The record that waits longest is at the top. For each one you see:

| Column | Meaning |
| --- | --- |
| Record | What it is, such as `loan LOAN-1`. Click it to open the record |
| Workflow | The name of the workflow |
| State | The step it is in |
| Status | `RUNNING`, or `DELIVERY_FAILED` for a [failed delivery](failed-deliveries.md) |
| There for | How long it has been in this state |
| Started by | The ID of the person who started it, or "You" |

You do not see a record if someone else must act: because you started it, because you already acted, or because you checked it in an earlier step.

## A record

From top to bottom, the page shows:

1. **Where it is:** workflow, state, status and who started it. **Open** next to "Team's page" leads to the other application, if it gave a link.
2. **Data:** the fields. Those you may change are inputs. If the record changes something that exists, you see **Before** and **After**, and changed fields are marked.
3. **What do you want to do?** One button for each action.
4. **History:** every step so far, who did what, what they wrote and what they changed.

"Hidden. Open to see" means that a value is covered. Click it to see the value.

### To act

1. Read the data and the history.
2. Change the inputs, if there are any. "Needed for: done" under an input means that the button **done** needs a value there.
3. Write a comment. "Needs a comment" next to a button means that you must.
4. Choose a button.

Your changes are saved together with the action. There is no separate button for saving, and no way back after an action.

"1 of 2 people so far" means that more than one person must choose this button. The record stays in its state until enough people have.

### If you are refused

| Message | Meaning |
| --- | --- |
| The record has moved since the page was opened | Someone else was faster. The page now shows the new state |
| The data changed since you opened this page | Someone else changed a field. Look at the new data and decide again |
| Someone else must act in this state | You started this record, or acted in an earlier step |
| You have already acted in this visit | You can act once. Wait for the others |
| This action needs a comment | Write a reason |
| These fields need a value first | Fill in the named fields |
| A condition in ... could not run | A field that decides the next step is empty. If you cannot fill it in, tell the team that owns the workflow |

Nothing was saved in any of these cases.

## My records

Here you see how far your records are. You can open each one.

**Cancel** ends a record that is still running. It cannot be undone. The team's application is told, and the same record can then be started again. Only the person who started a record can cancel it.

If someone asks you a question about your record, it comes back to **My inbox**. Answer there, with the button that sends it back.

## Status

For admins and workflow owners. It shows the ID, workflow, state, status and error code of each record, but no data and no record keys. An admin sees the records of all applications, an owner only those of their own.

## Good to know

- Times are in UTC.
- People appear by their ID, because StagePost has no list of names.
- A list ends after 200 records. Your inbox can show up to 200 waiting records and up to 200 failed deliveries.
- If you get a new role, sign out and in again. StagePost reads your roles when you sign in.
- After about 30 minutes without a click you are signed out. If your login provider still knows you, one click brings you back.

---

Previous: [Troubleshooting an application](../applications/troubleshooting.md) | Next: [Failed deliveries](failed-deliveries.md)
