# Ershak · QA users (December 2026)

No passwords here. Customers use the team password (`ERSHAK_TEAM_PASSWORD` in Railway); officers use the officer password (`ERSHAK_ADMIN_PASSWORD`). Omar shares both privately. Officers change their password at first login, except `demo.admin` and `auto.officer`.

Transfer PIN for every seeded customer: the demo PIN (ask Omar).

The six `qa.*` customers use each member's real Gmail, so sign-up checks and new-device codes reach your inbox (and Telegram once linked). If someone already made an account with the same Gmail, that `qa.*` user gets a test address instead. Scenario, demo and automation users use `@example.com` and skip the new-device step.

## One per team member

| Member | Customer | Officer | What it has |
|---|---|---|---|
| Omar Ahmed | `qa.omar` | `qa.omar.admin` | Current + savings, Ershak card, 3 months of expenses, budget 9,000, goal, gam'eya, debt |
| Omar Mostafa | `qa.omarm` | `qa.omarm.admin` | same |
| Youel | `qa.youel` | `qa.youel.admin` | same |
| Mohamed Hany | `qa.hany` | `qa.hany.admin` | same |
| Mohamed Shaaban | `qa.shaaban` | `qa.shaaban.admin` | same |
| Asmaa | `qa.asmaa` | `qa.asmaa.admin` | same |

Each person tests on their own users only, so nobody breaks someone else's data.

## Scenarios

| User | State | Good for |
|---|---|---|
| `sc.new` | No accounts, no data | First run, empty states, open first account |
| `sc.frozen` | Current account frozen | Frozen-account errors, unfreeze by an officer |
| `sc.locked` | Login locked | Locked login message, unlock by an officer |
| `sc.low` | Savings with EGP 150 | Not enough balance, limits |
| `sc.budget` | Budget 5,000 with 4,300 spent | Budget alerts, "Raise budget" from a goal / savings / other |
| `sc.gameya` | Gam'eya instalment tomorrow, debt due today | Reminders in the app and on Telegram |
| `sc.review` | A EGP 57,000 transfer held for review | Review queue: approve or reject as an officer |

## Discussion and automation

| User | Role | Notes |
|---|---|---|
| `demo` | Customer | Full data, for showing the app to the instructor |
| `demo.admin` | Officer | For showing the admin console |
| `auto.customer` / `auto.officer` | Customer / officer | Used by the Selenium and Postman scripts only |

## Telegram

Log in, open **Security → Link Telegram**, press **Start** in the bot. From then on codes, alerts and reminders also reach your Telegram. Officers who link Telegram also get the admin alerts.
