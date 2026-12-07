# The library: grouping and covers

How songs are grouped into albums, artists and genres, and how missing covers are found. This is a
living doc: a ticket that changes the behaviour updates it. The architecture behind it is
[ADR-006](../adr/006-library-artwork-and-playback.md).

## Metadata: one fixed order per field

Each field of a song takes its value from the first of these that has one:

1. **The tags, read by Rolabox** (below).
2. **MediaStore**, the system's reading of the same tags.
3. **The folder.** The parent folder is the album, and the one above it the artist, when the path
   looks like `…/Artist/Album/file`.
4. **The file name.** The title is the name without its extension, and a leading number is the
   track number (`03 - Title.mp3`).
5. **Unknown.** The index stores no value, with "unknown" as its source.

- **The index stores where each value came from,** as a source per field. A value from a weaker
  source is replaced when a stronger one turns up, and never the other way round, so a second pass
  only improves a song.
- **While a file's date modified is the one its tags were read at, a rescan keeps what they said.** A
  file that changed starts over from pass 1, since its old tags say nothing about it.
- **Duration is not a tag but a property of the audio,** so for it MediaStore comes first, and the
  parser's reading is used only when MediaStore has none: `mvhd` for MP4 and the `TLEN` frame for ID3. An
  MP3's audio frames aren't parsed.
- **MediaStore's guesses aren't its values.** For a file with no tag, the system fills in the file's
  name as its title and the folder's name as its album. A title equal to the name without its extension,
  or an album equal to the parent folder, counts as nothing from MediaStore, and the folder and the name
  are then read by the rules below.
- **The folder.** The top folder (`Music`, `Download`) is the system's, so it never counts. Of the
  folders under it, the last two are the artist and the album, only if there are two and neither is a
  generic name such as `Downloads` or `Unknown`, whose list is in the code. `Music/Dump/x.mp3` says
  nothing, because a folder that names no artist is worse than none. Tags always win, so songs with the
  same tags are one album wherever they are.
- **The file name.** `Artist - Title.ext`, `01 Title.ext`, `01 - Title.ext` and
  `01 - Artist - Title.ext` are read. Without a separator, it takes two or three digits to be a track
  number, so `7 Rings` is a title. Track 0 is no track, here and in the tags. The title is otherwise the
  name without its extension, so a song with a name never has a blank row.
- **"Unknown" is never stored as text.** The words the user sees ("Unknown album") are the screens',
  in strings that can be translated. The library sorts and groups a missing value as a value of its
  own.

## Grouping: how songs become albums and artists

The rules are in `:device:library:impl`, and run over the whole library after each batch of a scan.

- **Two names are one if they differ only in case or whitespace.** That is the artist's key. The row shows
  the spelling on most songs, and it can change while the key and the id stay. Album titles follow the
  same rule.
- **"The Beatles" and "Beatles" are two artists,** as they very likely were on the player the device is
  drawn after, whose name for an artist was its tag. They sort together: the list of artists sorts by a
  name without a leading "The", so both are with the B's, and so is the fast-scroll letter. An artist
  called only "The" sorts by that.
- **A name is never split,** so "U2 & Coldplay" is an artist of its own.
- **An album is its title plus its album artist,** so two "Greatest Hits" by different artists are two
  albums. The album artist is the first of:
  1. The album artist tag.
  2. Various Artists, when the compilation flag is set.
  3. For a song with neither, the other such songs with its album title in its folder: their one artist,
     or Various Artists when there are several. The folder only tells apart two artists' untagged albums
     of one name. It is never part of a key, so tagged songs are one album wherever their files are. A
     compilation filed in one folder per artist does split, into one album each.
- **A song keeps its own artist,** which Now Playing shows, or the album's when it has none. An artist's
  albums include those of others they have a song on, and an album artist's songs include those of their
  albums. So every artist on a compilation stays a row.
- **Various Artists is one reserved row,** like Unknown: no text is stored, it has `isVarious` set, and the
  screens give its name. An album artist tag of "Various Artists" or "Various" is that row. The same tag
  as a song's artist names no one, and the song's artist is unknown.
- **Songs with no album are one album with no title,** whoever their artists are, sorted last, and owned by
  the unknown artist. Their folder isn't used, as `Music/Dump` names nothing (Metadata). It isn't on an
  artist's screen, since opening it would show other artists' songs: their songs are under All Songs. The
  unknown artist is a row only when a song is theirs.
- **Songs of an album are in disc order, then track order.**
- **The same song in two places shows once:** the same title, artist, album, track and disc, with the artist from
  the tags or MediaStore, and the same duration. A song on a second album isn't a copy, nor are two untagged files of one
  name. The largest file is the one shown and played, and on a tie the oldest row, so the choice doesn't move.
  Every file keeps its row, marked as a duplicate, which no list shows. When the one shown is deleted, the next
  scan shows another, whose id is its own.
- **Rows move during pass 2.** A song can move to another album, and an album left with no song is gone. A
  screen showing it says so in the display, and MENU goes back. What is playing isn't affected, since the
  queue holds songs.

## Genre

The genre is the least reliable tag: often missing, left at an old tagger's default, or spelled several
ways. It is read and grouped like the other fields, and nothing guesses past what the files say.

- **A song can have several genres.** Only the standard forms hold several: ID3v2.4's values separated by
  nulls, ID3v2.3's references (`(17)`, `(17)(13)`), and the data boxes of MP4's `©gen`. Any other text is one
  genre, so "Rock; Pop" and "R&B/Soul" aren't split, as a name never is (Grouping).
- **Numbers are ID3v1's list,** the standard's 0 to 79 and Winamp's extension to 191: ID3v1's byte, a
  reference such as `(17)`, a bare `17`, and MP4's `gnre`, which counts from one. `(RX)` and `(CR)` are Remix
  and Cover. 255 and any number past the list are no genre. Number 133, whose Winamp name is a slur, is
  "Afro-Punk", as later taggers named it.
- **What a tag says is kept as written.** ID3v1's 0 ("Blues"), which old taggers left as a default, and
  "Other" are genres like any other: telling the default from real Blues would be a guess.
- **The order is the fixed one (rule 7), with two sources.** The tags, then MediaStore's genre, read by the
  same rules, since the system reads the same tags. API 29 has no genre column, and the genres table
  MediaStore keeps there isn't read, so a song with no genre tag is in Unknown Genre on it. The folder and the
  name say no genre. ID3v2's genre comes before ID3v1's, as the other fields do.
- **Two names are one genre if they differ only in case or whitespace,** as with artists, and the row shows
  the spelling on most songs. Related genres ("Alt Rock" and "Alternative") aren't grouped.
- **Songs with no genre are in Unknown Genre,** a row with no name, sorted last, whose words are the
  screens'. Genres are listed by name.
- **A genre is browsed as the player the device is drawn after did:** its artists, then their albums, then
  the songs, each showing only what is in the genre. Its artists are the songs' own artists and their albums'
  artists, as the list of every artist has both. An artist's albums under a genre are those with a song in
  it, and an album under a genre lists only its songs in it. A song with several genres is under each.
- **A genre's name is library data, shown as written and not translated,** like an artist's or an album's.
  This includes the names from ID3v1's list, which are English. Translating only the songs whose genre is a
  number would split one genre in two, since most taggers write "Rock" as text, so a number and its text
  would show different names and no longer group. This is a known limit while the app is English only. When
  the app is localized, translation is a decision for the screens, made in its own ADR: the index keeps the
  name and the key as they are, and a screen shows a translated string for a genre whose key is a known name,
  whether it came from a number or from text. The parser and the index don't change. Unknown Genre's words
  are already a string resource.


## How a match is judged

In two passes. The first is strict, since a cover found by it is certain. The second runs only when
the first finds no release group or several, and takes the closest one: a cover of the same artist's
album with the same first words is better than none, and a near miss is the risk accepted for it.

```
pass 1: search title ─▶ exactly one equal? ─ yes ─▶ its cover
                            └─ none, or several ─▶ pass 2: search first part of the title
                                                      ─▶ candidates of both answers, ranked
                                                      ─▶ the first one with a cover, of at most 3
```

**What both passes compare.**

- **Names are compared after the same normalization on both sides:** Unicode NFKC, accents folded
  (NFD with the combining marks dropped, so "JAŸ-Z" is "jay z"), case, whitespace collapsed,
  punctuation dropped, and a leading "The" on an artist.
- **The artist matches** when the release group's artist credit, as one name or its first artist,
  is the album's artist, or the artist of any of the album's songs. *Live at Radio City* is "Dave
  Matthews" as an album and "Dave Matthews & Tim Reynolds" on its songs, which is MusicBrainz's
  credit.
- **A store's edition note is dropped from the end of a title** before it is searched and compared,
  on both sides. A note is the end of the title from its last opening bracket (`(` or `[`), or from
  its last ` - `, when the note's last word is `Version`, `Edition`, `Remaster`, `Remastered`
  (with or without a year after it), `EP` or `Single`. It is dropped again until none is left, and
  never when nothing would be left of the title. So "Collision Course (Bonus Video Version) - EP"
  is "Collision Course", "Invisible (RED) Edit Version" is "Invisible", and "Avenged Sevenfold
  (Bonus Track Version)" is "Avenged Sevenfold". A note that names other music stays: "(Live)",
  "(Acoustic)", "(Soundtrack)" and "- The Best of …" are part of the title, since MusicBrainz often
  keeps a live or acoustic album as a release group of its own. Pass 2 is what looks past those.
- **MusicBrainz's score is at least 95.**
- **A Various Artists album** matches MusicBrainz's Various Artists.

**Pass 1: equal.**

- **The search sends the title without its store's notes,** and the album's artist.
- **The title must be equal,** without its store's notes, on both sides.
- **Exactly one release group passes.** Its cover is the album's, or the album has none: when the
  archive has no front image for it, pass 2 doesn't run.

**Pass 2: the first part of the title, and the closest one.**

- **It runs when pass 1 finds no release group, or several.**
- **The first part of a title** is what comes before its first `(`, `[`, `:` or ` - `, after its
  store's notes are dropped, and the whole title when nothing would be left before it. "Skin and
  Bones (Live)" is "Skin and Bones", and "Experience Hendrix - The Best of Jimi Hendrix" and
  MusicBrainz's "Experience Hendrix: The Best of Jimi Hendrix" are both "Experience Hendrix".
- **The search sends the first part,** and the album's artist. A first part that is the whole title,
  as pass 1 sent it, isn't sent again.
- **The candidates** are the release groups of either answer whose first part is equal to the
  album's, by an artist that matches, with a score of at least 95.
- **They are ranked by these hints, in order,** each one deciding only between the candidates the
  ones before it left equal:
  1. **The full title closest to the album's:** the fewest words, after normalization and without
     store's notes, that are in one title and not in the other.
  2. **Live, when the album says so:** when the part of the album's title after its first part has
     "live", "concert" or "unplugged", a release group whose secondary types have Live comes first.
  3. **Enough tracks:** a release group with a release of at least as many tracks as the album's
     highest track number comes first. The track counts come from a search of the release group's
     releases, asked only for the candidates still equal at this hint, and an album with no track
     numbers skips it.
  4. **The same year:** a release group first released in the album's year comes first. The year is
     a weak hint: a compilation's songs often carry the year each was recorded, so an album with no
     single year, or a year no candidate has, skips it.
  5. **An album:** a primary type of Album comes before EP, Single and the rest.
  6. **The earliest:** the earliest first release date, then MusicBrainz's order.
- **The first ranked candidate whose archive has a front image is the album's cover.** At most 3 are
  asked. When none has one, it is an answer of no cover (Retries).
- **An album with no title, or by the unknown artist, is never searched.**
- **The match is the source's to judge,** in `:device:library:network:impl`, since it reads the
  source's answer. The `:network:api` takes an album's names, the artists of its songs, its highest
  track number and its year, and returns a cover or none.
- **An album takes at most 2 searches, 3 searches of releases and 3 requests to the archive,** all
  at one request a second.

## Retries

- **Only "the source answered and has no cover" is an attempt:** no candidate in either pass, or no
  front image for the one pass 1 found or for the ones pass 2 asked. The row becomes `NotFound`
  with one more attempt.
- **An attempt is tried again after at least a day, then after at least a week, and not after the
  third.** A due retry is picked up by the pass after the next scan, so the phone isn't woken for it.
- **No network, a timeout and a server error (`5xx`, `503` included) aren't attempts.** The work
  returns `Result.retry()`, with WorkManager's exponential backoff, and the album stays as it was.
- **A `Found` album is never fetched again.** A cover doesn't change.


## A busy cover source


We will send a `503` again from inside the request, in the same run, before it ends the run.

- **What is sent again:** the same request, to either host, when the answer is `503`. No other
  status, and not a timeout or a lost connection: those still end the run as ADR-006 says.
- **How long it waits:** the `Retry-After` in whole seconds. If it is missing, is a date, or is
  less than a second, it waits 1 s, the spacing of ADR-006's rule 31. The retry still goes through
  the app's request spacing, so it is never sent less than a second after the request before it.
- **How many times:** up to 3 more times for one request. If the last one is also a `503`, the
  request is a server error, and the run ends with `Result.retry()` as before.
- **A long wait isn't waited for in the run:** a `Retry-After` over 10 s ends the run at once, and
  WorkManager's backoff does the waiting, with the network constraint and outside the process.
- **A `503` is never an attempt,** whether or not a retry later succeeds. The order of the albums, the setting check before each album, and the
  work's constraint and backoff stay as they are.

