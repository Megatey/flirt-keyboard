# FlirtKey 💘

An Android keyboard that reads the WhatsApp chat on your screen (only when you tap ✨ Suggest) and uses Claude to write reply ideas in the tone you pick: Flirty, Playful, Sweet, Bold, Funny or Chill.

## Install
1. Open the latest release: https://github.com/Megatey/flirt-keyboard/releases/latest
2. Download **FlirtKey.apk** and open it. Allow "install unknown apps" for your browser if asked.
3. Open FlirtKey and follow the 6 steps on screen.

## How it works
- **FlirtKeyboardService**: the keyboard, with tone chips, ✨ Suggest and a full QWERTY layout: vibration, click sound and letter bubble on each key, a 😊 emoji panel, word suggestions, Classic light/dark themes and an optional number row. 🌐 switches back to your usual keyboard.
- **Clipboard** (`ClipHistory`, `ScreenshotWatcher`, `ClipFileProvider`): 📋 history of copied text and new screenshots, with pin/delete and one-tap paste. Screenshots are also put on the phone's clipboard. Needs photo access for screenshots; everything stays on the phone.
- **WordPredictor**: offline word suggestions from a bundled English word list (`assets/words.txt`) plus the words you type. Nothing leaves the phone.
- **ChatReaderService**: an accessibility service limited to WhatsApp. It reads the visible messages on demand and stores nothing.
- **ClaudeClient**: calls the Anthropic Messages API with your own API key.

Each push to `main` builds a new APK with GitHub Actions and publishes it as a release.
