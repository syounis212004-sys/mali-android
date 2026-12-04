# Mali 2.0.0 release candidate — acceptance notes
- Previous commit 5d9698b83dd8603b1ffd3d9ab3bc418e317e11f7 passed all eight Android gates in run 47342783952, plus Foundation. That result does not certify later commits.
- Version is 2.0.0 (code 7). Keep main/manual protected environment signing and existing signing identity; publish only after all final gates are successful. Do not overwrite an existing release or mark template packs as latest APK.
- New local learning is deliberately limited to unknown direction: exact normalized pattern, same approved source/account, two independently verified earlier references, and exact ledger/reported balance proof. Unsupported semantics stay in review.
- Structured AI data is strictly bounded and preview-only; no generated instructions execute. PDF/image OCR and pasted results require explicit confirmation against the source. XLSX supports selecting a sheet, not formulas or old binary XLS.
- Independent pack publication is implemented, but the initial pack has no new institutional rules: never publish guessed production bank templates. Verify with sanitized actual fixtures and authorized signing workflow.
- Remaining acceptance: final CI, signed APK and in-app upgrade, real device capture (including when locked), bank-specific sanitized fixtures and OCR/voice accuracy. No claim of completion before evidence.
