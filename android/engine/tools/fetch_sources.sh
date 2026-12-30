#!/usr/bin/env bash
# Downloads the public-domain story corpus and the offensive-word list into $1.
# Usage: tools/fetch_sources.sh /some/empty/dir
set -euo pipefail
out=${1:?usage: fetch_sources.sh OUTDIR}
mkdir -p "$out/books" "$out/nltk"

# Project Gutenberg children's books, via the GITenberg mirror on GitHub.
while read -r repo; do
  id=${repo##*_}
  for f in "$id.txt" "$id-0.txt" "$id-8.txt"; do
    curl -fsSL -m 60 -o "$out/books/$id.txt" "https://raw.githubusercontent.com/GITenberg/$repo/master/$f" 2>/dev/null && break
  done
  [ -s "$out/books/$id.txt" ] || echo "warning: could not fetch $repo" >&2
done <<'BOOKS'
The-Wonderful-Wizard-of-Oz_55
Peter-Pan_16
The-Wind-in-the-Willows_289
The-Secret-Garden_113
Anne-of-Green-Gables_45
Little-Women_514
The-Adventures-of-Tom-Sawyer_74
Heidi_1448
Treasure-Island_120
The-Jungle-Book_236
Black-Beauty_271
The-Railway-Children_1874
Five-Children-and-It_17314
The-Tale-of-Peter-Rabbit_14838
McGuffey-s-First-Eclectic-Reader-Revised-Edition_14640
McGuffey-s-Second-Eclectic-Reader_14668
The-Adventures-of-Pinocchio_500
Just-So-Stories_2781
Grimms-Fairy-Tales_2591
Pollyanna_1450
The-Story-of-Doctor-Dolittle_501
Uncle-Wiggily-s-Adventures_15281
Raggedy-Ann-Stories_18190
The-Velveteen-Rabbit_11757
Rebecca-of-Sunnybrook-Farm_498
BOOKS

# Four children's titles from NLTK's Project Gutenberg selection.
curl -fsSL -o "$out/nltk/gutenberg.zip" https://raw.githubusercontent.com/nltk/nltk_data/gh-pages/packages/corpora/gutenberg.zip
for f in bryant-stories burgess-busterbrown carroll-alice edgeworth-parents; do
  unzip -p "$out/nltk/gutenberg.zip" "gutenberg/$f.txt" > "$out/books/nltk-$f.txt"
done

curl -fsSL -o "$out/offensive_en.txt" \
  https://raw.githubusercontent.com/LDNOOBW/List-of-Dirty-Naughty-Obscene-and-Otherwise-Bad-Words/master/en
