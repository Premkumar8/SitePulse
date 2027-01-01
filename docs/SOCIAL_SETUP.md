# Connecting Facebook, Instagram and LinkedIn

The code is finished and tested with simulated networks. No real post was ever sent. Everything below is free.

## What protects you
- `SOCIAL_PUBLISHING` is off. Until it is `on`, the backend never sends a post, whatever was approved.
- Each post needs your approval in the app, after a preview. Changing the text, picture, account or time removes the approval.
- The emergency stop also stops posts. A post that is more than a day late needs a new approval.
- A post is sent once. If a network fails, you get an alert and the backend does not try again.

## Backend settings
Put these into the backend's environment settings, never into the app, the chat or the source code:

| Name | Value |
|---|---|
| `PUBLIC_URL` | The https address of the backend |
| `SOCIAL_KEY` | A random text of at least 32 characters. It encrypts the account access |
| `META_APP_ID`, `META_APP_SECRET` | From your Meta app |
| `LINKEDIN_CLIENT_ID`, `LINKEDIN_CLIENT_SECRET` | From your LinkedIn app |
| `SOCIAL_PUBLISHING` | Leave empty at first. `on` allows approved posts to be sent |

## Facebook and Instagram
1. Create an app of the type Business at developers.facebook.com.
2. Add Facebook Login, and enter these return addresses: `PUBLIC_URL/social/callback/facebook` and `PUBLIC_URL/social/callback/instagram`.
3. For accounts that belong to people with a role in the app, Meta's standard access is enough and needs no review. Switch the app from development to live before the first post, and look at that post from another account. A review is needed only to post for other people.
4. Instagram needs a professional account that is linked to a Facebook Page, and a picture in every post.

## LinkedIn
1. Create an app at linkedin.com/developers. LinkedIn asks for a company page.
2. Add the products "Share on LinkedIn" and "Sign In with LinkedIn using OpenID Connect".
3. Enter the return address `PUBLIC_URL/social/callback/linkedin`.
4. This posts to your own profile. Company pages need a separate approval by LinkedIn and are not supported.
5. LinkedIn ends the access after about 60 days. The app shows the date.

## Posts from one sentence
Marketing > Social media > Write with AI. It runs on the phone with your own AI account, so the backend needs no key.
1. Create a free key at aistudio.google.com. Add no card, then nothing can be charged.
2. In the app: More > AI provider > "Google Gemini, free plan". Enter the key there, never in a chat. Tap "Test and save".
3. Write one sentence, read the texts, save them as drafts, and approve each one.

On the free plan Google may read what is sent. The app sends your sentence and the software's public features, without phone numbers and email addresses. Do not enter customer data.
The app refuses invented numbers, promises, personal stories and features that are only planned. It cannot catch every mistake, so read each text.

## First test
Connect one account, write a post, approve it, and see "Publishing is switched off on the server". Only then decide about `SOCIAL_PUBLISHING=on`.
