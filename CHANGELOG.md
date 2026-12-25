# Changelog

## [0.2.0]

### Added
- Debit cards with PIN authentication, PIN changes, and card replacement.
- IBAN-based transfers between accounts, including accounts whose owners are offline.
- Custom cash withdrawals in whole pounds, up to £1,000 per transaction.
- Transaction records for account activity.
- Greek and English names for the debit card.

### Changed
- Reworked the ATM interface around card insertion, PIN entry, and account actions.
- ATM withdrawals now dispense the requested amount using available banknote denominations.

### Security
- PINs are stored as hashes, and a card is blocked after three incorrect PIN attempts.
- ATM actions are checked on the server, including that the player is near the ATM.
