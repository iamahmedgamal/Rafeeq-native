# `settings/pro` — the document the dashboard writes

`pro/ProConfigSource.kt` reads one Firestore document, `settings/pro`, and `pro/ProManual.kt` parses it. The app only
reads: the owner writes this document from the dashboard, and the app never grants anything from it.

`pro-config-seed.json` next to this file is the body to write. It holds the three prices as agreed and an empty
`routes` array.

## Shape

| Field | Meaning |
|---|---|
| `schemaVersion` | 1. A later shape bumps it. |
| `plans[]` | `id` is one of `monthly`, `quarterly`, `yearly`; `amount` is the whole price in EGP; `label` is what the plan is called on screen; `months` names the plan only. |
| `routes[]` | `id` is `instapay` or `paypal`, `label` is what the user reads, `url` must start with `https://`. |
| `note` | One line under the plans, at most 180 characters. |

Anything missing, unknown or impossible falls back to the code default in `ManualPro`; a link that is not `https://` is
dropped rather than opened.

## Current state

- **Plans:** the three prices are in the seed: 34.99 monthly, 129 quarterly, 299.99 yearly.
- **Routes:** empty, on purpose. Ahmed has not sent the InstaPay or PayPal link yet, and the tree does not invent one.
  While `routes` is empty the app shows «روابط الدفع مش متاحة من لوحة التحكم لسه» and no payment button. Filling the
  two `routes` entries is the only step left before the flow is payable.

## Two things the document needs from the Firebase side

1. The document itself, at `settings/pro`, with the body above.
2. A read rule letting a signed-in user read that one document (`match /settings/pro { allow read: if request.auth != null; }`)
   and no write rule for clients.

Neither is in this tree: `firestore.rules` is not part of the native snapshot, so the rule change belongs with whoever
owns the Firebase project.
