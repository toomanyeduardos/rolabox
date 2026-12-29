# Feature docs

How Rolabox behaves for the user: what a control does, how a list is ordered, how long something is
kept. These are living docs: the ticket that changes a behaviour updates its doc in the same pull
request, with no status, numbering or review ceremony.

Architectural rules (which module does what, what may depend on what, what is enforced) are in the
[ADRs](../adr/README.md). When a change touches both, the ADR says what must hold, and the feature
doc says what the user sees.

| Doc | Covers |
| --- | --- |
| [device.md](device.md) | What each control of the wheel does, Now Playing, failures |
| [playback.md](playback.md) | Shuffle, Repeat, Shuffle Songs, closing the app and listening on another phone |
| [library.md](library.md) | Metadata, grouping into albums, artists and genres, cover downloads |
| [podcasts.md](podcasts.md) | Found feeds, episode order, listening on two phones, skips during an episode |
| [settings.md](settings.md) | The device's settings and how each is stored |
