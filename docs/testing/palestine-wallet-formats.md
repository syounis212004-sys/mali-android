# Palestine banking and wallet compatibility
- Account creation now offers Bank of Palestine, Jawwal Pay and PalPay names/types as presets. They are NOT an automatic sender allowlist; the user must select the exact verified sender on-device.
- A user-supplied Arabic transfer format was generalized into fictional test fixtures with altered name and amounts. Do not store the original message in this public repository. Incoming variant is hypothetical and not bank-verified.
- Parser separates transaction amount, counterparty and reported balance; distinguishes direction only if explicit. Unmatched transfers require manual classification. Never treat a transfer as external income/expense without explicit confirmation, nor guess internal matching without reliable evidence.
- Latest previous CI had green unit, both emulators, privacy and Graphify, failed Lint only for optional telephony hardware declaration. Declare telephony optional to preserve offline manual use on tablets; do not suppress Lint.
- Real provider sender IDs and actual debit/credit/fee/refund formats remain unverified until supplied in sanitized form and tested on-device.
