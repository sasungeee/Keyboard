# keyboard

An offline Android keyboard for Android 7.0 and later. English, Russian and Ukrainian dictionaries ship in the APK. English is the initial active language.

## Install and configure

Install `build/keyboard.apk`, open **keyboard**, tap **Enable keyboard**, then **Choose input method**. Use the test field to try the keyboard in the app. Under **Languages**, enable the languages you want to cycle through. At least one language must stay active.

Set horizontal and vertical key spacing, overall keyboard height and swipe trail width in settings. **Swipe trail fade time** controls how long each segment stays visible, from 60 to 1,000 ms (default 240 ms). The trace fades even if you hold your finger still. **Suggestion bar height** scales the top row from 60% to 160% of its usual height. Adjust **Letter width** for all key captions, corner symbols and long-press alternatives. **Letter weight** adjusts all text on keys, including numbers, punctuation and long-press choices. The appearance preview includes a digit and a symbol. Pick a theme or set individual colors, including **Enter symbol** and **Special key background**. The latter also colors word suggestions and the long-press menu. The selected character uses the regular key background. Enter keeps the accent background. Adjust the long-press delay and the delete repeat interval independently. A shorter interval deletes faster.

## Type and edit

- Tap the globe to switch languages. Settings is at the left end of the suggestion row and Clipboard is at the right. Slide the suggestions horizontally to read longer words and tap one to select it. While you are between words, tap the copied text in the suggestion row to paste it. Pasting from the row or clipboard history dismisses that offer. A new copy can be offered again. Clipboard keeps the last five texts seen when you opened it, in memory.
- Swipe through letters and lift your finger to enter a word. Tap a suggestion to replace it. In an address bar or a text field with suggestions disabled, a swipe inserts its word directly. For a hidden letter, swipe through its base key, for example through Ukrainian **і** for **ї**. Hold **і**, **е**, **г** or **ь** for their alternate letters. Hold the comma for an apostrophe.
- Tap a digit to type it normally. Hold and release for its subscript (₂), or slide to its superscript (²) before lifting. This works on every layout.
- Hold the space bar until the keyboard dims, then slide horizontally to move the cursor. Double-tap Shift to enable Caps Lock and tap once to turn it off. Hold backspace for repeated deletion. Enable **Backspace deletes the whole swiped word** to erase the last swipe in one tap, including in fields that commit the word immediately. Moving the cursor, selecting text or typing another character ends this shortcut. The number row stays visible on letter and symbol pages. Hold a letter to enter its corner symbol, or slide to another option before lifting. Tap **#1?** for symbols and the page counter to cycle through five pages. Tapping Space on any symbol page inserts a space and returns to letters.
- **Learn frequently used words** remembers completed words, including new words, on the device. If you erase an active swipe result and type the replacement manually, finishing that word teaches the keyboard to offer it on a similar swipe. Each language has its own frequency counts and swipe corrections. Turning learning off uses the built-in ranking. Password fields and editors requesting private input are excluded from learning.
- Toggle **Vibrate on keypress** to enable or disable touch feedback.
- Under **Auto-capitalization**, choose **Start of sentences** or **Every word**. The default is **Off**. Tap Shift to override the next letter. Automatic capitalization also applies to swipe input.
- Turn off **Special symbols on letter keys** to remove punctuation and currency symbols from the letter corners and their long-press menus. Alternate letters remain available. Hold **ь** and release for **ъ**, or slide one key to the left after the menu appears and release for **ь**. The globe, layout switches, Enter, Backspace and Shift have no pop-up preview.

## Build and test

Run `./build.sh` on Linux with JDK 17 or 21, Android SDK Platform 35 and Build Tools 35.0.0. SDK lookup uses `ANDROID_HOME`, `ANDROID_SDK_ROOT`, then `~/Android/Sdk`. Keep `build/local-debug.jks` to sign compatible updates.

The IME source is in `src/dev/rys/keys/`, drawable resources are in `res/drawable/`, and bundled word lists are in `assets/`. The build compiles word and swipe indexes with `tools/CompileDictionary.java`. The IME maps the indexes directly from the APK. English has 300,000 unique entries, Russian and Ukrainian have 500,000 each. The lists use wordfreq 3.1.1 and conversational vocabulary in `tools/`. Ukrainian also includes headwords from Hunspell 6.8.0. The dictionaries and their attribution ship in the APK. [Dictionary attribution](assets/DICTIONARY-NOTICE.txt)

To regenerate the lists, run the following commands from the repository root with Python 3, pip and the Python `msgpack` module installed. Only regeneration needs the wordfreq wheel and Hunspell archive.

```sh
data_dir=$(mktemp -d)
python3 -m pip download --no-deps --dest "$data_dir" wordfreq==3.1.1
curl -fL https://github.com/brown-uk/dict_uk/releases/download/v6.8.0/hunspell-uk_UA_6.8.0.zip -o "$data_dir/hunspell-uk_UA_6.8.0.zip"
python3 tools/lexicon.py "$data_dir/wordfreq-3.1.1-py3-none-any.whl" "$data_dir/hunspell-uk_UA_6.8.0.zip"
```

Run the layout, language cycling, personalization and swipe decoder checks from the project root in Bash:

```sh
classes=$(mktemp -d)
javac -encoding UTF-8 -d "$classes" src/dev/rys/keys/{Capitalization,DictionaryIndex,Layout,Lexicon,SwipeCorrections,SwipePath,SwipeUndo}.java tools/CompileDictionary.java tests/DecoderTest.java
java -cp "$classes" dev.rys.keys.CompileDictionary "$classes"
java -Xmx32m -cp "$classes" dev.rys.keys.DecoderTest "$classes"
```
