# Saviour — Subscription Plan

## Overview

Saviour monetizes via a **freemium subscription model** targeting the India market. The free tier is intentionally limited to drive upgrade pressure, while the paid tier unlocks AI capabilities, unlimited logging, and advanced analytics.

---

## Tiers

### Free — ₹0/month

| Feature | Limit |
|---|---|
| Expense logging | 50 expenses/month |
| Categories | Default set only (no custom) |
| AI chat (Gemini) | 5 queries/day |
| SMS auto-parsing | ❌ Disabled |
| Receipt OCR | ❌ Disabled |
| Budget tracking | 1 budget (Total only) |
| Analytics | Current month only |
| Cloud sync (Firestore) | ❌ Disabled — local only |
| Notifications | ❌ Disabled |

**Goal:** Let users feel the app's UX and value before hitting the wall.

---

### Plus — ₹79/month · ₹599/year (~16% off)

| Feature | Limit |
|---|---|
| Expense logging | Unlimited |
| Categories | Unlimited + custom emoji/color |
| AI chat (Gemini) | Unlimited queries |
| SMS auto-parsing | ✅ Full UPI + bank SMS |
| Receipt OCR | ✅ Unlimited scans |
| Budget tracking | Unlimited per-category budgets |
| Analytics | Full history, all periods |
| Cloud sync (Firestore) | ✅ Real-time across devices |
| Notifications | ✅ Daily summary + weekly savings alerts |
| Spending personality insights | ✅ |
| Savings coach | ✅ |
| India budget insights | ✅ |
| Export (CSV) | ✅ |
| Priority support | ✅ |

---

## Pricing Rationale

| Benchmark | Price |
|---|---|
| Walnut (India) | Free (acqui-hired) |
| Money Manager Ex | ₹0 (open source) |
| Spendee Premium | ~₹250/month |
| YNAB | ~₹1,200/month |
| **Saviour Plus** | **₹79/month · ₹599/year** |

₹79/month sits below psychological friction (~₹100) while covering Gemini API costs per active user (estimated ₹15–30/user/month at moderate usage). The annual plan at ₹599 (~₹50/month effective) rewards commitment and improves cash flow.

---

## Free → Pro Upgrade Triggers

Design the app to surface these paywall moments naturally:

1. **50-expense wall** — on the 51st log attempt, show a bottom sheet: *"You've hit your free limit. Upgrade to Plus to log without limits."*
2. **AI chat limit** — after the 5th daily query, respond inline: *"You've used your 5 free AI messages for today. Upgrade to Plus for unlimited access — ₹79/month."*
3. **SMS paste** — when user pastes a bank SMS, show: *"Auto-parse your bank messages with Pro."*
4. **Analytics screen** — lock history beyond 30 days with a blur + upgrade CTA.
5. **Onboarding** — after sign-in, show a 7-day Pro trial offer before the main screen.

---

## 14-Day Free Trial

- All Pro features unlocked for 7 days at signup.
- No credit card required to start trial (Google Play Billing handles this).
- Trial-end reminder at Day 12 via push notification: *"2 days left of your Plus trial — don't lose your AI assistant."*

---

## Implementation: Google Play Billing

Use the **Google Play Billing Library** (v7+) for all in-app purchases.

### Product IDs to create in Play Console

| Product ID | Type | Price |
|---|---|---|
| `saviour_plus_monthly` | Subscription | ₹79/month |
| `saviour_plus_annual` | Subscription | ₹599/year |

### Integration points in the codebase

| File | Change needed |
|---|---|
| `app/build.gradle.kts` | Add `com.android.billingclient:billing-ktx:7.x` dependency |
| `SaviourApplication.kt` | Initialize `BillingClient` singleton |
| New: `data/services/BillingService.kt` | Handle purchase flow, subscription status, `PurchasesUpdatedListener` |
| New: `data/stores/SubscriptionStore.kt` | Cache entitlement state in `PreferenceStore`; expose `isPro: StateFlow<Boolean>` |
| `MainActivity.kt` | Observe `isPro`; pass to all screens via `CompositionLocalProvider` |
| `ui/screens/ChatHome.kt` | Gate Gemini calls behind `isPro` check |
| `data/services/SyncService.kt` | Gate Firestore sync behind `isPro` |
| `data/parsers/SMSTransactionParser.kt` | Gate auto-parse behind `isPro` |
| New: `ui/components/PaywallSheet.kt` | Reusable bottom sheet for upgrade prompts |
| New: `ui/screens/SubscriptionScreen.kt` | Full paywall screen: feature list, monthly/annual toggle, CTA |

### Server-side verification (recommended)

Validate `purchaseToken` server-side via the **Google Play Developer API** to prevent spoofing. Use a lightweight Cloud Function or Firebase backend:

```
POST https://androidpublisher.googleapis.com/androidpublisher/v3/applications/{packageName}/purchases/subscriptions/{subscriptionId}/tokens/{token}
```

Store verified entitlement in Firestore under `users/{uid}/subscription` so the app can read it on launch.

---

## Revenue Model Projections (India market)

| Users (MAU) | Free→Pro rate | MRR (₹) |
|---|---|---|
| 1,000 | 5% | ₹3,950 |
| 10,000 | 5% | ₹39,500 |
| 50,000 | 5% | ₹1,97,500 |
| 50,000 | 8% | ₹3,16,000 |

5% free-to-paid is a realistic baseline for India fintech apps. Strong SMS parsing and AI differentiation can push this toward 8–10%.

---

## Future Considerations

- **Family plan** — ₹149/month for 2 users sharing budgets (shared Firestore collection).
- **Saviour Pro+** — advanced tier with WhatsApp expense logging and bank statement import (₹149/month).
- **Referral program** — 1 free month per referred paid user (implement via dynamic links + Firestore referral tracking).
- **Student discount** — ₹39/month with `.edu` email or ISIC card verification.
