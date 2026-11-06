# Phase 7: Fees and Payments

Rules for this phase (apply to every phase file):
- Read AGENTS.md first. Its rules and invariants are binding.
- Work on the branch named below (create from main if missing). Never commit to main.
- Step 1: write the architect plan to docs/plans/<phase>.md (files, schema, endpoints, acceptance criteria, risks) before any code.
- Step 2: build Part A (backend) fully, run `cd backend; mvn -q verify`, fix until green.
- Step 3: build Part B (frontend) for this phase, run `cd frontend; npx tsc --noEmit; npm run lint; npm run build`, fix until green.
- Step 4: self-audit the diff against the AGENTS.md invariants and OWASP basics; list any gaps honestly.
- Step 5: propose a conventional commit message and WAIT for my confirmation. Never commit or push on your own.
- Out of scope: anything from later phases. Note ideas, do not build them.

Branch: feat/fees

## Part A — Backend
- Program-wise and semester-wise fee structures; invoice generation with due dates; full or partial payments; receipts; outstanding balance; overdue tracking; reports. Replace the Phase 4 invoice hook with the real implementation (new invoice on transfer, old invoices untouched).
- All money as NUMERIC(12,2)/BigDecimal. Payments can never exceed the outstanding amount. Corrections are new reversing/adjustment records, never overwrites. All payments and corrections audited.
- ACCOUNTS_STAFF manage; students see only their own invoices, dues, receipts. Due-reminder notification records.
- Tests: partial payments sum correctly, overpayment rejected, adjustment history, overdue detection, student isolation (403 on others' invoices).
## Part B — Frontend
- Accounts screens (structures, invoices, record payment, receipt, outstanding/overdue reports). Student fee and dues page.
