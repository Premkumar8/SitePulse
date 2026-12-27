# Setup

## App
Install the APK from the newest release over the current app. It is signed with the same key.

## Backend
See [backend/README.md](backend/README.md).

| Value | Where | Permission |
|---|---|---|
| `INSPECTOR_TOKEN` | `.env` on the backend server | the inspector's existing token |
| `GITHUB_TOKEN` | same | fine-grained, only `eaglegroupit-lgtm/AM`, Actions read and write |
| `SUPABASE_TOKEN` | same | reads the project status |
| Firebase service account | file on the server | Firebase Cloud Messaging API |

Never put these in the app, the repository or a chat.

## Recovery of the restaurant
In the app: More > Cloud backend > the restaurant. Start with "asks for your approval".

| Field | Value |
|---|---|
| Repository | `eaglegroupit-lgtm/AM` |
| Workflow file | `ams-watch.yml` |
| Project reference | `etblptntxvcuwqhjsftt` |
| Project name | `ams` |

## Visual inspector
See [visual-inspector/README.md](visual-inspector/README.md).
