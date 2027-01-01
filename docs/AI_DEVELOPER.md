# The AI developer

There are two ways. Both suggest first, need your approval, and open only a draft pull request. Neither can merge or publish.

## 1. Free, without a key
For the Site Pulse repository. An open model (Qwen 2.5 Coder, 7 billion parameters) runs on a free GitHub machine, because the repository is public. No code goes to an AI provider and no secret is needed.

1. Open Actions > AI developer > Run workflow. Choose the branch, the action `suggest`, describe a small change and name 1 to 6 files. It takes 5 to 20 minutes.
2. Read the difference in the summary of the run. The tests of the change have already run on a machine without secrets.
3. If you agree, run the workflow again with the action `open`, and the run number and fingerprint from the summary. The fingerprint stands for exactly this suggestion.

The button "Run workflow" appears once `developer.yml` is on the default branch. Until then, change `.github/developer-request.json` and push:

    {"action": "suggest", "request": "Describe the change", "paths": ["backend/sitepulse/ai.py"]}
    {"action": "open", "run": "RUN NUMBER", "fingerprint": "FINGERPRINT"}

Good for texts, small fixes and tests. It is a small model, so large changes fail or are refused. Read every line. Protected files (workflows, settings, keys, migrations) are always refused.

If GitHub may not open pull requests, the branch is created and the summary shows a link to open the draft by hand. The setting is Settings > Actions > General > "Allow GitHub Actions to create and approve pull requests".

Drafts on `site-pulse/` branches never reach the signing key and never become a release.

## 2. In the app, for all your repositories
Needs `AI_BASE_URL`, `AI_MODEL`, `AI_API_KEY`, `GITHUB_TOKEN` and `DEVELOPER_REPOS` on the backend. The chosen files are sent to that AI provider.
