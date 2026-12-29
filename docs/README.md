# StagePost documentation

StagePost moves a record, such as a loan application, through a workflow of people and decisions. When the workflow ends well, it gives the finished record back to the application it came from, which saves it in its own database.

> **Version 1 is for test data only.** Nothing is encrypted. See [What version 1 does not do](introduction/what-version-1-does-not-do.md).

New here? Read [What StagePost is](introduction/what-is-stagepost.md), then [run it on your computer](getting-started/run-stagepost.md).

## Find your way

```mermaid
flowchart LR
    q{What do you<br/>want to do?}
    q --> a[Understand it] --> a1[Introduction]
    q --> b[Try it] --> b1[Getting started]
    q --> c[Write a workflow file] --> c1[Workflows]
    q --> d[Connect an application] --> d1[Applications]
    q --> e[Approve records] --> e1[Inbox]
    q --> f[Run the server] --> f1[Operations]
    q --> g[Change the code] --> g1[Architecture and<br/>Contributing]
```

| You are | Start with |
| --- | --- |
| Deciding if StagePost fits | [Why StagePost exists](introduction/why-stagepost.md) |
| Writing a workflow file | [Write a workflow](workflows/write-a-workflow.md) |
| Connecting your team's application | [Connect an application](getting-started/connect-an-application.md) |
| Approving records in the browser | [Use the pages](inbox/use-the-pages.md) |
| Running the server | [Server settings](operations/configuration.md) |
| Changing StagePost itself | [Architecture overview](architecture/overview.md) |

## Contents

The pages are in reading order. Each page links to the next one at the bottom.

### Introduction

- [What StagePost is](introduction/what-is-stagepost.md): What it does, in one page
- [Why StagePost exists](introduction/why-stagepost.md): The problem, and what was there before
- [How it works](introduction/how-it-works.md): One loan from start to end
- [Terms](introduction/concepts.md): Every word this documentation uses
- [What version 1 does not do](introduction/what-version-1-does-not-do.md): Limits you should know first

### Getting started

- [Run StagePost](getting-started/run-stagepost.md): Three commands
- [Run your first workflow](getting-started/run-your-first-workflow.md): Approve a loan with the test people
- [Connect an application](getting-started/connect-an-application.md): Build a small application that receives the loan

### Workflows

- [Write a workflow](workflows/write-a-workflow.md): Step by step, from two states to a full file
- [The workflow file](workflows/workflow-file.md): Every setting of the YAML file
- [Who may act](workflows/who-may-act.md): Roles, the starter, and keeping people apart
- [Data and fields](workflows/data-and-fields.md): What people see and change
- [Conditions](workflows/conditions.md): Decisions without a person
- [Checks and warnings](workflows/checks-and-warnings.md): What is checked at upload, and how to fix it
- [Publish a workflow](workflows/publish-a-workflow.md): Drafts, versions and running records
- [Example workflows](workflows/examples.md): Three complete files

### Applications

- [Install the SDK](applications/install-the-sdk.md): Dependency, table and settings
- [Start a workflow](applications/start-a-workflow.md): `workflows.start(...)`, repeats and errors
- [Receive finished records](applications/receive-finished-records.md): `@OnDelivered`, saving once
- [Follow the progress](applications/follow-the-progress.md): `@OnState` and `@OnEnded`
- [Change existing records](applications/change-existing-records.md): Changing something that is already saved
- [Sign in to StagePost](applications/sign-in.md): How the application and its people are recognised
- [SDK settings](applications/sdk-settings.md): Every setting of the SDK
- [Troubleshooting an application](applications/troubleshooting.md): Messages and what to do

### Inbox

- [Use the pages](inbox/use-the-pages.md): Find, read and decide on records
- [Failed deliveries](inbox/failed-deliveries.md): Send again, or give up

### Operations

- [Server settings](operations/configuration.md): Every setting of the server
- [Database](operations/database.md): Users, rights and migrations
- [Kafka](operations/kafka.md): Topics, access and sizes
- [Login provider](operations/login-provider.md): Connect any OpenID Connect provider
- [Development login](operations/development-login.md): The test people of the local setup
- [Register an application](operations/register-an-application.md): Let a team use StagePost
- [Security](operations/security.md): What is protected and what is not
- [Troubleshooting the server](operations/troubleshooting.md): Messages and what to do

### Reference

- [REST API](reference/rest-api.md): Every request and answer
- [Error codes](reference/error-codes.md): Every code and its meaning
- [Kafka events](reference/kafka-events.md): Every message
- [Statuses](reference/statuses.md): The status of an instance
- [Limits](reference/limits.md): Sizes, times and numbers

### Architecture

- [Architecture overview](architecture/overview.md): Modules, packages and rules
- [Engine](architecture/engine.md): Reading, checking and running workflow files
- [Starts and moves](architecture/starts-and-moves.md): What happens in one transaction
- [Delivery](architecture/delivery.md): How a record is saved exactly once
- [Tables](architecture/database.md): Tables and rights
- [Login and access](architecture/login-and-access.md): Who is calling, and the audit log
- [Inside the SDK](architecture/sdk.md): How the starter works

### Contributing

- [Build and test](contributing/build-and-test.md): Commands, tests, and how to change this documentation

## Working files of the project

These are not part of the documentation. The developers use them.

- [Plan](project/plan.md): the tasks, and which are done
- [Open questions](project/open-questions.md): decisions and their reasons
