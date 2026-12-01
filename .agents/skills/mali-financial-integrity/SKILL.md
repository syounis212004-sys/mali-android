---
name: mali-financial-integrity
description: Use for money, ledger, SMS parsing, budgeting, debts and reports.
---
# mali-financial-integrity

Use Long minor units with checked arithmetic; ILS/USD 2, JOD 3. Parse localized digits and separators only when unambiguous. Currency required; no Float/Double for money. Cross-currency rates explicit and dated; transfer legs atomic with fee separate; no duplicate or phantom income. Reversals/refunds link original and preserve audit. Reconcile bank-reported balance without overwriting. Test overflow, repeated delivery, partial refund, mixed currency, rounding, lock/restart and failure paths. No actual banking data.
