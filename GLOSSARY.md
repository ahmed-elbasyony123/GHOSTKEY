# GhostKey Glossary

Canonical domain terms shared across the Android app, Web Console, and documentation.

- **Active Conversation**: The currently opened direct chat, encrypted group, or Saved Messages thread.
- **Activity Log**: The session-scoped list of connection, relay, and cryptographic status events for troubleshooting.
- **Blind Relay**: An untrusted store-and-forward server that holds encrypted envelopes in memory only and cannot read message plaintext.
- **Contact Card**: A shareable JSON bundle containing a peer's public key, Drop-ID, and optional profile metadata.
- **Contact Request**: An incoming message or invite from a sender who has not yet been verified and accepted by the user.
- **Disappearing Timer**: A per-conversation duration after which viewed messages are automatically removed from the session.
- **Drop-ID**: The public routing identifier used to address encrypted envelopes to a recipient's mailbox on a Blind Relay.
- **Encrypted Backup (`.gkbackup`)**: A passphrase-protected portable export of identity keys, contacts, and groups compatible across Android and Web Console.
- **Message Request**: A pending conversation thread from an unverified sender awaiting Accept or Decline.
- **Panic Wipe**: Immediate, irreversible erasure of all keys, contacts, messages, scheduled items, and active connections from the current session.
- **Privacy Shield**: Automatic visual veil that hides conversation content whenever the window or tab loses focus.
- **Quick Pair**: A one-time, 5-minute invitation flow using a short code, invite link, or QR code to exchange Contact Cards.
- **Relay Trust Disclosure**: A summary panel explaining what a Blind Relay can and cannot observe, along with its reported build checksum.
- **Safety Number**: The 30-digit verification fingerprint derived from both peers' keys, compared out-of-band to confirm identity (also labeled *Safety Code* in older UI).
- **Saved Messages**: A private self-conversation for keeping temporary notes encrypted for the user's own identity.
- **Unverified Contact**: A saved peer whose Safety Number has not yet been manually confirmed by the user.
