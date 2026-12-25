# PixelBank

**PixelBank** is a Minecraft economy mod that adds ATMs, bank accounts, and banknotes denominated in pounds (£).

## Features

- Use an ATM interface to check your balance and transaction history.
- Deposit all banknotes from your inventory.
- Withdraw banknotes worth £1, £5, £10, £20, or £50.
- Transfer money to other players who are online on the same server.
- Each player has a separate account. Balances and transaction history are saved with the world data.

## Requirements

- Minecraft **1.16.5**
- Minecraft Forge **36.2.34** or a newer Forge 1.16.5 release
- For multiplayer, install the mod on both the server and connecting clients.

## Installation

1. Install Minecraft Forge 1.16.5.
2. Download `pixelbank-1.16.5-0.1.0.jar` from the mod's distribution.
3. Place the file in your Minecraft `mods` folder. Create the folder if it does not exist.
4. Launch the game using the Forge profile.

For multiplayer, place the same mod file in the server's `mods` folder and on every client.

## Usage

1. Place an ATM and right-click it to open the interface.
2. The **Home** tab displays your available balance.
3. Use the **Cash** tab to:
   - Click **Deposit all cash** to deposit the banknotes in your inventory.
   - Select a denomination to withdraw a banknote. It is added to your inventory or dropped nearby if your inventory is full.
4. In the **Transfer** tab, enter the name of an online player and the amount to send. Amounts can be entered as `12`, `12.5`, or `12,50`.
5. Open the **History** tab to view your recent account transactions.

## Building from source

Java 8 is required. From the project root, run:

```powershell
.\gradlew.bat build
```

The mod JAR is generated in `build/libs`.
