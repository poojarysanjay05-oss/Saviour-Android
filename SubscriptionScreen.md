# SubscriptionScreen — Implementation Reference

## Overview

`SubscriptionScreen` is a self-contained Jetpack Compose paywall shown as a custom animated bottom sheet overlay (not a `ModalBottomSheet`). It hugs its content height — no `fillMaxSize` or `weight()` anywhere — so it works naturally inside an `AnimatedVisibility` slide-up animation.

---

## How it's shown (MainActivity)

The sheet is rendered as two layered `AnimatedVisibility` blocks inside an outer `Box(fillMaxSize)` that wraps the entire `Scaffold`:

```
Box(fillMaxSize)
  └── Scaffold(...)          ← normal app content
  └── AnimatedVisibility     ← scrim: fadeIn/fadeOut (300ms)
        └── Box(fillMaxSize, black 55% alpha, clickable to dismiss)
  └── AnimatedVisibility     ← sheet: slideInVertically spring + fadeIn / slideOutVertically tween(280ms) + fadeOut
        └── Box(fillMaxWidth, clip topStart/topEnd 28dp)
              └── SubscriptionScreen(...)
```

**State:** `showSubscription: Boolean` (rememberSaveable in `MainTabs`)

**Triggers:**
| Trigger | Location |
|---|---|
| > 50 expenses | `AddExpenseScreen` save button |
| Daily AI limit (5 queries) | `ChatViewModel` Gemini fallthrough |
| SMS paste (free user) | `ChatViewModel` SMS block |
| Spending Patterns tap | `ExpensesScreen` heatmap button |
| Saviour Insights tap | `ExpensesScreen` FAB |
| Analytics locked (> 30 transactions) | `ExpensesScreen` full-screen overlay |
| Profile → Saviour Plus row | `ProfileScreen` |
| Post-onboarding (first-time, no trial used) | `MainActivity` Root |

---

## Layout Structure

```
Column (fillMaxWidth, verticalScroll, background BgDark #0C0C0F)
  ├── Drag handle pill  (36×4dp, radius 2dp, #48484A)
  ├── Header Box
  │     ├── Row (center-aligned): saviour_mark (52dp) + "Saviour" (34sp, PTSerif, Bold) + PlusBadge
  │     └── IconButton (close ×, aligned end)
  ├── Spacer 16dp
  ├── Subtitle Text  ("Spend smarter…", 20sp, SemiBold, centered)
  ├── Spacer 24dp
  ├── Feature grid (3 × 2)
  │     └── Two Rows of FeatureTile (weight(1f) each)
  ├── Spacer 28dp
  └── Overlay Box (fillMaxWidth)
        ├── Gold Box  [drawn first — behind cards]
        │     padding(top=80dp), clip topStart/topEnd 28dp
        │     background: verticalGradient (5 stops, see colours)
        │     └── Column padding(top=136dp, bottom=24dp) + navigationBarsPadding()
        │           ├── "Try it Free" Button  (56dp height, radius 28dp, bg #1A1400)
        │           └── "14 days free, then ₹79/month" Text (16sp, #4A3500)
        └── Plan cards Row  [drawn second — on top of gold]
              padding(horizontal=20dp), spacedBy(12dp)
              ├── PlanCard("Monthly", "₹79/month", iconSize=72dp)
              └── PlanCard("Annual",  "₹599/year", iconSize=72dp, savingsBadge="Save 16%")
```

---

## Colour Constants

| Name | Hex | Usage |
|---|---|---|
| `Gold` | `#E6C763` | Selected border, text, price, savings badge bg |
| `GoldDim` | `#9E8038` | (reserved) |
| `BgDark` | `#0C0C0F` | Sheet background |
| `CardBg` | `#0E0E10` | Unselected plan card fill |
| `CardBgSel` | `#202020` | Selected plan card fill |

### Gold section gradient (5 stops, vertical)
```
0.00 → #E6C763  (bright gold)
0.30 → #A68D3B  (dark gold)
0.55 → #FDD967  (bright yellow-gold)
0.75 → #B69A3D  (medium gold)
1.00 → #CFAD40  (warm gold)
```

### PlusBadge gradient (3 stops, vertical)
```
0.0 → #D4A017
0.5 → #E6C763
1.0 → #AA8A0A
```

---

## Components

### `PlusBadge`
Small pill next to the "Saviour" wordmark. Gradient gold background, `RoundedCornerShape(8dp)`, "PLUS" in 12sp ExtraBold, dark text `#1A1500`, letterSpacing 0.8sp.

### `FeatureTile`
Vertically stacked: PNG icon (72dp, ContentScale.Fit) + label text (15sp, Medium, centered, lineHeight 20sp). Used in a `weight(1f)` column inside a Row.

**Six features:**
1. Unlimited AI Inputs — `plus_ai_inputs.png`
2. Unlimited Logging — `plus_logging.png`
3. Saviour Smart Insights — `plus_insights.png`
4. Spending Patterns Tracker — `plus_spending.png`
5. Intelligent Expense Category — `plus_category.png`
6. AI Budget Alerts — `plus_alerts.png`

### `PlanCard`
Dark card with animated border/background/text colours (200ms tween).

| State | Border | Background | Title/Price colour |
|---|---|---|---|
| Unselected | `#2E2E33` | `#0E0E10` | TextPrimary / TextSecondary |
| Selected | `#E6C763` (Gold) | `#202020` | Gold / Gold |

Padding: `vertical=20dp, horizontal=12dp`. Corner radius 20dp.
`savingsBadge` (Annual only): gold pill `#E6C763`, top-end corner, offset `(-8, -10)dp`.

---

## Pricing

| Plan | Price | Trial |
|---|---|---|
| Monthly | ₹79/month | 14 days free |
| Annual | ₹599/year (~₹50/month) | 14 days free |

Footer text updates dynamically based on `selectedPlan`.

---

## Required Drawables (`res/drawable-nodpi/`)

```
saviour_mark.png       — app logo (header, 52dp)
plus_ai_inputs.png     — chat bubble
plus_logging.png       — book
plus_insights.png      — trophy
plus_spending.png      — heart-in-bubble
plus_category.png      — pie chart
plus_alerts.png        — lightning bolt
plus_plan_monthly.png  — rocket (plan card icon)
plus_plan_annual.png   — flame (plan card icon)
```

---

## Overlay z-order trick

The gold section and plan cards both live inside a single `Box`. The gold `Box` is declared first (drawn behind), plan cards `Row` is declared second (drawn on top). This creates the "cards straddling the gold" visual with no custom drawing code.

Gold `padding(top=80dp)` places it halfway up the ~200dp cards. The gold column's `padding(top=136dp)` clears the card bottoms before the CTA button appears.
