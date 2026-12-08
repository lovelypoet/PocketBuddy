# PocketBuddy

**A simple, offline-first personal finance manager.**

PocketBuddy helps users track their income, expenses, wallets, and budgets in one place. Designed for everyday use, it makes personal finance management faster, simpler, and more private.

> **Phase 1:** Android application with local data storage. No account or internet connection required.

## Overview

Managing personal finances can be difficult when money is spread across cash, bank accounts, and e-wallets. Recording every transaction manually is also time-consuming.

PocketBuddy aims to solve these problems by providing a centralized place to manage daily finances.

### Key Features

- **Wallet Management:** Manage cash, bank accounts, and e-wallets in one place.
- **Transaction Tracking:** Record income, expenses, and transfers.
- **Financial Overview:** Monitor balances, cash flow, and spending patterns.
- **Budget Management:** Set monthly budgets and track spending progress.
- **Smart Input:** Quickly enter transactions using a calculator or Vietnamese natural-language input.
- **Bank Notification Inbox:** Review transaction information extracted from supported banking notifications.
- **Offline-first:** Store and access financial data locally without requiring an internet connection.
- **Backup & Restore:** Export and restore personal financial data.

## User Flow

The following diagram illustrates the main journey through PocketBuddy.

```mermaid
flowchart TD
    A["Open PocketBuddy"] --> B{"First-time user?"}
    B -->|Yes| C["Set up wallets"]
    C --> D["Enter opening balances"]
    D --> E["Home"]
    B -->|No| E

    E --> F["Record Transaction"]
    E --> G["View Financial Overview"]
    E --> H["Manage Budgets"]
    E --> I["Manage Wallets"]
    E --> J["Review Bank Notifications"]

    F --> K{"Transaction Type"}
    K -->|Income| L["Enter Income Details"]
    K -->|Expense| M["Enter Expense Details"]
    K -->|Transfer| N["Select Source & Destination Wallets"]

    L --> O["Save Transaction"]
    M --> O
    N --> O

    O --> P["Update Balances & Reports"]
    P --> E

    G --> E
    H --> E
    I --> E

    J --> Q["Review & Confirm Transaction"]
    Q --> O
```

## Use Cases

PocketBuddy supports the following primary use cases:

| ID | Use Case | Description |
|---|---|---|
| UC-01 | Manage Wallets | Create, edit, and manage financial wallets. |
| UC-02 | Record Income | Record income with an amount, category, wallet, and date. |
| UC-03 | Record Expenses | Record expenses and categorize spending. |
| UC-04 | Transfer Money | Transfer money between wallets without affecting income or expense reports. |
| UC-05 | View Transactions | View, search, filter, edit, and delete transactions. |
| UC-06 | Track Budgets | Create monthly budgets and monitor spending progress. |
| UC-07 | View Financial Overview | Review balances, income, expenses, and spending statistics. |
| UC-08 | Review Bank Notifications | Review and confirm transactions extracted from supported bank notifications. |
| UC-09 | Manage Categories | Create and customize income and expense categories. |
| UC-10 | Backup & Restore | Export and restore locally stored financial data. |

## Technology & Architecture

### Phase 1 — Android Offline-first

- **Platform:** Android
- **Local Database:** Room / SQLite
- **Architecture Goal:** Modular, maintainable, and sync-ready.
- **Data Storage:** Local-first, with no mandatory authentication or cloud dependency.

### Future Development

- **Backend:** .NET 10 Web API
- **Web Application:** React / Next.js
- **Cloud Database:** To be finalized
- **Synchronization:** Multi-device data synchronization.

The initial architecture prioritizes reliable local functionality while keeping future cloud synchronization in mind.

## Development Roadmap

| Phase | Focus | Scope |
|---|---|---|
| Phase 1 — Core MVP | Essential finance management | Wallets, transactions, categories, budgets, overview, local storage, backup and restore. |
| Phase 1 — Smart Experience | Faster transaction input | Calculator, natural-language input, bank notification inbox, reconciliation. |
| Phase 2 — Cloud & Web | Multi-device experience | Authentication, cloud synchronization, web application. |
| Phase 3 — Intelligence | Smarter financial management | Receipt OCR, AI financial assistant, insights, forecasting, and family finance. |

## Privacy & Security

Financial data is personal and sensitive. PocketBuddy follows these principles:

- Local-first data storage.
- No mandatory account or cloud upload in Phase 1.
- Bank notification access requires explicit user permission.
- Users review and confirm extracted transactions before they are saved.
- Sensitive notification content, including OTPs, must not be stored or logged.
- Users remain in control of their financial data through backup and restore.

## Project Status

<badge color="warning">In Development</badge>

PocketBuddy is currently being developed, starting with the Android offline-first MVP.

---

*PocketBuddy — Understand your money. Take control of your finances.*
