# Changelog

## [0.3.0]

This update introduces a dedicated banker system, redesigned banking interfaces, personal loans and improved transaction security.

New Features

Added a dedicated Banker Terminal.

Added banker permissions without requiring operator access.

Bankers can create bank accounts and issue debit cards.

The first debit card is issued free of charge.

Replacement debit cards cost £100 by default.

Card replacement fees can be configured by server administrators.

Customers can accept or decline card replacement requests.

Replacement fees can be paid using bank balance or physical cash.

Previous debit cards are automatically invalidated when replaced.

Added personal loans ranging from £500 to £5,000 with a fixed 5% interest fee.

Added partial and full loan repayments.

UI Improvements

Redesigned the ATM interface.

Improved PIN entry and authentication screens.

Redesigned the POS terminal with a slimmer and cleaner layout.

Added separate merchant and customer payment interfaces.

Added payment approval and decline screens.

Added a dedicated Banker Terminal interface.

Added loan balance and repayment progress displays.

Banking Improvements

Players can now select a specific amount when depositing cash.

Improved banknote handling and exact cash calculations.

Added card issuance and replacement records to transaction history.

Improved banking session management.

ATM sessions now expire after two minutes of inactivity.

Security Improvements

Added protection against repeated ATM transaction requests.

Added unique transaction identifiers to POS payments.

Improved server-side transaction validation.

Restricted bank account creation and card issuance to authorised bankers.

Added expiration and validation checks for card replacement requests.

Improved protection against unauthorised banking actions.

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
