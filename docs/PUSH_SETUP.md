# Instant push with your own Firebase project

Site Pulse works without this. Then the phone asks the backend about a minute after each 15-minute check.
With push, the backend wakes the phone at once. Cloud Messaging is free on Firebase's no-cost Spark plan. Do not add a billing account.

Never send any of these values in a chat, and never add them to the repository.

1. Open console.firebase.google.com and create a project. Google Analytics is not needed.
2. Add an Android app with the package name `in.karthik.sitepulse`. You do not need to download `google-services.json`.
3. Project settings, General: note the **Project ID**, the **App ID** and the **Web API key**. Cloud Messaging: note the **Sender ID**.
   These four are public identifiers.
4. Project settings, Service accounts, "Generate new private key". This file **is secret**.
5. In Vercel, project `sitepulse-backend`, Settings, Environment Variables, add:

   | Name | Value |
   |---|---|
   | `FCM_CREDENTIALS_JSON` | the whole content of the secret file |
   | `FCM_APP_ID` | App ID |
   | `FCM_API_KEY` | Web API key |
   | `FCM_SENDER_ID` | Sender ID |

6. Delete the downloaded file.
7. Publish the new backend version, then open Site Pulse once. The phone registers itself.
8. More > Alerts with the app closed > Start the test. The result must say "Arrived by itself (instant push)".

The message that passes through Google contains only a number. The phone fetches the text from your backend.
After "Force stop", Android delivers push messages to no app until it is opened again.
