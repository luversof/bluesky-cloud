# bluesky-cloud

Shared infrastructure for bluesky applications: configuration delivery, service discovery, gateway and administration.

## Configuration

**Config Server**:
The service applications ask for their configuration at startup and on refresh. It only serves configuration; it never edits it.
_Avoid_: custom config server

**Config Admin**:
The service people use to edit stored configuration, preview its result and send refreshes to running applications.
_Avoid_: config UI, admin server (that name already belongs to the Spring Boot Admin service)

**Common Configuration**:
The properties every application receives, stored under the reserved name `application`. It is not an application's own `application.properties` file.
_Avoid_: application (alone, it is ambiguous), global config

**Bundle**:
A named set of shared properties that an application includes, so that requesting one application name also returns the bundles it includes.
_Avoid_: group (bluesky-boot already uses "group" for module groups), layer, include

**Draft**:
Edited configuration that applications do not receive yet. Previews read drafts.
_Avoid_: pending change, staging

**Module Editing**:
Changing only an application's bluesky-boot properties while seeing how its modules come out, and keeping the result as a draft of that application. Other properties of the application stay as they are.
_Avoid_: module preview (preview means looking at a draft's result)

**Publish**:
Turning a draft into the configuration applications receive, after its differences were shown and confirmed.
_Avoid_: apply, deploy, save

## Refresh

**Refresh**:
Reloading an application's whole Environment from the Config Server and rebuilding its refresh-scoped beans.

**Bluesky Refresh**:
A lighter reload that re-binds only bluesky-boot properties, used when only module configuration changed.
_Avoid_: refresh (when only bluesky-boot properties are meant)

## Preview

**Preview**:
Looking at what a draft would produce before it is published. It never saves anything.
_Avoid_: module preview (for editing modules, say Module Editing)

**Preview Runner**:
A running application that holds one bluesky-boot version and no configuration of its own, used to compute what a draft configuration would produce.
_Avoid_: empty pod, clean pod
